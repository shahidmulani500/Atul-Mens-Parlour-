package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.i18n.salonStrings
import com.example.model.AccentPreset
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.UpiQrPaymentCard
import com.example.ui.components.openSalonDirections
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedText
import com.example.ui.theme.StatusFreeBg
import com.example.ui.theme.StatusFreeText
import com.example.viewmodel.SalonUiState

@Composable
fun ProfileScreen(
  state: SalonUiState,
  onOpenAuth: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenSalonDetails: () -> Unit,
  onOpenTrustPage: (String) -> Unit,
  onOpenAdmin: () -> Unit,
  onSignOut: () -> Unit,
  onDeleteAccount: () -> Unit,
  onUpiCopied: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val t = salonStrings()
  val context = LocalContext.current
  var showQrDialog by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier = Modifier
            .size(92.dp)
            .clip(CircleShape)
            .background(SalonTheme.colors.actionDark),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = (state.profile?.firstName ?: t["guest"]).take(1).uppercase(),
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = SalonTheme.colors.onActionDark,
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = state.profile?.fullName ?: t["guest_user"],
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        )
        if (state.profile?.email?.isNotBlank() == true) {
          Text(
            text = state.profile.email,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (state.profile?.mobile?.isNotBlank() == true) {
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "+91 ${state.profile.mobile}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.profile.phoneVerified) {
              StatusPill(text = t["verified_badge"], tone = "confirmed")
            }
            if (state.profile.isBlocked) {
              StatusPill(text = t["blocked_badge"], tone = "rejected")
            }
          }
        } else {
          Text(
            text = t["login_signup"],
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = { if (state.session == null) onOpenAuth() else onOpenSettings() },
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(
            containerColor = SalonTheme.colors.accent,
            contentColor = SalonTheme.colors.onAccent,
          ),
          modifier = Modifier
            .height(48.dp)
            .testTag("profile_primary_button"),
        ) {
          Text(
            text = if (state.session == null) t["login_signup"] else t["edit_profile"],
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 12.dp),
          )
        }
      }
    }

    if (state.profile?.isAdmin == true) {
      item {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = SalonTheme.colors.actionDark,
          modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenAdmin)
            .testTag("open_admin_panel_button"),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                Icons.Filled.AdminPanelSettings,
                contentDescription = null,
                tint = SalonTheme.colors.accent,
                modifier = Modifier.size(26.dp),
              )
              Column {
                Text(
                  t["admin_panel"],
                  style = MaterialTheme.typography.titleMedium,
                  color = SalonTheme.colors.onActionDark,
                )
                Text(
                  t["admin_panel_sub"],
                  style = MaterialTheme.typography.bodySmall,
                  color = SalonTheme.colors.onActionDark.copy(alpha = 0.72f),
                )
              }
            }
            Icon(
              Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = SalonTheme.colors.onActionDark,
            )
          }
        }
      }
    }

    item {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            t["profile_setting"],
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 8.dp),
          )
          SettingRowItem(
            icon = Icons.Filled.Settings,
            title = t["appearance_account"],
            subtitle = t["appearance_account_sub"],
            onClick = onOpenSettings,
            testTag = "profile_settings_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
          SettingRowItem(
            icon = Icons.Filled.Notifications,
            title = t["notifications"],
            subtitle = if (state.unreadNotificationsCount > 0) {
              "${state.unreadNotificationsCount} • ${t["live_updates_active"]}"
            } else {
              t["booking_notifications_sub"]
            },
            onClick = onOpenNotifications,
            testTag = "profile_notifications_row",
          )
        }
      }
    }

    item {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            t["others_setting"],
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 8.dp),
          )
          SettingRowItem(
            icon = Icons.Filled.QrCode2,
            title = t["payment_upi_qr"],
            subtitle = state.shopSettings.upiId,
            onClick = { showQrDialog = true },
            testTag = "profile_payment_qr_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
          SettingRowItem(
            icon = Icons.Filled.Storefront,
            title = t["about_shop", state.shopSettings.shopName],
            subtitle = "${state.shopSettings.ownerName} • ${state.shopSettings.ownerMobile}\n${state.shopSettings.address}",
            onClick = onOpenSalonDetails,
            showArrow = true,
            testTag = "profile_about_location_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
          SettingRowItem(
            icon = Icons.Filled.PrivacyTip,
            title = t["privacy_policy"],
            subtitle = t["privacy_policy_sub"],
            onClick = { onOpenTrustPage("privacy") },
            testTag = "profile_privacy_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
          SettingRowItem(
            icon = Icons.Filled.Lock,
            title = "Terms of Service",
            subtitle = "Booking rules & account safety",
            onClick = { onOpenTrustPage("terms") },
            testTag = "profile_terms_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
          SettingRowItem(
            icon = Icons.Filled.Settings,
            title = "Cancellation Policy",
            subtitle = "${state.shopSettings.cancellationWindowHours}-hour free cancel & reschedule",
            onClick = { onOpenTrustPage("cancellation") },
            testTag = "profile_cancellation_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
          SettingRowItem(
            icon = Icons.Filled.Notifications,
            title = "Help & Support",
            subtitle = "Call ${state.shopSettings.ownerMobile} or WhatsApp ${state.shopSettings.adminAlertMobile}",
            onClick = { onOpenTrustPage("help") },
            testTag = "profile_help_row",
          )
          if (state.session != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
            SettingRowItem(
              icon = Icons.AutoMirrored.Filled.Logout,
              title = t["sign_out"],
              subtitle = t["sign_out_sub"],
              onClick = onSignOut,
              testTag = "profile_signout_row",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
            SettingRowItem(
              icon = Icons.Filled.DeleteForever,
              title = t["delete_account"],
              subtitle = t["delete_account_web"],
              onClick = { showDeleteConfirm = true },
              testTag = "profile_delete_account_row",
            )
          }
        }
      }
    }
  }

  if (showQrDialog) {
    AlertDialog(
      onDismissRequest = { showQrDialog = false },
      confirmButton = {
        TextButton(onClick = { showQrDialog = false }) { Text(t["close"]) }
      },
      text = {
        UpiQrPaymentCard(
          upiId = state.shopSettings.upiId,
          payeeName = state.shopSettings.upiPayeeName,
          amountInr = 0,
          note = "${state.shopSettings.shopName} Payment",
          onCopied = onUpiCopied,
        )
      },
    )
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text(t["delete_confirm_title"]) },
      text = { Text(t["delete_confirm_body"]) },
      confirmButton = {
        Button(
          onClick = {
            onDeleteAccount()
            showDeleteConfirm = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusBookedText),
        ) { Text(t["delete_permanently"]) }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) { Text(t["cancel"]) }
      },
    )
  }
}

