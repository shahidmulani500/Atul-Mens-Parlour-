package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.i18n.salonStrings
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.openSalonDirections
import com.example.ui.theme.SalonTheme
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

@Composable
fun SalonDetailsScreen(
  state: SalonUiState,
  onBookNow: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }
  val t = salonStrings()
  val context = LocalContext.current
  val approvedReviews = state.approvedReviews

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("salon_details_back")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t["close"])
      }
      Text(t["about_shop", state.shopSettings.shopName], style = MaterialTheme.typography.titleLarge)
    }

    // Location & Hours Card
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(18.dp),
      color = SalonTheme.colors.cardSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(state.shopSettings.shopName, style = MaterialTheme.typography.headlineSmall)
        Text(state.shopSettings.ownerName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Filled.LocationOn, contentDescription = null, tint = SalonTheme.colors.accent, modifier = Modifier.size(18.dp))
          Text(state.shopSettings.address, style = MaterialTheme.typography.bodyMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Filled.Star, contentDescription = null, tint = SalonTheme.colors.accent, modifier = Modifier.size(18.dp))
          Text(
            if (approvedReviews.isEmpty()) t["no_reviews_yet"]
            else "${"%.1f".format(state.averageRating)} / 5.0 (${t["verified_reviews_count", approvedReviews.size]})",
            style = MaterialTheme.typography.labelLarge,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = {
              runCatching {
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+91${state.shopSettings.ownerMobile}")))
              }
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.weight(1f).height(48.dp).testTag("salon_call_button"),
          ) {
            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text("Call")
          }
          OutlinedButton(
            onClick = {
              val digits = state.shopSettings.adminAlertMobile.filter(Char::isDigit)
              runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$digits")))
              }
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.weight(1f).height(48.dp).testTag("salon_whatsapp_button"),
          ) {
            Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text("WhatsApp")
          }
        }

        Button(
          onClick = { openSalonDirections(context, state.shopSettings.shopName, state.shopSettings.address) },
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("salon_details_directions"),
        ) {
          Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.size(8.dp))
          Text(t["get_directions"])
        }
      }
    }

    // Opening Hours
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(18.dp),
      color = SalonTheme.colors.cardSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp), tint = SalonTheme.colors.accent)
          Text("Opening Hours (IST)", style = MaterialTheme.typography.titleMedium)
        }
        state.workingHours.forEach { h ->
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(h.dayName, style = MaterialTheme.typography.bodySmall)
            Text(
              if (h.isOpen) "${SalonTimeAndValidation.formatTime12(h.openTime)} – ${SalonTimeAndValidation.formatTime12(h.closeTime)}" else "Closed",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
              color = if (h.isOpen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    }

    // Gallery
    if (state.galleryPhotos.isNotEmpty()) {
      Text("Studio Gallery", style = MaterialTheme.typography.titleMedium)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(state.galleryPhotos.filter { it.isActive }, key = { it.id }) { photo ->
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = SalonTheme.colors.cardSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(modifier = Modifier.padding(8.dp)) {
              AsyncImage(
                model = photo.imageUrl,
                contentDescription = photo.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(160.dp, 120.dp).clip(RoundedCornerShape(12.dp)),
              )
              Spacer(Modifier.height(6.dp))
              Text(photo.title, style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }
    }

    // Verified Approved Reviews ONLY
    Text("${t["reviews_title"]} (${approvedReviews.size})", style = MaterialTheme.typography.titleMedium)
    if (approvedReviews.isEmpty()) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Text(
          t["no_reviews_yet"],
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(16.dp),
        )
      }
    } else {
      approvedReviews.forEach { rev ->
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("approved_review_card_${rev.id}"),
          shape = RoundedCornerShape(16.dp),
          color = SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(rev.customerName, style = MaterialTheme.typography.labelLarge)
              Text("★".repeat(rev.rating.coerceIn(1, 5)), color = SalonTheme.colors.accent)
            }
            if (rev.serviceName.isNotBlank() || rev.stylistName.isNotBlank()) {
              Text(
                listOfNotNull(
                  rev.serviceName.takeIf { it.isNotBlank() },
                  rev.stylistName.takeIf { it.isNotBlank() },
                  rev.stylistRating?.let { "★ $it/5" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            if (rev.serviceExperience.isNotBlank()) {
              Text(rev.serviceExperience, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            if (rev.comment.isNotBlank()) {
              Text(rev.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (rev.suggestions.isNotBlank()) {
              Text("${t["suggestions_label"]}: ${rev.suggestions}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }
    }

    Button(
      onClick = onBookNow,
      shape = RoundedCornerShape(50),
      colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("salon_details_book_cta"),
    ) {
      Text(t["book_now"])
    }
    Spacer(Modifier.height(24.dp))
  }
}

@Composable
fun ResetPasswordScreen(
  state: SalonUiState,
  onSaveNewPassword: (newPassword: String, confirmPassword: String) -> Unit,
  onClearError: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }
  val t = salonStrings()
  var newPassword by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var showNewPassword by remember { mutableStateOf(false) }
  var showConfirmPassword by remember { mutableStateOf(false) }
  val isInvalidOrExpired = state.resetLinkError || (state.isSupabaseConfigured && state.recoveryAccessToken.isNullOrBlank())

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SalonTheme.colors.accent,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = SalonTheme.colors.cardSurface,
    unfocusedContainerColor = SalonTheme.colors.cardSurface,
  )

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(horizontal = 20.dp, vertical = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("reset_back_button")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t["close"])
      }
      Text(t["reset_password"], style = MaterialTheme.typography.titleLarge)
    }

    if (isInvalidOrExpired) {
      InlineErrorBanner(
        message = state.authError ?: t["reset_link_expired_msg"],
        onDismiss = onClearError,
      )
      Button(
        onClick = onBack,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("reset_request_new_link_button"),
      ) {
        Text(t["request_new_reset_link"])
      }
      TextButton(
        onClick = onBack,
        modifier = Modifier.fillMaxWidth().testTag("reset_back_to_login_button"),
      ) {
        Text(t["back_to_login"])
      }
    } else {
      Text(
        t["reset_password_sub"],
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      OutlinedTextField(
        value = newPassword,
        onValueChange = { newPassword = it; onClearError() },
        label = { Text(t["new_password"]) },
        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
        trailingIcon = {
          IconButton(onClick = { showNewPassword = !showNewPassword }, modifier = Modifier.testTag("reset_toggle_new_password")) {
            Icon(
              if (showNewPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = if (showNewPassword) t["hide_password"] else t["show_password"],
            )
          }
        },
        visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors,
        modifier = Modifier.fillMaxWidth().testTag("reset_new_password_input"),
      )

      OutlinedTextField(
        value = confirmPassword,
        onValueChange = { confirmPassword = it; onClearError() },
        label = { Text(t["confirm_new_password_label"]) },
        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
        trailingIcon = {
          IconButton(onClick = { showConfirmPassword = !showConfirmPassword }, modifier = Modifier.testTag("reset_toggle_confirm_password")) {
            Icon(
              if (showConfirmPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = if (showConfirmPassword) t["hide_password"] else t["show_password"],
            )
          }
        },
        visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors,
        modifier = Modifier.fillMaxWidth().testTag("reset_confirm_password_input"),
      )

      if (!state.authError.isNullOrBlank()) {
        InlineErrorBanner(message = state.authError, onDismiss = onClearError)
      }

      Button(
        onClick = { onSaveNewPassword(newPassword, confirmPassword) },
        enabled = !state.isBusy,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("reset_save_password_button"),
      ) {
        if (state.isBusy) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = SalonTheme.colors.onActionDark, strokeWidth = 2.dp)
        else Text(t["update_password"])
      }
    }
  }
}

@Composable
fun TrustInfoScreen(
  pageType: String,
  state: SalonUiState,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }
  val t = salonStrings()
  val context = LocalContext.current
  val (title, body) = when (pageType) {
    "terms" -> t["terms_title"] to
      "Bookings at ${state.shopSettings.shopName} (${state.shopSettings.address}) are subject to slot confirmation by the salon. Customers can book any available appointment slot in advance. UPI payments remain 'Verification pending' until confirmed by the admin or payment gateway. Abusive or spam accounts may be blocked."
    "cancellation" -> t["cancellation_policy_title"] to
      "You can cancel or reschedule a booking up to ${state.shopSettings.cancellationWindowHours} hours before the scheduled appointment time. Within ${state.shopSettings.cancellationWindowHours} hours of your slot, please call or WhatsApp ${state.shopSettings.shopName} directly. Refunded UPI bookings are updated to 'Refunded' by the salon admin."
    "help" -> t["help_support_title"] to
      "Need help with a booking, payment, or your account? Reach ${state.shopSettings.shopName} directly during opening hours (Asia/Kolkata) at ${state.shopSettings.address}.\n\nOwner: ${state.shopSettings.ownerName}\nCall: ${state.shopSettings.ownerMobile}\nWhatsApp Alerts: ${state.shopSettings.adminAlertMobile}"
    else -> t["privacy_policy"] to
      "${state.shopSettings.shopName} collects only the information needed to manage your appointments: your name, mobile number, email address, and booking history. Passwords are handled strictly by Supabase Authentication and are never stored in database tables or Firestore. Public slot boards display only first names and slot status. You can delete your account anytime inside Profile & Settings."
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("trust_back_button")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t["close"])
      }
      Text(title, style = MaterialTheme.typography.titleLarge)
    }

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(18.dp),
      color = SalonTheme.colors.cardSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Text(
        body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(18.dp),
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(
        onClick = {
          runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+91${state.shopSettings.ownerMobile}"))) }
        },
        shape = RoundedCornerShape(50),
        modifier = Modifier.weight(1f).height(48.dp),
      ) {
        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(6.dp))
        Text(state.shopSettings.ownerMobile)
      }
      OutlinedButton(
        onClick = {
          val digits = state.shopSettings.adminAlertMobile.filter(Char::isDigit)
          runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$digits"))) }
        },
        shape = RoundedCornerShape(50),
        modifier = Modifier.weight(1f).height(48.dp),
      ) {
        Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(6.dp))
        Text(t["whatsapp_alert"])
      }
    }
  }
}
