package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AccentPreset
import com.example.model.ThemeMode
import com.example.ui.components.UpiQrPaymentCard
import com.example.ui.components.openSalonDirections
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedText
import com.example.viewmodel.SalonUiState

/**
 * Profile screen closely matching the attached screenshot layout:
 * Centered circular avatar, name, email, orange pill "Edit Profile" button,
 * and white rounded "Profile Setting" / "Others Setting" cards.
 */
@Composable
fun ProfileScreen(
  state: SalonUiState,
  onOpenAuth: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenAdmin: () -> Unit,
  onSignOut: () -> Unit,
  onUpiCopied: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var showQrDialog by remember { mutableStateOf(false) }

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
            text = (state.profile?.firstName ?: "G").take(1).uppercase(),
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = SalonTheme.colors.onActionDark,
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = state.profile?.fullName ?: "Guest User",
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        )
        Text(
          text = state.profile?.email ?: "Not signed in",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.profile?.mobile?.isNotBlank() == true) {
          Text(
            text = "+91 ${state.profile.mobile}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = { if (state.session == null) onOpenAuth() else onOpenSettings() },
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(
            containerColor = com.example.ui.theme.SalonTheme.colors.accent,
            contentColor = com.example.ui.theme.SalonTheme.colors.onAccent,
          ),
          modifier = Modifier
            .height(48.dp)
            .testTag("profile_primary_button"),
        ) {
          Text(
            text = if (state.session == null) "Log In / Sign Up" else "Edit Profile",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 12.dp),
          )
        }
      }
    }

    // Admin shortcut — strictly hidden unless profile.role == "admin"!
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
                  "Admin Panel",
                  style = MaterialTheme.typography.titleMedium,
                  color = SalonTheme.colors.onActionDark,
                )
                Text(
                  "Manage bookings, walk-ins, services & UPI",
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

    // Profile Setting Card (matching screenshot structure!)
    item {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            "Profile Setting",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 8.dp),
          )
          SettingRowItem(
            icon = Icons.Filled.Settings,
            title = "Appearance & Account",
            subtitle = "Theme, accent colour, password",
            onClick = onOpenSettings,
            testTag = "profile_settings_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
          SettingRowItem(
            icon = Icons.Filled.Notifications,
            title = "Notifications",
            subtitle = if (state.unreadNotificationsCount > 0) "${state.unreadNotificationsCount} unread updates" else "Booking alerts & status",
            onClick = onOpenNotifications,
            testTag = "profile_notifications_row",
          )
        }
      }
    }

    // Others Setting Card (matching screenshot structure!)
    item {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            "Others Setting",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 8.dp),
          )
          SettingRowItem(
            icon = Icons.Filled.QrCode2,
            title = "Payment & UPI QR",
            subtitle = "UPI ID: ${state.shopSettings.upiId}",
            onClick = { showQrDialog = true },
            testTag = "profile_payment_qr_row",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
          SettingRowItem(
            icon = Icons.Filled.Storefront,
            title = "About ${state.shopSettings.shopName}",
            subtitle = "${state.shopSettings.ownerName} • ${state.shopSettings.ownerMobile}\n${state.shopSettings.address}",
            onClick = {
              openSalonDirections(context, state.shopSettings.shopName, state.shopSettings.address)
            },
            showArrow = true,
            testTag = "profile_about_location_row",
          )
          if (state.session != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
            SettingRowItem(
              icon = Icons.AutoMirrored.Filled.Logout,
              title = "Sign Out",
              subtitle = "Log out of this device",
              onClick = onSignOut,
              testTag = "profile_signout_row",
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
        TextButton(onClick = { showQrDialog = false }) { Text("Close") }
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
  onThemeChange: (ThemeMode) -> Unit,
  onAccentChange: (String) -> Unit,
  onNotificationsToggle: (Boolean) -> Unit,
  onUpdateProfile: (String, String) -> Unit,
  onChangePassword: (String) -> Unit,
  onDeleteAccount: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  var fullName by remember(state.profile?.fullName) { mutableStateOf(state.profile?.fullName.orEmpty()) }
  var mobile by remember(state.profile?.mobile) { mutableStateOf(state.profile?.mobile.orEmpty()) }
  var newPassword by remember { mutableStateOf("") }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
      }
    }

    // Appearance: Light / Dark / System + Accent Color Swatches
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
            Text("Theme & Accent Colour", style = MaterialTheme.typography.titleMedium)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
              FilterChip(
                selected = state.themeMode == mode,
                onClick = { onThemeChange(mode) },
                label = { Text(mode.label) },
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
                  .clickable { onAccentChange(preset.hex) }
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

    // Notifications toggle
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
            Text("Booking Notifications", style = MaterialTheme.typography.titleMedium)
            Text(
              "Realtime alerts for status & reschedule updates",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = state.notificationsEnabled,
            onCheckedChange = onNotificationsToggle,
            modifier = Modifier.testTag("notifications_switch"),
          )
        }
      }
    }

    if (state.session != null) {
      // Edit Profile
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
              Text("Edit Profile", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedTextField(
              value = fullName,
              onValueChange = { fullName = it },
              label = { Text("Full Name") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = mobile,
              onValueChange = { mobile = it.filter { ch -> ch.isDigit() }.take(10) },
              label = { Text("Mobile Number") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = { onUpdateProfile(fullName, mobile) },
              enabled = !state.isBusy,
              shape = RoundedCornerShape(50),
              colors = ButtonDefaults.buttonColors(
                containerColor = SalonTheme.colors.actionDark,
                contentColor = SalonTheme.colors.onActionDark,
              ),
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Save Profile") }
          }
        }
      }

      // Change Password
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
              Text("Change Password", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedTextField(
              value = newPassword,
              onValueChange = { newPassword = it },
              label = { Text("New Password (min 6 chars)") },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = {
                onChangePassword(newPassword)
                newPassword = ""
              },
              enabled = !state.isBusy && newPassword.length >= 6,
              shape = RoundedCornerShape(50),
              colors = ButtonDefaults.buttonColors(
                containerColor = SalonTheme.colors.actionDark,
                contentColor = SalonTheme.colors.onActionDark,
              ),
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Update Password") }
          }
        }
      }

      // Delete Account
      item {
        OutlinedButton(
          onClick = { showDeleteConfirm = true },
          shape = RoundedCornerShape(50),
          border = BorderStroke(1.dp, StatusBookedText),
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = StatusBookedText)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Delete Account", color = StatusBookedText)
        }
      }
    }
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text("Delete your account?") },
      text = { Text("This permanently deletes your profile and login. This action cannot be undone.") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteAccount()
            showDeleteConfirm = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusBookedText),
        ) { Text("Delete Permanently") }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
      },
    )
  }
}
