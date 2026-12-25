package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.i18n.SalonTranslator
import com.example.i18n.salonStrings
import com.example.model.SalonReview
import com.example.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedText
import com.example.util.SalonTimeAndValidation

fun LazyListScope.adminReviewsModerationSection(
  reviews: List<SalonReview>,
  selectedFilter: String,
  onSelectFilter: (String) -> Unit,
  t: SalonTranslator,
  onModerateReview: (id: String, approvalStatus: String, isVisible: Boolean?, moderationNote: String?) -> Unit,
  onRequestReject: (SalonReview) -> Unit,
  onToggleVisibility: (id: String, visible: Boolean) -> Unit,
  onDeleteReview: (String) -> Unit,
) {
  val approvedVisible = reviews.filter { it.approvalStatus == "approved" && it.isVisible }
  val avgRating = if (approvedVisible.isEmpty()) 0.0 else approvedVisible.map { it.rating }.average()
  val pendingCount = reviews.count { it.approvalStatus == "pending" }
  val filtered = when (selectedFilter) {
    "pending" -> reviews.filter { it.approvalStatus == "pending" }
    "approved" -> reviews.filter { it.approvalStatus == "approved" }
    "rejected" -> reviews.filter { it.approvalStatus == "rejected" }
    else -> reviews
  }

  item {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = SalonTheme.colors.cardSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth().testTag("admin_reviews_summary_card"),
    ) {
      Row(
        modifier = Modifier.padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("${t["reviews_title"]} (${reviews.size})", style = MaterialTheme.typography.titleMedium)
          Text(
            t["rating_summary_count", "%.1f".format(avgRating), approvedVisible.size],
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        if (pendingCount > 0) {
          StatusPill(text = "${t["filter_pending"]}: $pendingCount", tone = "pending")
        }
      }
    }
  }

  item {
    val filters = listOf(
      "all" to t["filter_all"],
      "pending" to t["filter_pending"],
      "approved" to t["filter_approved"],
      "rejected" to t["filter_rejected"],
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(filters) { (key, label) ->
        FilterChip(
          selected = selectedFilter == key,
          onClick = { onSelectFilter(key) },
          label = { Text(label) },
          modifier = Modifier.testTag("admin_reviews_filter_$key"),
        )
      }
    }
  }

  if (filtered.isEmpty()) {
    item {
      EmptyStateCard(
        title = t["no_reviews_yet"],
        subtitle = t["reviews_title"],
      )
    }
  } else {
    items(filtered, key = { it.id }) { rev ->
      val tone = when (rev.approvalStatus.lowercase()) {
        "approved" -> if (rev.isVisible) "confirmed" else "neutral"
        "rejected" -> "rejected"
        else -> "pending"
      }
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().testTag("admin_review_card_${rev.id}"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Filled.Star, contentDescription = null, tint = SalonTheme.colors.accent)
              Text("${rev.rating}/5 · ${rev.customerName}", style = MaterialTheme.typography.titleSmall)
            }
            StatusPill(text = t.reviewApprovalStatus(rev.approvalStatus), tone = tone)
          }
          if (!rev.serviceName.isNullOrBlank() || !rev.stylistName.isNullOrBlank()) {
            val parts = buildList {
              if (!rev.serviceName.isNullOrBlank()) add(rev.serviceName)
              if (!rev.stylistName.isNullOrBlank()) add(rev.stylistName)
              if (rev.stylistRating != null) add("${t["stylist_rating_optional_label"]}: ${rev.stylistRating}/5")
            }
            Text(
              parts.joinToString(" • "),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          if (!rev.serviceExperience.isNullOrBlank()) {
            Text(
              "${t["service_experience_label"]}: ${rev.serviceExperience}",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Medium,
            )
          }
          if (rev.comment.isNotBlank()) {
            Text(rev.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
          }
          if (!rev.suggestions.isNullOrBlank()) {
            Text(
              "${t["suggestions_label"]}: ${rev.suggestions}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (!rev.moderationNote.isNullOrBlank()) {
            Text(
              "${t["moderation_note_label"]}: ${rev.moderationNote}",
              style = MaterialTheme.typography.labelSmall,
              color = StatusBookedText,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (rev.approvalStatus != "approved") {
              Button(
                onClick = { onModerateReview(rev.id, "approved", true, null) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.height(48.dp).testTag("approve_review_${rev.id}"),
              ) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(t["approve_btn"])
              }
            }
            if (rev.approvalStatus != "rejected") {
              OutlinedButton(
                onClick = { onRequestReject(rev) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.height(48.dp).testTag("reject_review_${rev.id}"),
              ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = StatusBookedText)
                Spacer(Modifier.width(4.dp))
                Text(t["reject_btn"], color = StatusBookedText)
              }
            }
            Spacer(Modifier.weight(1f))
            IconButton(
              onClick = { onToggleVisibility(rev.id, !rev.isVisible) },
              modifier = Modifier.testTag("toggle_review_visibility_${rev.id}"),
            ) {
              Icon(
                if (rev.isVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                contentDescription = if (rev.isVisible) t["hide_btn"] else t["show_btn"],
              )
            }
            IconButton(
              onClick = { onDeleteReview(rev.id) },
              modifier = Modifier.testTag("delete_review_${rev.id}"),
            ) {
              Icon(Icons.Filled.Delete, contentDescription = t["delete_btn"])
            }
          }
        }
      }
    }
  }
}

@Composable
fun AdminReviewRejectDialog(
  review: SalonReview,
  onDismiss: () -> Unit,
  onConfirmReject: (moderationNote: String?) -> Unit,
) {
  val t = salonStrings()
  var note by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${t["reject_btn"]} · ${review.customerName}") },
    text = {
      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text(t["moderation_note_label"]) },
        placeholder = { Text(t["moderation_note_hint"]) },
        modifier = Modifier.fillMaxWidth().testTag("admin_reject_review_note_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onConfirmReject(note.trim().ifBlank { null }) },
        colors = ButtonDefaults.buttonColors(containerColor = StatusBookedText),
        modifier = Modifier.testTag("admin_confirm_reject_review_btn"),
      ) {
        Text(t["reject_btn"])
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(t["cancel"]) }
    },
  )
}

