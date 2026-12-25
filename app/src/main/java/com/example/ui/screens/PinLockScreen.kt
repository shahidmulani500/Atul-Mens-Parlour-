package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.content.Context
import android.content.ContextWrapper
import androidx.fragment.app.FragmentActivity
import com.example.i18n.salonStrings
import com.example.ui.components.InlineErrorBanner
import com.example.ui.theme.SalonTheme
import com.example.viewmodel.SalonUiState
import kotlinx.coroutines.delay

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
  is FragmentActivity -> this
  is ContextWrapper -> baseContext.findFragmentActivity()
  else -> null
}

@Composable
fun PinLockScreen(
  state: SalonUiState,
  onVerifyPin: (String) -> Unit,
  onUnlockBiometric: (FragmentActivity) -> Unit,
  onForgotPin: () -> Unit,
  onClearError: () -> Unit,
) {
  BackHandler { /* block bypassing lock screen */ }

  val t = salonStrings()
  val context = LocalContext.current
  val activity = remember(context) { context.findFragmentActivity() }
  var pin by remember { mutableStateOf("") }
  var autoPrompted by rememberSaveable { mutableStateOf(false) }
  val isTemporarilyLocked = state.pinLockSecondsRemaining > 0

  LaunchedEffect(state.biometricEnabled, state.biometricAvailable, activity, isTemporarilyLocked) {
    if (!autoPrompted && state.biometricEnabled && state.biometricAvailable && activity != null && !isTemporarilyLocked) {
      autoPrompted = true
      delay(200L)
      onUnlockBiometric(activity)
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(horizontal = 24.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(68.dp)
        .clip(CircleShape)
        .background(SalonTheme.colors.actionDark),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        Icons.Filled.Lock,
        contentDescription = t["enter_pin_title"],
        tint = SalonTheme.colors.accent,
        modifier = Modifier.size(32.dp),
      )
    }

    Spacer(Modifier.height(16.dp))
    Text(
      text = t["enter_pin_title"],
      style = MaterialTheme.typography.headlineSmall,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(6.dp))
    Text(
      text = if (isTemporarilyLocked) {
        "${t["err_pin_locked_relogin"]} (${state.pinLockSecondsRemaining}s)"
      } else {
        "${t["enter_pin_sub"]} (${t["pin_remaining_attempts", state.pinRemainingAttempts]})"
      },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    Spacer(Modifier.height(24.dp))

    OutlinedTextField(
      value = pin,
      onValueChange = { next ->
        pin = next.filter(Char::isDigit).take(6)
        onClearError()
      },
      enabled = !isTemporarilyLocked,
      label = { Text(t["pin_label"]) },
      singleLine = true,
      visualTransformation = PasswordVisualTransformation(),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
      shape = RoundedCornerShape(14.dp),
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SalonTheme.colors.accent,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedContainerColor = SalonTheme.colors.cardSurface,
        unfocusedContainerColor = SalonTheme.colors.cardSurface,
      ),
      modifier = Modifier.fillMaxWidth().testTag("pin_unlock_input"),
    )

    if (!state.pinError.isNullOrBlank()) {
      Spacer(Modifier.height(12.dp))
      InlineErrorBanner(message = state.pinError, onDismiss = onClearError)
    }

    Spacer(Modifier.height(16.dp))

    Button(
      onClick = { onVerifyPin(pin) },
      enabled = !isTemporarilyLocked && pin.length in 4..6,
      shape = RoundedCornerShape(50),
      colors = ButtonDefaults.buttonColors(
        containerColor = SalonTheme.colors.actionDark,
        contentColor = SalonTheme.colors.onActionDark,
      ),
      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("pin_unlock_button"),
    ) {
      Text(if (isTemporarilyLocked) "${state.pinLockSecondsRemaining}s" else t["continue_btn"])
    }

    if (state.biometricEnabled && state.biometricAvailable && activity != null) {
      Spacer(Modifier.height(10.dp))
      OutlinedButton(
        onClick = { onUnlockBiometric(activity) },
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pin_biometric_button"),
      ) {
        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(8.dp))
        Text(t["biometric_unlock"])
      }
    }

    Spacer(Modifier.height(12.dp))
    TextButton(onClick = onForgotPin, modifier = Modifier.testTag("pin_forgot_button")) {
      Text(t["forgot_pin"], color = MaterialTheme.colorScheme.primary)
    }
  }
}
