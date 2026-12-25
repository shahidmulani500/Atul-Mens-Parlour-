package com.example.firebase

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FirebaseBookmarksViewModel(
  private val repository: FirebaseRepository,
  private val currentUserId: String,
) : ViewModel() {

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  val bookmarksState: StateFlow<FirebaseUiState<List<SalonBookmark>>> =
    repository.observeBookmarks(currentUserId)
      .map<List<SalonBookmark>, FirebaseUiState<List<SalonBookmark>>> { FirebaseUiState.Success(it) }
      .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing bookmarks", rootError)
        emit(FirebaseUiState.Error(rootError.message ?: "Failed to load saved services."))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = FirebaseUiState.Loading,
      )

  fun syncUserProfile(
    displayName: String,
    email: String?,
    photoUrl: String?,
    preferredLanguage: String,
    themeMode: String,
  ) {
    viewModelScope.launch {
      val result = repository.upsertUserProfile(
        displayName = displayName,
        email = email,
        photoUrl = photoUrl,
        preferredLanguage = preferredLanguage,
        themeMode = themeMode,
      )
      result.onFailure {
        _actionMessage.value = "Could not sync Firebase profile."
      }
    }
  }

  fun addBookmark(serviceId: String, serviceName: String, note: String = "") {
    viewModelScope.launch {
      val result = repository.addBookmark(serviceId, serviceName, note)
      _actionMessage.value = if (result.isSuccess) {
        "Saved to Firebase bookmarks."
      } else {
        result.exceptionOrNull()?.message ?: "Failed to save bookmark."
      }
    }
  }

  fun deleteBookmark(bookmarkId: String) {
    viewModelScope.launch {
      val result = repository.deleteBookmark(bookmarkId)
      _actionMessage.value = if (result.isSuccess) {
        "Bookmark removed."
      } else {
        result.exceptionOrNull()?.message ?: "Failed to remove bookmark."
      }
    }
  }

  fun clearMessage() {
    _actionMessage.value = null
  }

  private companion object {
    const val TAG = "FirebaseBookmarksVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