@Composable
fun AdminAccountSettingsCard(
  profile: UserProfile?,
  isBusy: Boolean,
  snackbarMessage: String?,
  onChangePassword: (currentPassword: String, newPassword: String) -> Unit,
  onOpenCreateAdmin: () -> Unit,
  onRequestLogout: () -> Unit,
) {
  val t = salonStrings()
  var currentPassword by remember { mutableStateOf("") }
  var newPassword by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var showCurrent by remember { mutableStateOf(false) }
  var showNew by remember { mutableStateOf(false) }
  var showConfirm by remember { mutableStateOf(false) }
  var localError by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(snackbarMessage) {
    if (snackbarMessage == "Your password has been updated successfully.") {
      currentPassword = ""
      newPassword = ""
      confirmPassword = ""
      localError = null
    }
  }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(t["admin_panel"], style = MaterialTheme.typography.titleMedium)
        StatusPill(text = t["nav_admin"], tone = "confirmed")
      }
      Text("${t["full_name"]}: ${profile?.fullName.orEmpty()}", style = MaterialTheme.typography.bodyMedium)
      Text("${t["email_label"]}: ${profile?.email.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (!profile?.username.isNullOrBlank()) {
        Text("${t["admin_username_label"]}: ${profile?.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      OutlinedTextField(
        value = currentPassword,
        onValueChange = {
          currentPassword = it
          localError = null
        },
        label = { Text(t["current_password_label"]) },
        visualTransformation = if (showCurrent) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(
            onClick = { showCurrent = !showCurrent },
            modifier = Modifier.testTag("admin_toggle_current_password_visibility"),
          ) {
            Icon(
              if (showCurrent) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = if (showCurrent) t["hide_password"] else t["show_password"],
            )
          }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_current_password_input"),
      )
      OutlinedTextField(
        value = newPassword,
        onValueChange = {
          newPassword = it
          localError = null
        },
        label = { Text(t["new_password"]) },
        visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(
            onClick = { showNew = !showNew },
            modifier = Modifier.testTag("admin_toggle_new_password_visibility"),
          ) {
            Icon(
              if (showNew) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = if (showNew) t["hide_password"] else t["show_password"],
            )
          }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_new_password_input"),
      )
      OutlinedTextField(
        value = confirmPassword,
        onValueChange = {
          confirmPassword = it
          localError = null
        },
        label = { Text(t["confirm_new_password_label"]) },
        isError = localError != null,
        supportingText = localError?.let { msg -> { Text(msg) } },
        visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(
            onClick = { showConfirm = !showConfirm },
            modifier = Modifier.testTag("admin_toggle_confirm_password_visibility"),
          ) {
            Icon(
              if (showConfirm) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = if (showConfirm) t["hide_password"] else t["show_password"],
            )
          }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_confirm_password_input"),
      )
      Button(
        onClick = {
          when {
            currentPassword.isBlank() -> localError = t["err_current_password_required"]
            !SalonTimeAndValidation.isValidPassword(newPassword) -> localError = t["err_invalid_password"]
            newPassword != confirmPassword -> localError = t["err_password_mismatch"]
            else -> {
              localError = null
              onChangePassword(currentPassword, newPassword)
            }
          }
        },
        enabled = !isBusy && currentPassword.isNotBlank() && newPassword.isNotBlank() && confirmPassword.isNotBlank(),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_update_password_button"),
      ) { Text(t["update_password"]) }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onOpenCreateAdmin, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) {
          Text(t["create_admin"])
        }
        OutlinedButton(
          onClick = onRequestLogout,
          shape = RoundedCornerShape(50),
          border = BorderStroke(1.dp, StatusBookedText),
          modifier = Modifier.weight(1f).height(48.dp),
        ) {
          Text(t["admin_logout"], color = StatusBookedText)
        }
      }
    }
  }
}
