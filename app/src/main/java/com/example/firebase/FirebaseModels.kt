package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirebaseUserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val email: String = "",
  val photoUrl: String = "",
  val preferredLanguage: String = "en",
  val themeMode: String = "system",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SalonBookmark(
  @DocumentId val id: String = "",
  val userId: String = "",
  val serviceId: String = "",
  val serviceName: String = "",
  val note: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

sealed interface FirebaseUiState<out T> {
  data object Loading : FirebaseUiState<Nothing>
  data class Success<T>(val data: T) : FirebaseUiState<T>
  data class Error(val message: String) : FirebaseUiState<Nothing>
}
