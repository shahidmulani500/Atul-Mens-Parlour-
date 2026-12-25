package com.example.firebase

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.i18n.salonStrings
import com.example.model.SalonService
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedBg
import com.example.ui.theme.StatusBookedText
import com.example.ui.theme.StatusFreeBg
import com.example.ui.theme.StatusFreeText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText

@Composable
fun SalonAiStyleCard(
  services: List<SalonService>,
  languageLabel: String,
  focusSignal: Int = 0,
  onBookWithHairstyle: (serviceId: String, hairstyleName: String, notes: String) -> Unit = { _, _, _ -> },
  onSaveFavoriteToCloud: ((faceShape: String, hairstyleName: String, serviceId: String?, notes: String) -> Unit)? = null,
  modifier: Modifier = Modifier,
  aiViewModel: SalonAiViewModel = viewModel(),
) {
  val t = salonStrings()
  val context = LocalContext.current
  val uiState by aiViewModel.uiState.collectAsStateWithLifecycle()
  val photoBitmap by aiViewModel.photoBitmap.collectAsStateWithLifecycle()
  val isPreparingPhoto by aiViewModel.isPreparingPhoto.collectAsStateWithLifecycle()
  val consentGiven by aiViewModel.consentGiven.collectAsStateWithLifecycle()
  val photoError by aiViewModel.photoError.collectAsStateWithLifecycle()
  val analysisState by aiViewModel.analysisState.collectAsStateWithLifecycle()
  val tryOnState by aiViewModel.tryOnState.collectAsStateWithLifecycle()
  val metrics by aiViewModel.metrics.collectAsStateWithLifecycle()
  val favorites by aiViewModel.favoriteStyles.collectAsStateWithLifecycle()
  val statusNotice by aiViewModel.statusNotice.collectAsStateWithLifecycle()

  var showUploadWorkspace by rememberSaveable { mutableStateOf(false) }
  var modeTab by rememberSaveable { mutableStateOf(0) } // 0 = Selfie & Try-On, 1 = Ask Atul Advisor
  var question by rememberSaveable { mutableStateOf("") }
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

  LaunchedEffect(focusSignal) {
    if (focusSignal > 0) {
      showUploadWorkspace = true
      modeTab = 0
    }
  }

  LaunchedEffect(photoBitmap) {
    if (photoBitmap != null) {
      showUploadWorkspace = true
    }
  }

  val catalogSummary = remember(services) {
    services.filter { it.isActive }.take(12).joinToString("\n") {
      "- ${it.name} (₹${it.priceInr}, ${it.durationMinutes} min)"
    }
  }

  val cameraLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.TakePicture()
  ) { ok ->
    val uri = pendingCameraUri
    if (ok && uri != null) {
      showUploadWorkspace = true
      aiViewModel.loadPhotoFromUri(context, uri)
    } else if (!ok) {
      aiViewModel.setPhotoError(t["ai_camera_cancelled"])
    }
  }

  val galleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      showUploadWorkspace = true
      aiViewModel.loadPhotoFromUri(context, uri)
    }
  }

  val cameraPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      val uri = aiViewModel.createTempCameraUri(context)
      pendingCameraUri = uri
      cameraLauncher.launch(uri)
    } else {
      aiViewModel.setPhotoError(t["ai_camera_denied_fallback"])
    }
  }

  fun launchSelfieCapture() {
    val hasPermission = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.CAMERA,
    ) == PackageManager.PERMISSION_GRANTED
    if (hasPermission) {
      val uri = aiViewModel.createTempCameraUri(context)
      pendingCameraUri = uri
      cameraLauncher.launch(uri)
    } else {
      cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  fun launchGalleryUpload() {
    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
  }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, SalonTheme.colors.accent.copy(alpha = 0.45f)),
    modifier = modifier.fillMaxWidth().testTag("atul_advisor_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Brand Header: Atul Advisor + exact required subtitle
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = SalonTheme.colors.accent,
          )
          Column {
            Text(
              text = t["ai_advisor_title"],
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = t["ai_advisor_subtitle"],
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (uiState !is SalonAiUiState.Idle || photoBitmap != null || analysisState !is FaceAnalysisUiState.Idle) {
          IconButton(
            onClick = {
              aiViewModel.clear()
              aiViewModel.removePhoto()
            },
            modifier = Modifier.testTag("atul_advisor_clear_button"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = t["ai_clear_session"])
          }
        }
      }

      // Mode Toggle: Selfie & Try-On vs Quick Ask
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(
            0 to t["ai_tab_photo_analysis"],
            1 to t["ai_tab_quick_ask"],
          ).forEach { (idx, label) ->
            val active = modeTab == idx
            Surface(
              shape = RoundedCornerShape(50),
              color = if (active) SalonTheme.colors.actionDark else SalonTheme.colors.surfaceContainerLow,
              border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(50))
                .clickable { modeTab = idx }
                .testTag("ai_mode_tab_$idx"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (active) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }

        if (modeTab == 0) {
          // Selfie / Photo Capture Buttons
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = ::launchSelfieCapture,
              enabled = !isPreparingPhoto && analysisState !is FaceAnalysisUiState.Analyzing,
              shape = RoundedCornerShape(50),
              modifier = Modifier.weight(1f).height(48.dp).testTag("ai_take_selfie_button"),
            ) {
              Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(t["ai_take_selfie"])
            }
            OutlinedButton(
              onClick = ::launchGalleryUpload,
              enabled = !isPreparingPhoto && analysisState !is FaceAnalysisUiState.Analyzing,
              shape = RoundedCornerShape(50),
              modifier = Modifier.weight(1f).height(48.dp).testTag("ai_upload_photo_button"),
            ) {
              Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(t["ai_upload_photo"])
            }
          }

          if (isPreparingPhoto) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = SalonTheme.colors.surfaceContainerLow,
              modifier = Modifier.fillMaxWidth().testTag("ai_preparing_banner"),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(t["ai_stage_preparing"], style = MaterialTheme.typography.bodySmall)
              }
            }
          }

          if (!photoError.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = StatusPendingBg,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = photoError.orEmpty(),
                  style = MaterialTheme.typography.bodySmall,
                  color = StatusPendingText,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { aiViewModel.setPhotoError(null) }) {
                  Icon(Icons.Filled.Close, contentDescription = t["close"], tint = StatusPendingText)
                }
              }
            }
          }

          // Photo Preview & Privacy Consent
          val currentBmp = photoBitmap
          if (currentBmp != null) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SalonTheme.colors.surfaceContainerLow),
            ) {
              Image(
                bitmap = currentBmp.asImageBitmap(),
                contentDescription = t["ai_selfie_preview_desc"],
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(220.dp)
                  .testTag("ai_selfie_preview"),
              )
              Row(
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(50),
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                ) {
                  IconButton(
                    onClick = ::launchSelfieCapture,
                    modifier = Modifier.testTag("ai_retake_button"),
                  ) {
                    Icon(Icons.Filled.Refresh, contentDescription = t["ai_retake_photo"])
                  }
                }
                Surface(
                  shape = RoundedCornerShape(50),
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                ) {
                  IconButton(
                    onClick = { aiViewModel.removePhoto() },
                    modifier = Modifier.testTag("ai_remove_photo_button"),
                  ) {
                    Icon(Icons.Filled.Delete, contentDescription = t["ai_remove_photo"], tint = StatusBookedText)
                  }
                }
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { aiViewModel.setConsent(!consentGiven) }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = consentGiven,
                onCheckedChange = { aiViewModel.setConsent(it) },
                modifier = Modifier.testTag("ai_consent_checkbox"),
              )
              Text(
                text = t["ai_consent_text"],
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
              )
            }

            val analyzingState = analysisState as? FaceAnalysisUiState.Analyzing
            if (analyzingState != null) {
              val stageLabel = when (analyzingState.stage) {
                AnalysisStage.IDLE,
                AnalysisStage.PREPARING_SELFIE -> t["ai_stage_preparing"]
                AnalysisStage.ANALYZING_FEATURES -> t["ai_stage_analyzing"]
                AnalysisStage.FINDING_HAIRSTYLES -> t["ai_stage_finding"]
                AnalysisStage.PREPARING_RECOMMENDATIONS -> t["ai_stage_recommendations"]
              }
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = SalonTheme.colors.surfaceContainerLow,
                border = BorderStroke(1.dp, SalonTheme.colors.accent.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("ai_stage_card"),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                  Text(
                    text = stageLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.weight(1f),
                  )
                  OutlinedButton(
                    onClick = { aiViewModel.cancelAnalysis() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(48.dp).testTag("ai_cancel_analysis_button"),
                  ) {
                    Text(t["ai_cancel_btn"])
                  }
                }
              }
            } else {
              Button(
                onClick = { aiViewModel.analyzeSelfie(services, languageLabel) },
                enabled = consentGiven,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                  containerColor = SalonTheme.colors.actionDark,
                  contentColor = SalonTheme.colors.onActionDark,
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_analyze_selfie_button"),
              ) {
                Icon(Icons.Filled.FaceRetouchingNatural, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(t["ai_analyze_cta"])
              }
            }
          } else if (!isPreparingPhoto) {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = SalonTheme.colors.surfaceContainerLow,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = t["ai_photo_privacy_hint"],
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          // Analysis Results + Top 5 Recommendations + Try-On Preview
          when (val aState = analysisState) {
            FaceAnalysisUiState.Idle, is FaceAnalysisUiState.Analyzing -> Unit
            is FaceAnalysisUiState.Error -> {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = StatusBookedBg,
                border = BorderStroke(1.dp, StatusBookedText.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().testTag("ai_analysis_error"),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Text(
                    text = aState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusBookedText,
                    modifier = Modifier.weight(1f),
                  )
                  if (photoBitmap != null && consentGiven) {
                    OutlinedButton(
                      onClick = { aiViewModel.analyzeSelfie(services, languageLabel) },
                      shape = RoundedCornerShape(50),
                      modifier = Modifier.height(48.dp).testTag("ai_retry_analysis_button"),
                    ) {
                      Text(t["ai_retry_btn"])
                    }
                  }
                }
              }
            }
            is FaceAnalysisUiState.Success -> {
              val res = aState.result
              if (metrics.totalMs > 0L) {
                val secsStr = "%.2f".format(metrics.totalMs / 1000.0)
                val kb = (metrics.optimizedBytes / 1024).coerceAtLeast(1)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Surface(
                    shape = RoundedCornerShape(50),
                    color = SalonTheme.colors.surfaceContainerLow,
                    modifier = Modifier.testTag("ai_perf_badge"),
                  ) {
                    Text(
                      text = t["ai_perf_summary", secsStr, kb],
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                  }
                  if (metrics.analysisCacheHit) {
                    Surface(
                      shape = RoundedCornerShape(50),
                      color = StatusFreeBg,
                      modifier = Modifier.testTag("ai_cached_badge"),
                    ) {
                      Text(
                        text = t["ai_cached_badge"],
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusFreeText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                      )
                    }
                  }
                }
              }

              if (!res.isPhotoClear) {
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = StatusPendingBg,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t["ai_unclear_photo_title"], style = MaterialTheme.typography.titleSmall, color = StatusPendingText)
                    Text(
                      res.photoQualityFeedback.ifBlank { t["ai_unclear_photo_body"] },
                      style = MaterialTheme.typography.bodySmall,
                      color = StatusPendingText,
                    )
                  }
                }
              } else {
                // Structured Visible Traits Card
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = SalonTheme.colors.surfaceContainerLow,
                  modifier = Modifier.fillMaxWidth().testTag("ai_analysis_summary_card"),
                ) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                      text = "${t["ai_face_shape"]}: ${res.faceShape}",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                      color = SalonTheme.colors.accent,
                    )
                    if (res.faceProportions.isNotBlank()) {
                      Text("${t["ai_proportions"]}: ${res.faceProportions}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (res.hairlineVisibility.isNotBlank()) {
                      Text("${t["ai_hairline"]}: ${res.hairlineVisibility}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (res.existingHairstyle.isNotBlank() || res.hairLength.isNotBlank() || res.visibleHairTexture.isNotBlank()) {
                      Text(
                        listOfNotNull(
                          res.existingHairstyle.takeIf { it.isNotBlank() }?.let { "${t["ai_existing_style"]}: $it" },
                          res.hairLength.takeIf { it.isNotBlank() }?.let { "${t["ai_hair_length"]}: $it" },
                          res.visibleHairTexture.takeIf { it.isNotBlank() }?.let { "${t["ai_hair_texture"]}: $it" },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                      )
                    }
                    if (res.compatibilitySummary.isNotBlank()) {
                      Text(res.compatibilitySummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                  }
                }

                // Virtual Hairstyle Try-On Viewer (On-demand per selected hairstyle, cached)
                if (tryOnState.status != TryOnStatus.IDLE) {
                  Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SalonTheme.colors.surfaceContainerLow,
                    border = BorderStroke(1.dp, SalonTheme.colors.accent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("ai_try_on_card"),
                  ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "${t["ai_try_on_title"]}: ${tryOnState.targetHairstyle.orEmpty()}",
                            style = MaterialTheme.typography.titleSmall,
                          )
                          Text(
                            text = if (tryOnState.cached) "${t["ai_generated_preview_badge"]} · ${t["ai_cached_badge"]}" else t["ai_generated_preview_badge"],
                            style = MaterialTheme.typography.labelSmall,
                            color = SalonTheme.colors.accent,
                          )
                        }
                        if (tryOnState.status == TryOnStatus.READY && currentBmp != null) {
                          OutlinedButton(
                            onClick = { aiViewModel.toggleBeforeAfter() },
                            modifier = Modifier.height(48.dp).testTag("ai_before_after_toggle"),
                          ) {
                            Icon(Icons.Filled.Compare, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (tryOnState.showAfter) t["ai_after_label"] else t["ai_before_label"])
                          }
                        } else if (tryOnState.status == TryOnStatus.GENERATING) {
                          OutlinedButton(
                            onClick = { aiViewModel.cancelTryOn() },
                            modifier = Modifier.height(48.dp).testTag("ai_cancel_tryon_button"),
                          ) {
                            Text(t["ai_cancel_btn"])
                          }
                        }
                      }

                      when (tryOnState.status) {
                        TryOnStatus.IDLE -> Unit
                        TryOnStatus.GENERATING -> {
                          Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center,
                          ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                              CircularProgressIndicator()
                              Text(t["ai_generating_preview"], style = MaterialTheme.typography.bodySmall)
                            }
                          }
                        }
                        TryOnStatus.READY -> {
                          val shownBmp = if (tryOnState.showAfter) tryOnState.previewBitmap else currentBmp
                          if (shownBmp != null) {
                            Image(
                              bitmap = shownBmp.asImageBitmap(),
                              contentDescription = tryOnState.targetHairstyle ?: t["ai_try_on_title"],
                              contentScale = ContentScale.Crop,
                              modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .testTag("ai_try_on_image"),
                            )
                          }
                          tryOnState.note?.let { note ->
                            Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                          }
                          Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                          ) {
                            OutlinedButton(
                              onClick = { aiViewModel.downloadTryOnPreview(context) },
                              modifier = Modifier.weight(1f).height(48.dp).testTag("ai_download_preview_button"),
                            ) {
                              Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                              Spacer(Modifier.width(4.dp))
                              Text(t["ai_save_preview"])
                            }
                            Button(
                              onClick = {
                                val rec = res.recommendations.firstOrNull {
                                  it.hairstyleName.equals(tryOnState.targetHairstyle, ignoreCase = true)
                                } ?: res.recommendations.firstOrNull()
                                if (rec != null) {
                                  onBookWithHairstyle(rec.suggestedServiceId, rec.hairstyleName, rec.reasonItSuits)
                                }
                              },
                              modifier = Modifier.weight(1f).height(48.dp).testTag("ai_book_tryon_button"),
                            ) {
                              Icon(Icons.Filled.EventAvailable, contentDescription = null, modifier = Modifier.size(16.dp))
                              Spacer(Modifier.width(4.dp))
                              Text(t["ai_book_hairstyle"])
                            }
                          }
                        }
                        TryOnStatus.ERROR -> {
                          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                              text = tryOnState.errorMessage.orEmpty(),
                              style = MaterialTheme.typography.bodySmall,
                              color = StatusBookedText,
                              modifier = Modifier.testTag("ai_try_on_error"),
                            )
                            Text(
                              text = t["ai_tryon_unavailable_note"],
                              style = MaterialTheme.typography.labelSmall,
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                          }
                        }
                      }
                    }
                  }
                }

                // Top 5 Ranked Hairstyle Recommendations
                Text(
                  text = t["ai_top_recommendations", res.recommendations.size],
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )

                res.recommendations.forEach { rec ->
                  val isFav = rec.hairstyleName in favorites
                  Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SalonTheme.colors.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("ai_recommendation_${rec.rank}"),
                  ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "#${rec.rank} · ${rec.hairstyleName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                          )
                          Text(
                            text = "${t["ai_matched_service"]}: ${rec.suggestedServiceName} · ${rec.maintenanceLevel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusFreeText,
                          )
                        }
                        IconButton(
                          onClick = {
                            aiViewModel.toggleFavorite(rec.hairstyleName)
                            onSaveFavoriteToCloud?.invoke(
                              res.faceShape,
                              rec.hairstyleName,
                              rec.suggestedServiceId,
                              rec.reasonItSuits,
                            )
                          },
                          modifier = Modifier.testTag("ai_favorite_${rec.rank}"),
                        ) {
                          Icon(
                            imageVector = if (isFav) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = t["ai_save_favorite"],
                            tint = if (isFav) SalonTheme.colors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                      }

                      Text(rec.reasonItSuits, style = MaterialTheme.typography.bodySmall)
                      Text(
                        "${t["ai_styling_req"]}: ${rec.stylingRequirements} · ${t["ai_length_req"]}: ${rec.hairLengthRequired}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )

                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        OutlinedButton(
                          onClick = { aiViewModel.generateVirtualTryOn(rec.hairstyleName, rec.stylingRequirements) },
                          enabled = tryOnState.status != TryOnStatus.GENERATING,
                          shape = RoundedCornerShape(50),
                          modifier = Modifier.weight(1f).height(48.dp).testTag("ai_try_on_btn_${rec.rank}"),
                        ) {
                          Text(t["ai_try_on_cta"])
                        }
                        Button(
                          onClick = {
                            onBookWithHairstyle(rec.suggestedServiceId, rec.hairstyleName, rec.reasonItSuits)
                          },
                          shape = RoundedCornerShape(50),
                          colors = ButtonDefaults.buttonColors(
                            containerColor = SalonTheme.colors.actionDark,
                            contentColor = SalonTheme.colors.onActionDark,
                          ),
                          modifier = Modifier.weight(1f).height(48.dp).testTag("ai_book_btn_${rec.rank}"),
                        ) {
                          Text(t["ai_book_hairstyle"])
                        }
                      }
                    }
                  }
                }

                if (res.alternativeStyles.isNotEmpty()) {
                  Text(
                    text = "${t["ai_alternatives"]}: ${res.alternativeStyles.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                HorizontalDivider()
                Text(
                  text = res.disclaimer,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          if (!statusNotice.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = SalonTheme.colors.accent.copy(alpha = 0.14f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(statusNotice.orEmpty(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { aiViewModel.clearStatusNotice() }) {
                  Icon(Icons.Filled.Close, contentDescription = t["close"])
                }
              }
            }
          }
        } else {
          // Ask Atul Advisor Mode
          OutlinedTextField(
            value = question,
            onValueChange = { question = it },
            label = { Text(t["ai_question_hint"]) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("atul_advisor_input"),
          )

          Button(
            onClick = { aiViewModel.askAdvisor(question, catalogSummary, languageLabel) },
            enabled = uiState !is SalonAiUiState.Loading && uiState !is SalonAiUiState.Streaming && question.isNotBlank(),
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("atul_advisor_ask_button"),
          ) {
            if (uiState is SalonAiUiState.Loading) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(t["ai_thinking"])
            } else {
              Text(t["ai_get_suggestion"])
            }
          }

          when (val s = uiState) {
            SalonAiUiState.Idle, SalonAiUiState.Loading -> Unit
            is SalonAiUiState.Streaming -> {
              Text(
                text = s.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            is SalonAiUiState.Success -> {
              Text(
                text = s.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            is SalonAiUiState.Error -> {
              Text(
                text = s.message,
                style = MaterialTheme.typography.bodySmall,
                color = StatusBookedText,
              )
            }
          }
        }
      }
    }
  }
}
