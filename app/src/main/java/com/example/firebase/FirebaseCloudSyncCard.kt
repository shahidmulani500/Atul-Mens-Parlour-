package com.example.firebase

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.model.SalonService
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedText
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun FirebaseCloudSyncCard(
  services: List<SalonService>,
  preferredLanguage: String,
  themeMode: String,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  var authError by remember { mutableStateOf<String?>(null) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = if (currentUser != null) Icons.Filled.CloudDone else Icons.Filled.Bookmark,
          contentDescription = null,
          tint = SalonTheme.colors.accent,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text("Firebase Cloud Sync", style = MaterialTheme.typography.titleMedium)
          Text(
            text = if (currentUser != null) {
              "Signed in as ${currentUser?.email ?: currentUser?.displayName ?: "Google user"}"
            } else {
              "Connect Google Sign-In to sync favorite services across devices"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (authError != null) {
        Text(
          text = authError!!,
          style = MaterialTheme.typography.bodySmall,
          color = StatusBookedText,
        )
      }

      val user = currentUser
      if (user == null) {
        GoogleSignInButton(
          onAuthSuccess = {
            authError = null
            currentUser = Firebase.auth.currentUser
          },
          onAuthError = { msg -> authError = msg },
          modifier = Modifier.fillMaxWidth().height(48.dp),
          label = "Sign in with Google",
        )
      } else {
        key(user.uid) {
          val vm: FirebaseBookmarksViewModel = viewModel(
            key = user.uid,
            factory = viewModelFactory {
              initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                  "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirebaseFirestore.getInstance(
                  app.getString(R.string.firestore_database_id)
                )
                FirebaseBookmarksViewModel(FirebaseRepository(db), user.uid)
              }
            },
          )

          LaunchedEffect(user.uid, preferredLanguage, themeMode) {
            vm.syncUserProfile(
              displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Atul Salon Guest",
              email = user.email,
              photoUrl = user.photoUrl?.toString(),
              preferredLanguage = preferredLanguage,
              themeMode = themeMode,
            )
          }

          val bookmarksState by vm.bookmarksState.collectAsStateWithLifecycle()
          val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()
          var selectedServiceId by remember(services) { mutableStateOf(services.firstOrNull()?.id) }

          if (services.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val activeService = services.firstOrNull { it.id == selectedServiceId } ?: services.first()
              FilterChip(
                selected = true,
                onClick = {
                  val idx = services.indexOfFirst { it.id == activeService.id }
                  val next = services[(idx + 1) % services.size]
                  selectedServiceId = next.id
                },
                label = { Text(activeService.name) },
                modifier = Modifier.weight(1f).testTag("firebase_bookmark_service_chip"),
              )
              Button(
                onClick = { vm.addBookmark(activeService.id, activeService.name) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.height(48.dp).testTag("firebase_save_bookmark_button"),
              ) {
                Text("Save")
              }
            }
          }

          if (!actionMessage.isNullOrBlank()) {
            Text(
              text = actionMessage!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }

          when (val s = bookmarksState) {
            FirebaseUiState.Loading -> {
              CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            is FirebaseUiState.Error -> {
              Text(s.message, style = MaterialTheme.typography.bodySmall, color = StatusBookedText)
            }
            is FirebaseUiState.Success -> {
              if (s.data.isEmpty()) {
                Text(
                  "No saved services yet. Tap Save to bookmark a service in Firestore.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                s.data.take(5).forEach { bm ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(bm.serviceName, style = MaterialTheme.typography.bodyMedium)
                      if (bm.note.isNotBlank()) {
                        Text(
                          bm.note,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    IconButton(
                      onClick = { vm.deleteBookmark(bm.id) },
                      modifier = Modifier.testTag("firebase_delete_bookmark_${bm.id}"),
                    ) {
                      Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Remove bookmark",
                        tint = StatusBookedText,
                      )
                    }
                  }
                }
              }
            }
          }

          OutlinedButton(
            onClick = {
              signOutFromFirebase(credentialManager, scope) {
                currentUser = null
              }
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("firebase_sign_out_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Sign out of Google")
          }
        }
      }
    }
  }
}
