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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.SampleCatalogData
import com.example.ui.components.SetupRequiredBanner
import com.example.ui.components.openSalonDirections
import com.example.ui.theme.SalonTheme
import com.example.viewmodel.SalonUiState

private enum class AuthMode { LOGIN, SIGNUP, FORGOT }

/**
 * Matches attached screen_e93d5059.png & code_d633e142.html:
 * - Centered dark circular scissors badge with #EE8E2E icon
 * - "Atul Saloon" Mulish heading + subtitle
 * - White rounded-2xl card with pill segmented switcher (Log In / Create Account)
 * - Labeled rounded-lg inputs with leading icons
 * - Privacy notice callout in #FFF1E8 on Create Account
 * - Compact bottom install/info footer card
 */
@Composable
fun AuthScreen(
  state: SalonUiState,
  onSignIn: (String, String) -> Unit,
  onSignUp: (String, String, String, String) -> Unit,
  onForgotPassword: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  val context = LocalContext.current
  var mode by remember { mutableStateOf(AuthMode.LOGIN) }
  var fullName by remember { mutableStateOf("") }
  var mobile by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SalonTheme.colors.accent,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedContainerColor = SalonTheme.colors.cardSurface,
    unfocusedContainerColor = SalonTheme.colors.cardSurface,
  )

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    // Subtle back control
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("auth_back_button")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
      }
    }

    // Centered Brand Header (matches screen_e93d5059.png!)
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
          imageVector = Icons.Filled.ContentCut,
          contentDescription = null,
          tint = SalonTheme.colors.accent,
          modifier = Modifier.size(30.dp),
        )
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = state.shopSettings.shopName,
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = "Grooming by ${state.shopSettings.ownerName} · Book your slot in seconds",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(50))
          .clickable {
            openSalonDirections(context, state.shopSettings.shopName, state.shopSettings.address)
          }
          .padding(horizontal = 10.dp, vertical = 4.dp)
          .testTag("auth_location_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.LocationOn,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = state.shopSettings.address,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }

    if (!state.isLocalMode && !state.isSupabaseConfigured) {
      SetupRequiredBanner()
    }

    if (state.authNotice != null) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = SalonTheme.colors.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = state.authNotice,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(14.dp),
        )
      }
    }

    // Main Auth Card (rounded-2xl white surface!)
    Surface(
      shape = RoundedCornerShape(28.dp),
      color = SalonTheme.colors.cardSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Pill Segmented Switcher (Log In / Create Account)
        if (mode != AuthMode.FORGOT) {
          Surface(
            shape = RoundedCornerShape(50),
            color = SalonTheme.colors.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              AuthSegmentPill(
                label = "Log In",
                selected = mode == AuthMode.LOGIN,
                onClick = { mode = AuthMode.LOGIN },
                testTag = "switch_to_login",
                modifier = Modifier.weight(1f),
              )
              AuthSegmentPill(
                label = "Create Account",
                selected = mode == AuthMode.SIGNUP,
                onClick = { mode = AuthMode.SIGNUP },
                testTag = "switch_to_signup",
                modifier = Modifier.weight(1f),
              )
            }
          }
        } else {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SalonTheme.colors.surfaceContainer)
                .clickable { mode = AuthMode.LOGIN },
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to login", modifier = Modifier.size(18.dp))
            }
            Text("Reset password", style = MaterialTheme.typography.titleLarge)
          }
          Text(
            "Enter your registered email to receive password reset instructions.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (mode == AuthMode.SIGNUP) {
          LabeledAuthField(label = "Full name") {
            OutlinedTextField(
              value = fullName,
              onValueChange = { fullName = it },
              placeholder = { Text("e.g. Rohan Deshmukh") },
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
            )
          }
          LabeledAuthField(label = "Mobile number") {
            OutlinedTextField(
              value = mobile,
              onValueChange = { mobile = it.filter { ch -> ch.isDigit() }.take(10) },
              placeholder = { Text("10-digit mobile number") },
              leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_mobile_input"),
            )
          }
        }

        LabeledAuthField(label = "Email address") {
          OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            placeholder = { Text("you@example.com") },
            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
          )
        }

        if (mode != AuthMode.FORGOT) {
          LabeledAuthField(label = if (mode == AuthMode.SIGNUP) "Create password" else "Password") {
            OutlinedTextField(
              value = password,
              onValueChange = { password = it },
              placeholder = {
                Text(if (mode == AuthMode.SIGNUP) "Minimum 6 characters" else "Enter your password")
              },
              leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
              trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                  Icon(
                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = "Toggle password visibility",
                  )
                }
              },
              visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
            )
          }
        }

        if (mode == AuthMode.LOGIN) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { mode = AuthMode.FORGOT }) {
              Text(
                "Forgot password?",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }

        if (mode == AuthMode.SIGNUP) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = SalonTheme.colors.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = buildAnnotatedString {
                  append("Your ")
                  withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                    append("first name")
                  }
                  append(" appears on the public slot board to show which slots are held. Your mobile number and email stay private.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Button(
          onClick = {
            when (mode) {
              AuthMode.LOGIN -> onSignIn(email, password)
              AuthMode.SIGNUP -> onSignUp(fullName, mobile, email, password)
              AuthMode.FORGOT -> onForgotPassword(email)
            }
          },
          enabled = !state.isBusy,
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(
            containerColor = if (mode == AuthMode.FORGOT) SalonTheme.colors.accent else SalonTheme.colors.actionDark,
            contentColor = if (mode == AuthMode.FORGOT) SalonTheme.colors.onAccent else SalonTheme.colors.onActionDark,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("auth_submit_button"),
        ) {
          if (state.isBusy) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              color = if (mode == AuthMode.FORGOT) SalonTheme.colors.onAccent else SalonTheme.colors.onActionDark,
              strokeWidth = 2.dp,
            )
          } else {
            Text(
              text = when (mode) {
                AuthMode.LOGIN -> "Log In to ${state.shopSettings.shopName}"
                AuthMode.SIGNUP -> "Create Customer Account"
                AuthMode.FORGOT -> "Send Reset Link"
              },
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    }

    // Clearly labeled Demo / Testing Accounts card (for local testing only)
    if (state.isLocalMode) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = SalonTheme.colors.surfaceContainerLow,
        border = BorderStroke(1.dp, SalonTheme.colors.accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              "Demo Accounts (Testing only)",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
              shape = RoundedCornerShape(50),
              color = SalonTheme.colors.cardSurface,
            ) {
              Text(
                "Local",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                email = SampleCatalogData.DEMO_CUSTOMER_EMAIL
                password = SampleCatalogData.DEMO_CUSTOMER_PASS
                onSignIn(SampleCatalogData.DEMO_CUSTOMER_EMAIL, SampleCatalogData.DEMO_CUSTOMER_PASS)
              },
              enabled = !state.isBusy,
              shape = RoundedCornerShape(50),
              colors = ButtonDefaults.buttonColors(
                containerColor = SalonTheme.colors.actionDark,
                contentColor = SalonTheme.colors.onActionDark,
              ),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("demo_customer_login_button"),
            ) {
              Text("Demo Customer", style = MaterialTheme.typography.labelMedium)
            }
            Button(
              onClick = {
                email = SampleCatalogData.DEMO_ADMIN_EMAIL
                password = SampleCatalogData.DEMO_ADMIN_PASS
                onSignIn(SampleCatalogData.DEMO_ADMIN_EMAIL, SampleCatalogData.DEMO_ADMIN_PASS)
              },
              enabled = !state.isBusy,
              shape = RoundedCornerShape(50),
              colors = ButtonDefaults.buttonColors(
                containerColor = SalonTheme.colors.accent,
                contentColor = SalonTheme.colors.onAccent,
              ),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("demo_admin_login_button"),
            ) {
              Text("Demo Admin", style = MaterialTheme.typography.labelMedium)
            }
          }
          Text(
            "Customer: ${SampleCatalogData.DEMO_CUSTOMER_EMAIL} · ${SampleCatalogData.DEMO_CUSTOMER_PASS}\n" +
              "Admin: ${SampleCatalogData.DEMO_ADMIN_EMAIL} · ${SampleCatalogData.DEMO_ADMIN_PASS}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Bottom info card (mirrors the compact footer card on screen_e93d5059.png)
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = SalonTheme.colors.cardSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          Icons.Filled.PhoneAndroid,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          "Instant booking updates, live slot board & UPI verification on Android.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun AuthSegmentPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = if (selected) SalonTheme.colors.actionDark else Color.Transparent,
    modifier = modifier
      .height(42.dp)
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun LabeledAuthField(label: String, field: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    field()
  }
}
