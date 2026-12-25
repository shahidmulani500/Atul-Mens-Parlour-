package com.example.firebase

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.SalonService
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream

private const val TAG = "SalonAiViewModel"
private const val PRIMARY_TIMEOUT_MS = 20_000L
private const val FALLBACK_TIMEOUT_MS = 30_000L
private const val TRY_ON_TIMEOUT_MS = 60_000L
private const val MAX_ANALYSIS_CACHE = 10
private const val MAX_TRY_ON_CACHE = 6

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
  "unavailable",
  "overloaded",
  "high demand",
  "resource exhausted",
  "resource_exhausted",
  "quota",
  "rate limit",
  "too many requests",
  "deadline exceeded",
)

sealed interface SalonAiUiState {
  data object Idle : SalonAiUiState
  data object Loading : SalonAiUiState
  data class Streaming(val text: String) : SalonAiUiState
  data class Success(val text: String) : SalonAiUiState
  data class Error(val message: String) : SalonAiUiState
}

sealed interface FaceAnalysisUiState {
  data object Idle : FaceAnalysisUiState
  data class Analyzing(val stage: AnalysisStage = AnalysisStage.PREPARING_SELFIE) : FaceAnalysisUiState
  data class Success(val result: FaceAnalysisResult) : FaceAnalysisUiState
  data class Error(val message: String) : FaceAnalysisUiState
}

class SalonAiViewModel : ViewModel() {

  private val textSystemPrompt = content {
    text(
      "You are Atul Advisor, the grooming and hairstyle recommendation assistant for Atul Salon in Daund, Pune, Maharashtra. " +
        "Give concise, practical advice on haircuts, beard styles, skin care, and service combos. " +
        "Reply strictly in the requested language (English, Marathi, or Hindi). " +
        "Recommend only active services from the provided catalog list when suggesting bookings."
    )
  }

  private val visionSystemPrompt = content {
    text(
      "You are Atul Advisor, a professional salon grooming & hairstyle recommendation assistant for Atul Salon. " +
        "Analyze ONLY visible facial geometry/proportions and visible hair characteristics " +
        "(face shape: Oval, Round, Square, Rectangle, Heart, Diamond; face proportions; hairline visibility; existing hairstyle; hair length; visible hair texture). " +
        "SAFETY RULES: Never infer race, ethnicity, nationality, religion, skin tone classification, medical conditions, health status, age, or gender identity. " +
        "If the image is dark, blurry, cropped, or shows no clear human face/head, set is_photo_clear=false and give retake guidance in photo_quality_feedback. " +
        "Keep every field concise and scannable. Recommend 5 ranked hairstyles matched ONLY to active catalog services."
    )
  }

  private val faceAnalysisSchema = Schema.obj(
    mapOf(
      "is_photo_clear" to Schema.boolean(),
      "photo_quality_feedback" to Schema.string(),
      "face_shape" to Schema.string(),
      "face_proportions" to Schema.string(),
      "hairline_visibility" to Schema.string(),
      "existing_hairstyle" to Schema.string(),
      "hair_length" to Schema.string(),
      "visible_hair_texture" to Schema.string(),
      "compatibility_summary" to Schema.string(),
      "recommendations" to Schema.array(
        Schema.obj(
          mapOf(
            "rank" to Schema.integer(),
            "hairstyle_name" to Schema.string(),
            "why_it_suits" to Schema.string(),
            "styling_requirements" to Schema.string(),
            "maintenance_level" to Schema.string(),
            "hair_length_required" to Schema.string(),
            "suggested_service_id" to Schema.string(),
            "suggested_service_name" to Schema.string(),
          )
        )
      ),
      "alternative_styles" to Schema.array(Schema.string()),
      "disclaimer" to Schema.string(),
    )
  )

