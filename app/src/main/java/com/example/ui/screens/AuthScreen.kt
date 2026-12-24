package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.salonStrings
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.openSalonDirections
import com.example.ui.theme.SalonTheme
import com.example.viewmodel.SalonUiState

private enum class AuthMode { LOGIN, SIGNUP, FORGOT, ADMIN }

/**
 * Clean, OTP-free AuthScreen:
 * - ALL input boxes open completely blank (no placeholders, no prefilled values, no default admin username).
 * - Clear visible label and border on every input box.
 * - Minimum password length = 8 for both users and admin.
 */
@Composable
fun AuthScreen(
  state: SalonUiState,
  onSignIn: (identifier: String, password: String, isAdminLogin: Boolean) -> Unit,
  onSignUp: (fullName: String, mobile: String, email: String, password: String) -> Unit,
  onSendPasswordReset: (email: String) -> Unit,
  onClearError: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  val t = salonStrings()
  val context = LocalContext.current

  var mode by remember {
    mutableStateOf(if (state.authIntentAdminTab) AuthMode.ADMIN else AuthMode.LOGIN)
  }

  LaunchedEffect(state.authIntentAdminTab) {
    if (state.authIntentAdminTab) mode = AuthMode.ADMIN
  }

  // Every field starts BLANK — zero defaults, zero placeholders
  var fullName by remember { mutableStateOf("") }
  var mobile by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var loginMobile by remember { mutableStateOf("") }
  var adminUsername by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SalonTheme.colors.accent,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = SalonTheme.colors.cardSurface,
    unfocusedContainerColor = SalonTheme.colors.cardSurface,
  )

  fun switchMode(next: AuthMode) {
    mode = next
    password = ""
    onClearError()
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("auth_back_button")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t["close"])
      }
    }

    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(SalonTheme.colors.actionDark),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          if (mode == AuthMode.ADMIN) Icons.Filled.AdminPanelSettings else Icons.Filled.ContentCut,
          contentDescription = t["app_name"],
          tint = SalonTheme.colors.accent,
          modifier = Modifier.size(30.dp),
        )
      }
      Spacer(Modifier.height(12.dp))
      Text(
        text = if (mode == AuthMode.ADMIN) "Admin Login" else state.shopSettings.shopName,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = if (mode == AuthMode.ADMIN) {
          "Enter your admin username and password"
        } else {
          state.shopSettings.address
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(22.dp),
      color = SalonTheme.colors.cardSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        if (mode == AuthMode.LOGIN || mode == AuthMode.SIGNUP) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50),
            color = SalonTheme.colors.surfaceContainerHigh,
          ) {
            Row(modifier = Modifier.padding(4.dp)) {
              listOf(AuthMode.LOGIN to "Log In", AuthMode.SIGNUP to "Register").forEach { (tab, label) ->
                val active = mode == tab
                Box(
                  modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (active) SalonTheme.colors.actionDark else Color.Transparent)
                    .clickable { switchMode(tab) }
                    .testTag("auth_tab_${tab.name.lowercase()}"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }

        when (mode) {
          AuthMode.LOGIN -> {
            OutlinedTextField(
              value = loginMobile,
              onValueChange = { loginMobile = it; onClearError() },
              label = { Text("Mobile Number or Email") },
              leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_login_mobile_input"),
            )

            OutlinedTextField(
              value = password,
              onValueChange = { password = it; onClearError() },
              label = { Text("Password (min 8 characters)") },
              leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
              trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                  Icon(
                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = "Toggle password visibility",
                  )
                }
              },
              visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              TextButton(onClick = { switchMode(AuthMode.ADMIN) }, modifier = Modifier.testTag("auth_switch_admin")) {
                Text("Admin Login", color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              TextButton(onClick = { switchMode(AuthMode.FORGOT) }, modifier = Modifier.testTag("auth_forgot_button")) {
                Text("Forgot password?", color = MaterialTheme.colorScheme.primary)
              }
            }
          }

          AuthMode.SIGNUP -> {
            OutlinedTextField(
              value = fullName,
              onValueChange = { fullName = it; onClearError() },
              label = { Text("Full Name") },
              leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
            )

            OutlinedTextField(
              value = mobile,
              onValueChange = { mobile = it.filter(Char::isDigit).take(10); onClearError() },
              label = { Text("10-Digit Mobile Number") },
              leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_mobile_input"),
            )

            OutlinedTextField(
              value = email,
              onValueChange = { email = it; onClearError() },
              label = { Text("Email Address") },
              leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
            )

            OutlinedTextField(
              value = password,
              onValueChange = { password = it; onClearError() },
              label = { Text("Password (min 8 characters)") },
              leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
              trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                  Icon(
                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = "Toggle password visibility",
                  )
                }
              },
              visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
            )
          }

          AuthMode.FORGOT -> {
            Text(
              text = "Enter your registered email address. We will send a reset link that opens the password reset screen.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = email,
              onValueChange = { email = it; onClearError() },
              label = { Text("Registered Email Address") },
              leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_forgot_email_input"),
            )

            TextButton(onClick = { switchMode(AuthMode.LOGIN) }) {
              Text("Back to Log In", color = MaterialTheme.colorScheme.primary)
            }
          }

          AuthMode.ADMIN -> {
            OutlinedTextField(
              value = adminUsername,
              onValueChange = { adminUsername = it; onClearError() },
              label = { Text("Admin Username or Email") },
              leadingIcon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_admin_username_input"),
            )

            OutlinedTextField(
              value = password,
              onValueChange = { password = it; onClearError() },
              label = { Text("Admin Password (min 8 characters)") },
              leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
              trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                  Icon(
                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = "Toggle password visibility",
                  )
                }
              },
              visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_admin_password_input"),
            )

            TextButton(onClick = { switchMode(AuthMode.LOGIN) }) {
              Text("Customer Login", color = MaterialTheme.colorScheme.primary)
            }
          }
        }

        if (!state.authNotice.isNullOrBlank()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              Text(state.authNotice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
          }
        }

        if (!state.authError.isNullOrBlank()) {
          InlineErrorBanner(message = state.authError, onDismiss = onClearError)
        }

        val buttonLabel = when (mode) {
          AuthMode.LOGIN -> "Log In"
          AuthMode.SIGNUP -> "Create Account"
          AuthMode.FORGOT -> "Send Reset Link"
          AuthMode.ADMIN -> "Sign In as Admin"
        }

        Button(
          onClick = {
            when (mode) {
              AuthMode.LOGIN -> onSignIn(loginMobile, password, false)
              AuthMode.SIGNUP -> onSignUp(fullName, mobile, email, password)
              AuthMode.FORGOT -> onSendPasswordReset(email)
              AuthMode.ADMIN -> onSignIn(adminUsername, password, true)
            }
          },
          enabled = !state.isBusy,
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(
            containerColor = SalonTheme.colors.actionDark,
            contentColor = SalonTheme.colors.onActionDark,
          ),
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("auth_submit_button"),
        ) {
          if (state.isBusy) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              color = SalonTheme.colors.onActionDark,
              strokeWidth = 2.dp,
            )
          } else {
            Text(buttonLabel, style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    OutlinedButton(
      onClick = { openSalonDirections(context, state.shopSettings.shopName, state.shopSettings.address) },
      shape = RoundedCornerShape(50),
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auth_directions_button"),
    ) {
      Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.size(8.dp))
      Text("Get Directions · Hutatma Chowk, Daund")
    }
  }
}
