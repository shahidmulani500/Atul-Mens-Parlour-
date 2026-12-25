package com.example.firebase

import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject

data class FaceAnalysisResult(
  val isPhotoClear: Boolean,
  val photoQualityFeedback: String,
  val faceShape: String,
  val faceProportions: String,
  val hairlineVisibility: String,
  val existingHairstyle: String,
  val hairLength: String,
  val visibleHairTexture: String,
  val compatibilitySummary: String,
  val recommendations: List<HairstyleRecommendation>,
  val alternativeStyles: List<String>,
  val disclaimer: String,
)

data class HairstyleRecommendation(
  val rank: Int,
  val hairstyleName: String,
  val reasonItSuits: String,
  val stylingRequirements: String,
  val maintenanceLevel: String,
  val hairLengthRequired: String,
  val suggestedServiceId: String,
  val suggestedServiceName: String,
)

enum class AnalysisStage {
  IDLE,
  PREPARING_SELFIE,
  ANALYZING_FEATURES,
  FINDING_HAIRSTYLES,
  PREPARING_RECOMMENDATIONS,
}

data class AiPerformanceMetrics(
  val imagePrepMs: Long = 0L,
  val analysisMs: Long = 0L,
  val recommendationMs: Long = 0L,
  val tryOnMs: Long = 0L,
  val totalMs: Long = 0L,
  val originalBytes: Int = 0,
  val optimizedBytes: Int = 0,
  val analysisCacheHit: Boolean = false,
  val tryOnCacheHit: Boolean = false,
)

enum class TryOnStatus {
  IDLE,
  GENERATING,
  READY,
  ERROR,
}

data class TryOnState(
  val status: TryOnStatus = TryOnStatus.IDLE,
  val targetHairstyle: String? = null,
  val previewBitmap: Bitmap? = null,
  val showAfter: Boolean = true,
  val errorMessage: String? = null,
  val note: String? = null,
  val cached: Boolean = false,
  val durationMs: Long = 0L,
)

object SalonAiJsonParser {
  private val ALLOWED_FACE_SHAPES = setOf("Oval", "Round", "Square", "Rectangle", "Heart", "Diamond")
  private val SHAPE_MAPPINGS = mapOf(
    "oval" to "Oval",
    "अंडाकृती" to "Oval",
    "अंडाकार" to "Oval",
    "round" to "Round",
    "गोल" to "Round",
    "square" to "Square",
    "चौकोनी" to "Square",
    "चौकोर" to "Square",
    "rectangle" to "Rectangle",
    "आयताकृती" to "Rectangle",
    "आयताकार" to "Rectangle",
    "heart" to "Heart",
    "हृदयाकृती" to "Heart",
    "हृदयाकार" to "Heart",
    "diamond" to "Diamond",
    "हिऱ्यासारखा" to "Diamond",
    "डायमंड" to "Diamond",
  )

  fun parseFaceAnalysis(rawJson: String): FaceAnalysisResult {
    val cleaned = rawJson.trim()
      .removePrefix("```json")
      .removePrefix("```")
      .removeSuffix("```")
      .trim()
    val json = JSONObject(cleaned)
    val isClear = json.optBoolean("is_photo_clear", true)
    val rawShape = json.optString("face_shape", "Oval").trim()
    val normalizedShape = SHAPE_MAPPINGS[rawShape.lowercase()]
      ?: ALLOWED_FACE_SHAPES.firstOrNull { it.equals(rawShape, ignoreCase = true) }
      ?: rawShape.ifBlank { "Oval" }

    val recsArray = json.optJSONArray("recommendations") ?: JSONArray()
    val recommendations = (0 until recsArray.length()).mapNotNull { idx ->
      val o = recsArray.optJSONObject(idx) ?: return@mapNotNull null
      val name = o.optString("hairstyle_name").trim()
      if (name.isBlank()) return@mapNotNull null
      HairstyleRecommendation(
        rank = o.optInt("rank", idx + 1),
        hairstyleName = name,
        reasonItSuits = o.optString("why_it_suits", "").trim(),
        stylingRequirements = o.optString("styling_requirements", "").trim(),
        maintenanceLevel = o.optString("maintenance_level", "Medium").trim(),
        hairLengthRequired = o.optString("hair_length_required", "Medium").trim(),
        suggestedServiceId = o.optString("suggested_service_id", "").trim(),
        suggestedServiceName = o.optString("suggested_service_name", "Haircut").trim(),
      )
    }.sortedBy { it.rank }.take(5)

    val altArray = json.optJSONArray("alternative_styles") ?: JSONArray()
    val alternatives = (0 until altArray.length()).mapNotNull { idx ->
      altArray.optString(idx).trim().takeIf { it.isNotBlank() }
    }.take(4)

    return FaceAnalysisResult(
      isPhotoClear = isClear,
      photoQualityFeedback = json.optString("photo_quality_feedback", "").trim(),
      faceShape = normalizedShape,
      faceProportions = json.optString("face_proportions", "").trim(),
      hairlineVisibility = json.optString("hairline_visibility", "").trim(),
      existingHairstyle = json.optString("existing_hairstyle", "").trim(),
      hairLength = json.optString("hair_length", "").trim(),
      visibleHairTexture = json.optString("visible_hair_texture", "").trim(),
      compatibilitySummary = json.optString("compatibility_summary", "").trim(),
      recommendations = recommendations,
      alternativeStyles = alternatives,
      disclaimer = json.optString(
        "disclaimer",
        "Atul Advisor suggestions are approximate visual estimates based on visible photo proportions. Consult your stylist at Atul Salon before finalising your cut.",
      ).trim(),
    )
  }
}