@Composable
private fun SettingRowItem(
  icon: ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  showArrow: Boolean = true,
  testTag: String = "setting_row",
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 10.dp, horizontal = 4.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center,
    ) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (showArrow) {
      Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
fun SettingsScreen(
  state: SalonUiState,
  onPreviewSettings: (
    language: AppLanguage?,
    themeMode: ThemeMode?,
    accentHex: String?,
    notificationsEnabled: Boolean?,
  ) -> Unit,
  onSaveSettings: (
    language: AppLanguage,
    themeMode: ThemeMode,
    accentHex: String,
    notificationsEnabled: Boolean,
    fullName: String,
    mobile: String,
  ) -> Unit,
  onSavePin: (pin: String, confirmPin: String, oldPin: String) -> Boolean,
  onRemovePin: (oldPin: String) -> Boolean,
  onBiometricToggle: (Boolean) -> Unit,
  onChangePassword: (String) -> Unit,
  onDeleteAccount: () -> Unit,
  onClearSettingsError: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  val t = salonStrings()
  var draftFullName by remember(state.profile?.fullName) { mutableStateOf(state.profile?.fullName.orEmpty()) }
  var draftMobile by remember(state.profile?.mobile) { mutableStateOf(state.profile?.mobile.orEmpty()) }

  var oldPinInput by remember { mutableStateOf("") }
  var pinInput by remember { mutableStateOf("") }
  var confirmPinInput by remember { mutableStateOf("") }
  var newPassword by remember { mutableStateOf("") }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  fun markDirty() {
    if (state.settingsError != null || state.settingsSavedNotice) {
      onClearSettingsError()
    }
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t["close"])
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(t["settings"], style = MaterialTheme.typography.headlineSmall)
        }
        if (state.settingsSavedNotice) {
          Surface(
            color = StatusFreeBg,
            shape = RoundedCornerShape(50),
            modifier = Modifier.testTag("settings_saved_badge"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusFreeText, modifier = Modifier.size(16.dp))
              Text(t["saved_label"], style = MaterialTheme.typography.labelMedium, color = StatusFreeText)
            }
          }
        }
      }
    }

    if (state.settingsError != null) {
      item {
        InlineErrorBanner(
          message = state.settingsError,
          onDismiss = onClearSettingsError,
        )
      }
    }

    // App Language (English, Marathi, Hindi) — drafts until Save
    item {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(t["language_section"], style = MaterialTheme.typography.titleMedium)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
              FilterChip(
                selected = state.language == lang,
                onClick = {
                  onPreviewSettings(lang, null, null, null)
                  markDirty()
                },
                label = { Text(lang.nativeLabel) },
                modifier = Modifier.testTag("language_${lang.code}"),
              )
            }
          }
        }
      }
    }

    // Appearance: Light / Dark / System + Accent Color Swatches — instant preview, Save to keep
    item {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(t["theme_accent"], style = MaterialTheme.typography.titleMedium)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
              val modeLabel = when (mode) {
                ThemeMode.LIGHT -> t["theme_light"]
                ThemeMode.DARK -> t["theme_dark"]
                ThemeMode.SYSTEM -> t["theme_system"]
              }
              FilterChip(
                selected = state.themeMode == mode,
                onClick = {
                  onPreviewSettings(null, mode, null, null)
                  markDirty()
                },
                label = { Text(modeLabel) },
                modifier = Modifier.testTag("theme_${mode.key}"),
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AccentPreset.presets.forEach { preset ->
              val selected = state.accentHex.equals(preset.hex, ignoreCase = true)
              Box(
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(Color(preset.colorLong))
                  .border(
                    width = if (selected) 3.dp else 0.dp,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                    shape = CircleShape,
                  )
                  .clickable {
                    onPreviewSettings(null, null, preset.hex, null)
                    markDirty()
                  }
                  .testTag("accent_${preset.name.lowercase()}"),
                contentAlignment = Alignment.Center,
              ) {
                if (selected) {
                  Icon(Icons.Filled.Check, contentDescription = "${preset.name} selected", tint = Color.White)
                }
              }
            }
          }
        }
      }
    }

    // Notifications toggle — instant preview, Save to keep
    item {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(t["booking_notifications"], style = MaterialTheme.typography.titleMedium)
            Text(
              t["booking_notifications_sub"],
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = state.notificationsEnabled,
            onCheckedChange = {
              onPreviewSettings(null, null, null, it)
              markDirty()
            },
            modifier = Modifier.testTag("notifications_switch"),
          )
        }
      }
    }

    // Profile details (if signed in) — drafts until Save
    if (state.session != null) {
      item {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text(t["edit_profile"], style = MaterialTheme.typography.titleMedium)
            }
            OutlinedTextField(
              value = draftFullName,
              onValueChange = {
                draftFullName = it
                markDirty()
              },
              label = { Text(t["full_name"]) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("settings_fullname_input"),
            )
            OutlinedTextField(
              value = draftMobile,
              onValueChange = {
                draftMobile = it.filter(Char::isDigit).take(10)
                markDirty()
              },
              label = { Text(t["mobile_number"]) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("settings_mobile_input"),
            )
          }
        }
      }
    }

    // Primary SAVE CTA for Language, Theme, Notifications & Profile
    item {
      Button(
        onClick = {
          onSaveSettings(state.language, state.themeMode, state.accentHex, state.notificationsEnabled, draftFullName, draftMobile)
        },
        enabled = !state.isBusy,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
          containerColor = SalonTheme.colors.actionDark,
          contentColor = SalonTheme.colors.onActionDark,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("save_settings_button"),
      ) {
        Text(
          if (state.settingsDirty) "Save Changes" else t["save_settings"],
          style = MaterialTheme.typography.labelLarge,
        )
      }
      if (state.settingsDirty) {
        Spacer(Modifier.height(4.dp))
        Text(
          "Preview active — tap Save to keep these changes, or go back to restore your previous settings.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // App Lock (Set 4-6 digit PIN & simple Biometric On/Off switch)
    item {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Filled.Pin, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text(t["app_lock_title"], style = MaterialTheme.typography.titleMedium)
            }
            if (state.hasPinSet) {
              StatusPill(text = "Active", tone = "confirmed")
            }
          }

          if (state.hasPinSet) {
            OutlinedTextField(
              value = oldPinInput,
              onValueChange = { oldPinInput = it.filter(Char::isDigit).take(6) },
              label = { Text("Current PIN") },
              visualTransformation = PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("settings_old_pin_input"),
            )
          }

          OutlinedTextField(
            value = pinInput,
            onValueChange = { pinInput = it.filter(Char::isDigit).take(6) },
            label = { Text(if (state.hasPinSet) "New PIN (4 to 6 digits)" else t["pin_label"]) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_pin_input"),
          )
          OutlinedTextField(
            value = confirmPinInput,
            onValueChange = { confirmPinInput = it.filter(Char::isDigit).take(6) },
            label = { Text(t["pin_confirm_label"]) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_pin_confirm_input"),
          )

          // Simple Biometric On/Off switch — NO fingerprint prompt when toggling
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Text(t["biometric_enable"], style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                  if (state.biometricAvailable) {
                    "Uses your phone's saved fingerprint to unlock, with PIN as backup."
                  } else {
                    "No fingerprint or face lock saved on this phone."
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = state.biometricEnabled,
                onCheckedChange = { checked -> onBiometricToggle(checked) },
                modifier = Modifier.testTag("settings_biometric_switch"),
              )
            }
            if (!state.biometricNotice.isNullOrBlank()) {
              Text(
                text = state.biometricNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("settings_biometric_notice"),
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = {
                if (onSavePin(pinInput, confirmPinInput, oldPinInput)) {
                  oldPinInput = ""
                  pinInput = ""
                  confirmPinInput = ""
                }
              },
              shape = RoundedCornerShape(50),
              colors = ButtonDefaults.buttonColors(
                containerColor = SalonTheme.colors.accent,
                contentColor = SalonTheme.colors.onAccent,
              ),
              modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_pin_button"),
            ) {
              Text(if (state.hasPinSet) t["change_pin"] else t["set_pin"])
            }
            if (state.hasPinSet) {
              OutlinedButton(
                onClick = {
                  if (onRemovePin(oldPinInput)) {
                    oldPinInput = ""
                    pinInput = ""
                    confirmPinInput = ""
                  }
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_remove_pin_button"),
              ) {
                Text(t["remove_pin"])
              }
            }
          }
        }
      }
    }

    if (state.session != null) {
      item {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text(t["change_password"], style = MaterialTheme.typography.titleMedium)
            }
            OutlinedTextField(
              value = newPassword,
              onValueChange = { newPassword = it },
              label = { Text(t["new_password"]) },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = {
                onChangePassword(newPassword)
                newPassword = ""
              },
              enabled = !state.isBusy && newPassword.isNotBlank(),
              shape = RoundedCornerShape(50),
              colors = ButtonDefaults.buttonColors(
                containerColor = SalonTheme.colors.actionDark,
                contentColor = SalonTheme.colors.onActionDark,
              ),
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(t["update_password"]) }
          }
        }
      }

      item {
        OutlinedButton(
          onClick = { showDeleteConfirm = true },
          shape = RoundedCornerShape(50),
          border = BorderStroke(1.dp, StatusBookedText),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_delete_account_button"),
        ) {
          Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = StatusBookedText)
          Spacer(modifier = Modifier.width(6.dp))
          Text(t["delete_account"], color = StatusBookedText)
        }
      }
    }
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text(t["delete_confirm_title"]) },
      text = { Text(t["delete_confirm_body"]) },
      confirmButton = {
        Button(
          onClick = {
            onDeleteAccount()
            showDeleteConfirm = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusBookedText),
        ) { Text(t["delete_permanently"]) }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) { Text(t["cancel"]) }
      },
    )
  }
}
