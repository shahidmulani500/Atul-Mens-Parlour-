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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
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
  val context = LocalContext.current
  val visibleReviews = state.reviews.filter { it.isVisible }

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
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
      }
      Text("About ${state.shopSettings.shopName}", style = MaterialTheme.typography.titleLarge)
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
        Text("Owner: ${state.shopSettings.ownerName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Filled.LocationOn, contentDescription = null, tint = SalonTheme.colors.accent, modifier = Modifier.size(18.dp))
          Text(state.shopSettings.address, style = MaterialTheme.typography.bodyMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Filled.Star, contentDescription = null, tint = SalonTheme.colors.accent, modifier = Modifier.size(18.dp))
          Text(
            if (visibleReviews.isEmpty()) "No ratings yet"
            else "${"%.1f".format(state.averageRating)} / 5.0 (${visibleReviews.size} verified reviews)",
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
          Text("Get Directions")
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

    // Verified Reviews (zero invented reviews)
    Text("Customer Reviews", style = MaterialTheme.typography.titleMedium)
    if (visibleReviews.isEmpty()) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Text(
          "No customer reviews yet. Only customers with a completed booking can rate and review.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(16.dp),
        )
      }
    } else {
      visibleReviews.forEach { rev ->
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          color = SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(rev.customerName, style = MaterialTheme.typography.labelLarge)
              Text("★".repeat(rev.rating.coerceIn(1, 5)), color = SalonTheme.colors.accent)
            }
            if (rev.comment.isNotBlank()) {
              Text(rev.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
      Text("Book an Appointment")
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
  var newPassword by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }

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
      IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
      }
      Text("Set New Password", style = MaterialTheme.typography.titleLarge)
    }

    Text(
      "Choose a new password (at least 8 characters) for your Atul Salon account.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    OutlinedTextField(
      value = newPassword,
      onValueChange = { newPassword = it; onClearError() },
      label = { Text("New Password (min 8 characters)") },
      leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
      visualTransformation = PasswordVisualTransformation(),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      colors = fieldColors,
      modifier = Modifier.fillMaxWidth().testTag("reset_new_password_input"),
    )

    OutlinedTextField(
      value = confirmPassword,
      onValueChange = { confirmPassword = it; onClearError() },
      label = { Text("Confirm New Password") },
      leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
      visualTransformation = PasswordVisualTransformation(),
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
      else Text("Save New Password")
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
  val context = LocalContext.current
  val (title, body) = when (pageType) {
    "terms" -> "Terms of Service" to
      "Bookings at Atul Salon (Hutatma Chowk, Daund, Pune - 413801) are subject to slot confirmation by the salon. Maximum 2 pending bookings are allowed per customer at one time. UPI payments remain 'Verification pending' until confirmed by the admin or payment gateway. Abusive or spam accounts may be blocked."
    "cancellation" -> "Cancellation Policy" to
      "You can cancel or reschedule a booking up to 2 hours before the scheduled appointment time. Within 2 hours of your slot, please call or WhatsApp Atul Salon directly. Refunded UPI bookings are updated to 'Refunded' by the salon admin."
    "help" -> "Help & Support" to
      "Need help with a booking, payment, or your account? Reach Atul Salon directly during opening hours (Asia/Kolkata) at Hutatma Chowk, Daund, Pune - 413801.\n\nOwner: ${state.shopSettings.ownerName}\nCall: ${state.shopSettings.ownerMobile}\nWhatsApp Alerts: ${state.shopSettings.adminAlertMobile}"
    else -> "Privacy Policy" to
      "Atul Salon collects only the information needed to manage your appointments: your name, mobile number, email address, and booking history. Passwords are handled strictly by Supabase Authentication and are never stored in database tables or Firestore. Public slot boards display only first names and slot status. You can delete your account anytime inside Profile & Settings."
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
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
        Text("Call Salon")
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
        Text("WhatsApp")
      }
    }
  }
}