  private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        maxOutputTokens = 1024
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = textSystemPrompt,
    )

  private fun createVisionJsonModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        responseMimeType = "application/json"
        responseSchema = faceAnalysisSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = visionSystemPrompt,
    )

  // Fast interactive defaults: gemini-3.5-flash-lite with MINIMAL thinking + automatic gemini-4-hydrogen failover.
  private val primaryModel by lazy {
    createTextModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
  }

  private val fallbackModel by lazy {
    createTextModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
  }

  private val primaryVisionModel by lazy {
    createVisionJsonModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
  }

  private val fallbackVisionModel by lazy {
    createVisionJsonModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
  }

  private val tryOnModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-nano-banana-2.1",
      generationConfig = generationConfig {
        responseModalities = listOf(ResponseModality.IMAGE)
        thinkingConfig = thinkingConfig {
          thinkingLevel = ThinkingLevel.MINIMAL
        }
      },
    )
  }

  private val fallbackTryOnModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.1-flash-lite-image",
      generationConfig = generationConfig {
        responseModalities = listOf(ResponseModality.IMAGE)
      },
    )
  }

  private val _uiState = MutableStateFlow<SalonAiUiState>(SalonAiUiState.Idle)
  val uiState: StateFlow<SalonAiUiState> = _uiState.asStateFlow()

  private val _photoBitmap = MutableStateFlow<Bitmap?>(null)
  val photoBitmap: StateFlow<Bitmap?> = _photoBitmap.asStateFlow()

  private var optimizedPayload: OptimizedSelfiePayload? = null
  private var askJob: Job? = null
  private var analysisJob: Job? = null
  private var tryOnJob: Job? = null
  private var inFlightAnalysisKey: String? = null

  private val analysisCache = object : LinkedHashMap<String, FaceAnalysisResult>(MAX_ANALYSIS_CACHE + 2, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FaceAnalysisResult>?): Boolean =
      size > MAX_ANALYSIS_CACHE
  }

  private val tryOnCache = object : LinkedHashMap<String, Bitmap>(MAX_TRY_ON_CACHE + 2, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
      size > MAX_TRY_ON_CACHE
  }

  private val _consentGiven = MutableStateFlow(false)
  val consentGiven: StateFlow<Boolean> = _consentGiven.asStateFlow()

  private val _isPreparingPhoto = MutableStateFlow(false)
  val isPreparingPhoto: StateFlow<Boolean> = _isPreparingPhoto.asStateFlow()

  private val _photoError = MutableStateFlow<String?>(null)
  val photoError: StateFlow<String?> = _photoError.asStateFlow()

  private val _analysisState = MutableStateFlow<FaceAnalysisUiState>(FaceAnalysisUiState.Idle)
  val analysisState: StateFlow<FaceAnalysisUiState> = _analysisState.asStateFlow()

  private val _tryOnState = MutableStateFlow(TryOnState())
  val tryOnState: StateFlow<TryOnState> = _tryOnState.asStateFlow()

  private val _metrics = MutableStateFlow(AiPerformanceMetrics())
  val metrics: StateFlow<AiPerformanceMetrics> = _metrics.asStateFlow()

  private val _favoriteStyles = MutableStateFlow<Set<String>>(emptySet())
  val favoriteStyles: StateFlow<Set<String>> = _favoriteStyles.asStateFlow()

  private val _statusNotice = MutableStateFlow<String?>(null)
  val statusNotice: StateFlow<String?> = _statusNotice.asStateFlow()

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private fun friendlyErrorMessage(e: Exception, defaultMsg: String): String {
    val raw = e.localizedMessage.orEmpty()
    val lower = raw.lowercase()
    return when {
      e is QuotaExceededException || "429" in lower || "rate limit" in lower || "resource_exhausted" in lower ->
        "Atul Advisor is handling high request traffic right now. Please wait a moment and tap Retry."
      e is TimeoutCancellationException || e is RequestTimeoutException ->
        "Atul Advisor took longer than expected to respond. Your selfie is still ready — please tap Retry."
      "app check" in lower ->
        "Atul Advisor verification could not be completed. Please retry in a moment."
      else -> raw.ifBlank { defaultMsg }
    }
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient error; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  fun askAdvisor(question: String, catalogSummary: String, languageLabel: String) {
    val cleanQuestion = question.trim()
    if (cleanQuestion.isEmpty()) {
      _uiState.value = SalonAiUiState.Error("Please enter a styling question for Atul Advisor.")
      return
    }
    val prompt = buildString {
      append("Language: ").append(languageLabel).append('\n')
      if (catalogSummary.isNotBlank()) {
        append("Services:\n").append(catalogSummary).append('\n')
      }
      append("Question: ").append(cleanQuestion)
    }

    askJob?.cancel()
    askJob = viewModelScope.launch {
      _uiState.value = SalonAiUiState.Loading
      try {
        val fullText = runWithFallback(primaryModel, fallbackModel) { model ->
          val accumulated = StringBuilder()
          model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
              accumulated.append(delta)
              _uiState.value = SalonAiUiState.Streaming(accumulated.toString())
            }
          }
          accumulated.toString()
        }
        if (fullText.isNotBlank()) {
          _uiState.value = SalonAiUiState.Success(fullText)
        } else {
          _uiState.value = SalonAiUiState.Error("Atul Advisor returned an empty response. Please try again.")
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Streaming timed out after fallback attempt", e)
        _uiState.value = SalonAiUiState.Error("Request timed out. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Atul Advisor Q&A failed", e)
        _uiState.value = SalonAiUiState.Error(
          friendlyErrorMessage(e, "Unable to reach Atul Advisor right now."),
        )
      }
    }
  }

  fun setConsent(consent: Boolean) {
    _consentGiven.value = consent
  }

  fun setPhotoError(message: String?) {
    _photoError.value = message
  }

  fun clearStatusNotice() {
    _statusNotice.value = null
  }

  fun loadPhotoFromUri(context: Context, uri: Uri) {
    analysisJob?.cancel()
    tryOnJob?.cancel()
    inFlightAnalysisKey = null
    viewModelScope.launch {
      _isPreparingPhoto.value = true
      _photoError.value = null
      try {
        val payload = withContext(Dispatchers.IO) {
          SalonAiImageOptimizer.loadAndOptimize(context, uri)
        }
        optimizedPayload = payload
        _photoBitmap.value = payload.tryOnBitmap
        _analysisState.value = FaceAnalysisUiState.Idle
        _tryOnState.value = TryOnState()
        _metrics.value = AiPerformanceMetrics(
          imagePrepMs = payload.prepTimeMs,
          originalBytes = payload.originalBytes,
          optimizedBytes = payload.optimizedBytes,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Failed to optimize image from uri", e)
        _photoError.value = e.localizedMessage ?: "Unable to prepare selected photo."
      } finally {
        _isPreparingPhoto.value = false
      }
    }
  }

  internal fun setPreparedSelfieForTest(payload: OptimizedSelfiePayload) {
    optimizedPayload = payload
    _photoBitmap.value = payload.tryOnBitmap
    _analysisState.value = FaceAnalysisUiState.Idle
    _tryOnState.value = TryOnState()
    _photoError.value = null
    _metrics.value = AiPerformanceMetrics(
      imagePrepMs = payload.prepTimeMs,
      originalBytes = payload.originalBytes,
      optimizedBytes = payload.optimizedBytes,
    )
  }

  internal fun seedAnalysisCacheForTest(
    photoHash: String,
    services: List<SalonService>,
    languageLabel: String,
    result: FaceAnalysisResult,
  ) {
    val key = buildAnalysisCacheKey(photoHash, services.filter { it.isActive }, languageLabel)
    analysisCache[key] = result
  }

  fun removePhoto() {
    analysisJob?.cancel()
    tryOnJob?.cancel()
    inFlightAnalysisKey = null
    optimizedPayload = null
    _photoBitmap.value = null
    _isPreparingPhoto.value = false
    _analysisState.value = FaceAnalysisUiState.Idle
    _tryOnState.value = TryOnState()
    _photoError.value = null
    _consentGiven.value = false
    _metrics.value = AiPerformanceMetrics()
  }

  fun cancelAnalysis() {
    analysisJob?.cancel()
    analysisJob = null
    inFlightAnalysisKey = null
    if (_analysisState.value is FaceAnalysisUiState.Analyzing) {
      _analysisState.value = FaceAnalysisUiState.Idle
    }
  }

  fun cancelTryOn() {
    tryOnJob?.cancel()
    tryOnJob = null
    if (_tryOnState.value.status == TryOnStatus.GENERATING) {
      _tryOnState.value = TryOnState()
    }
  }

  private fun buildAnalysisCacheKey(
    photoHash: String,
    activeServices: List<SalonService>,
    languageLabel: String,
  ): String {
    val sig = activeServices.joinToString(",") { "${it.id}:${it.name}" }
    return "$photoHash|$languageLabel|${sig.hashCode()}"
  }

  fun analyzeSelfie(services: List<SalonService>, languageLabel: String) {
    val previewBmp = _photoBitmap.value
    if (previewBmp == null) {
      _analysisState.value = FaceAnalysisUiState.Error("Please take a selfie or upload a photo first.")
      return
    }
    if (!_consentGiven.value) {
      _analysisState.value = FaceAnalysisUiState.Error("Please confirm photo analysis consent before proceeding.")
      return
    }

    val payload = optimizedPayload ?: SalonAiImageOptimizer.optimizeBitmapPair(previewBmp).also {
      optimizedPayload = it
    }
    val activeServices = services.filter { it.isActive }
    val cacheKey = buildAnalysisCacheKey(payload.photoHash, activeServices, languageLabel)

    // Deduplicate rapid repeated clicks on the same photo/catalog request.
    if (inFlightAnalysisKey == cacheKey && analysisJob?.isActive == true) {
      return
    }

    val cachedResult = analysisCache[cacheKey]
    if (cachedResult != null) {
      val startedAt = SystemClock.elapsedRealtime()
      val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L)
      _metrics.update {
        it.copy(
          imagePrepMs = payload.prepTimeMs,
          analysisMs = elapsed,
          recommendationMs = 0L,
          totalMs = payload.prepTimeMs + elapsed,
          originalBytes = payload.originalBytes,
          optimizedBytes = payload.optimizedBytes,
          analysisCacheHit = true,
        )
      }
      _analysisState.value = FaceAnalysisUiState.Success(cachedResult)
      return
    }

    val catalogCompactLines = activeServices.take(15).joinToString("\n") {
      "${it.id}|${it.name}|${it.category}|${it.priceInr}|${it.durationMinutes}m"
    }
    val targetLangName = when (languageLabel.lowercase()) {
      "marathi", "mr", "मराठी" -> "मराठी (Marathi)"
      "hindi", "hi", "हिन्दी" -> "हिन्दी (Hindi)"
      else -> "English"
    }
    val prompt = buildString {
      append("CRITICAL INSTRUCTION: You MUST write the complete facial analysis, style summary, and ALL recommendations strictly and naturally in ").append(targetLangName).append(".\n")
      append("- If the language is Marathi (मराठी), all text fields must be in natural, fluent Marathi.\n")
      append("- If the language is Hindi (हिन्दी), all text fields must be in natural, fluent Hindi.\n")
      append("- Keep standard hairstyle names in English (e.g. 'Textured Crop Fade', 'Classic Side Part', 'Buzz Cut'), but write every explanation, why it suits, daily styling tips, maintenance requirements, and facial traits in ").append(targetLangName).append(".\n")
      append("- Do not mix English and Indian languages randomly. Maintain high quality, natural expression throughout.\n")
      append("Catalog of active Atul Salon services (id|name|category|price|duration):\n")
      append(catalogCompactLines.ifBlank { "haircut|Haircut|Hair cut|150|30m" })
      append('\n')
      append(
        "Return the JSON response adhering to the schema, with visible facial geometry, proportions, " +
          "hair characteristics, 5 ranked hairstyle recommendations matched to Catalog IDs, styling tips, " +
          "maintenance level (Easy/Medium/High in $targetLangName), alternative styles, and disclaimer in $targetLangName."
      )
    }

    analysisJob?.cancel()
    inFlightAnalysisKey = cacheKey
    analysisJob = viewModelScope.launch {
      val flowStart = SystemClock.elapsedRealtime()
      _analysisState.value = FaceAnalysisUiState.Analyzing(AnalysisStage.PREPARING_SELFIE)
      _tryOnState.value = TryOnState()
      try {
        _analysisState.value = FaceAnalysisUiState.Analyzing(AnalysisStage.ANALYZING_FEATURES)
        val modelStart = SystemClock.elapsedRealtime()
        var firstDeltaSeen = false

        val rawText = runWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
          val accumulated = StringBuilder()
          model.generateContentStream(
            content {
              image(payload.analysisBitmap)
              text(prompt)
            }
          ).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
              if (!firstDeltaSeen) {
                firstDeltaSeen = true
                _analysisState.value = FaceAnalysisUiState.Analyzing(AnalysisStage.FINDING_HAIRSTYLES)
              }
              accumulated.append(delta)
            }
          }
          accumulated.toString()
        }

        val modelEnd = SystemClock.elapsedRealtime()
        if (rawText.isBlank()) {
          _analysisState.value = FaceAnalysisUiState.Error(
            "Atul Advisor could not extract facial details. Please try another clear selfie.",
          )
          return@launch
        }

        _analysisState.value = FaceAnalysisUiState.Analyzing(AnalysisStage.PREPARING_RECOMMENDATIONS)
        val recStart = SystemClock.elapsedRealtime()
        val parsed = withContext(Dispatchers.Default) {
          val base = SalonAiJsonParser.parseFaceAnalysis(rawText)
          base.copy(
            recommendations = base.recommendations.map { rec ->
              val matchedSvc = activeServices.firstOrNull { it.id == rec.suggestedServiceId }
                ?: activeServices.firstOrNull { it.name.equals(rec.suggestedServiceName, ignoreCase = true) }
                ?: activeServices.firstOrNull { it.category.equals("Hair cut", ignoreCase = true) }
                ?: activeServices.firstOrNull()
              if (matchedSvc != null) {
                rec.copy(
                  suggestedServiceId = matchedSvc.id,
                  suggestedServiceName = matchedSvc.name,
                )
              } else rec
            }
          )
        }
        val recEnd = SystemClock.elapsedRealtime()

        analysisCache[cacheKey] = parsed
        val analysisMs = (modelEnd - modelStart).coerceAtLeast(1L)
        val recommendationMs = (recEnd - recStart).coerceAtLeast(1L)
        val totalMs = (recEnd - flowStart).coerceAtLeast(1L)
        _metrics.update {
          it.copy(
            imagePrepMs = payload.prepTimeMs,
            analysisMs = analysisMs,
            recommendationMs = recommendationMs,
            totalMs = payload.prepTimeMs + totalMs,
            originalBytes = payload.originalBytes,
            optimizedBytes = payload.optimizedBytes,
            analysisCacheHit = false,
          )
        }
        _analysisState.value = FaceAnalysisUiState.Success(parsed)
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Selfie analysis timed out", e)
        _analysisState.value = FaceAnalysisUiState.Error(friendlyErrorMessage(e, "Face analysis timed out. Please retry."))
      } catch (e: CancellationException) {
        if (_analysisState.value is FaceAnalysisUiState.Analyzing) {
          _analysisState.value = FaceAnalysisUiState.Idle
        }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Selfie analysis failed", e)
        _analysisState.value = FaceAnalysisUiState.Error(
          friendlyErrorMessage(e, "Atul Advisor could not analyze your selfie right now. Please tap Retry."),
        )
      } finally {
        if (inFlightAnalysisKey == cacheKey) {
          inFlightAnalysisKey = null
        }
      }
    }
  }

  fun generateVirtualTryOn(hairstyleName: String, extraNotes: String = "") {
    val bmp = _photoBitmap.value
    if (bmp == null) {
      _tryOnState.value = TryOnState(
        status = TryOnStatus.ERROR,
        targetHairstyle = hairstyleName,
        errorMessage = "Please upload or capture a clear photo first.",
      )
      return
    }
    if (!_consentGiven.value) {
      _tryOnState.value = TryOnState(
        status = TryOnStatus.ERROR,
        targetHairstyle = hairstyleName,
        errorMessage = "Please grant photo processing consent first.",
      )
      return
    }

    // Prevent duplicate concurrent requests for the same hairstyle
    if (_tryOnState.value.status == TryOnStatus.GENERATING && _tryOnState.value.targetHairstyle == hairstyleName) {
      return
    }

    val payload = optimizedPayload ?: SalonAiImageOptimizer.optimizeBitmapPair(bmp).also {
      optimizedPayload = it
    }
    val tryOnKey = "${payload.photoHash}|${hairstyleName.trim().lowercase()}"
    val cachedPreview = tryOnCache[tryOnKey]
    if (cachedPreview != null) {
      _tryOnState.value = TryOnState(
        status = TryOnStatus.READY,
        targetHairstyle = hairstyleName,
        previewBitmap = cachedPreview,
        showAfter = true,
        note = "Instant preview from Atul Advisor session cache. Salon cut results vary by hair density and texture.",
        cached = true,
        durationMs = 1L,
      )
      _metrics.update { it.copy(tryOnMs = 1L, tryOnCacheHit = true) }
      return
    }

    tryOnJob?.cancel()
    tryOnJob = viewModelScope.launch {
      val startedAt = SystemClock.elapsedRealtime()
      _tryOnState.value = TryOnState(
        status = TryOnStatus.GENERATING,
        targetHairstyle = hairstyleName,
      )
      try {
        val editPrompt = buildString {
          append("You are an expert hair stylist editor for Atul Salon. Apply a realistic '$hairstyleName' haircut to this exact customer portrait. ")
          if (extraNotes.isNotBlank()) {
            append("Styling notes: $extraNotes. ")
          }
          append(
            "CRITICAL PRESERVATION RULES:\n" +
              "- Change ONLY the haircut to the '$hairstyleName' hairstyle realistically fitted to the customer's head shape and natural hairline.\n" +
              "- Preserve 100% of the customer's face, identity, skin tone, facial features (eyes, nose, mouth), expressions, facial hair, clothing, and background.\n" +
              "- Produce a natural, photorealistic high-fidelity photo edit."
          )
        }
        val outputBitmap = withTimeout(TRY_ON_TIMEOUT_MS) {
          try {
            val response = tryOnModel.generateContent(
              content {
                image(payload.tryOnBitmap)
                text(editPrompt)
              }
            )
            response.candidates.firstOrNull()
              ?.content?.parts
              ?.filterIsInstance<ImagePart>()
              ?.firstOrNull()
              ?.image
          } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            Log.w(TAG, "Primary try-on model hit issue; trying fallback image model", e)
            val fallbackResponse = fallbackTryOnModel.generateContent(
              content {
                image(payload.tryOnBitmap)
                text(editPrompt)
              }
            )
            fallbackResponse.candidates.firstOrNull()
              ?.content?.parts
              ?.filterIsInstance<ImagePart>()
              ?.firstOrNull()
              ?.image
          }
        }
        val elapsedMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L)
        if (outputBitmap != null) {
          tryOnCache[tryOnKey] = outputBitmap
          _tryOnState.value = TryOnState(
            status = TryOnStatus.READY,
            targetHairstyle = hairstyleName,
            previewBitmap = outputBitmap,
            showAfter = true,
            note = "AI preview generated by Atul Advisor on your selfie. Salon cut results vary by natural hair density and texture.",
            cached = false,
            durationMs = elapsedMs,
          )
          _metrics.update { it.copy(tryOnMs = elapsedMs, tryOnCacheHit = false) }
        } else {
          _tryOnState.value = TryOnState(
            status = TryOnStatus.ERROR,
            targetHairstyle = hairstyleName,
            errorMessage = "No preview image was returned for \"$hairstyleName\". Your recommended styles remain ready to book.",
          )
        }
      } catch (e: TimeoutCancellationException) {
        _tryOnState.value = TryOnState(
          status = TryOnStatus.ERROR,
          targetHairstyle = hairstyleName,
          errorMessage = "Virtual try-on timed out. Tap Try Now to retry.",
        )
      } catch (e: QuotaExceededException) {
        _tryOnState.value = TryOnState(
          status = TryOnStatus.ERROR,
          targetHairstyle = hairstyleName,
          errorMessage = "Atul Advisor image preview quota is busy right now. Please wait a moment and tap Retry.",
        )
      } catch (e: CancellationException) {
        if (_tryOnState.value.status == TryOnStatus.GENERATING) {
          _tryOnState.value = TryOnState()
        }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Virtual hairstyle try-on failed", e)
        _tryOnState.value = TryOnState(
          status = TryOnStatus.ERROR,
          targetHairstyle = hairstyleName,
          errorMessage = friendlyErrorMessage(
            e,
            "Virtual try-on is temporarily unavailable. Tap Retry to try again.",
          ),
        )
      }
    }
  }

  fun toggleBeforeAfter() {
    _tryOnState.update { it.copy(showAfter = !it.showAfter) }
  }

  fun toggleFavorite(hairstyleName: String) {
    _favoriteStyles.update { current ->
      if (hairstyleName in current) current - hairstyleName else current + hairstyleName
    }
  }

  fun downloadTryOnPreview(context: Context) {
    val bmp = _tryOnState.value.previewBitmap ?: return
    val style = _tryOnState.value.targetHairstyle ?: "hairstyle"
    val safeName = "AtulAdvisor_${style.replace(Regex("[^A-Za-z0-9]"), "_").take(24)}_${System.currentTimeMillis()}.png"
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        runCatching {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
              put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
              put(MediaStore.Images.Media.MIME_TYPE, "image/png")
              put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AtulSalon")
              put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
              ?: error("Unable to create image entry.")
            resolver.openOutputStream(uri)?.use { out ->
              bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Saved Atul Advisor preview to Pictures/AtulSalon"
          } else {
            val dir = File(context.cacheDir, "ai_previews").apply { mkdirs() }
            val outFile = File(dir, safeName)
            FileOutputStream(outFile).use { out ->
              bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            "Saved Atul Advisor preview (${outFile.name})"
          }
        }
      }
      _statusNotice.value = result.getOrElse { it.localizedMessage ?: "Failed to save preview." }
    }
  }

  fun createTempCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val photoFile = File(dir, "selfie_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
  }

  fun clear() {
    askJob?.cancel()
    analysisJob?.cancel()
    tryOnJob?.cancel()
    inFlightAnalysisKey = null
    _uiState.value = SalonAiUiState.Idle
    _analysisState.value = FaceAnalysisUiState.Idle
    _tryOnState.value = TryOnState()
    _photoError.value = null
  }
}
