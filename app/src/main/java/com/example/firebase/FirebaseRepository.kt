package com.example.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirebaseRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("Please sign in with Google before accessing Firebase cloud sync.")

  fun observeUserProfile(userId: String): Flow<FirebaseUserProfile?> = flow {
    if (userId.isBlank()) {
      emit(null)
      return@flow
    }
    val path = "users/$userId"
    emitAll(
      db.collection("users").document(userId)
        .snapshots()
        .map { snapshot ->
          snapshot.toObject(FirebaseUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun upsertUserProfile(
    displayName: String,
    email: String?,
    photoUrl: String?,
    preferredLanguage: String,
    themeMode: String,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val cleanName = displayName.trim().ifBlank { "Atul Salon Guest" }.take(80)
      val cleanLang = preferredLanguage.takeIf { it in setOf("en", "mr", "hi") } ?: "en"
      val cleanTheme = themeMode.takeIf { it in setOf("light", "dark", "system") } ?: "system"
      val docRef = db.collection("users").document(uid)
      docPath = docRef.path

      val existingSnap = docRef.get().await()
      if (!existingSnap.exists()) {
        val createPayload = mutableMapOf<String, Any>(
          "userId" to uid,
          "displayName" to cleanName,
          "preferredLanguage" to cleanLang,
          "themeMode" to cleanTheme,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        email?.trim()?.takeIf { it.isNotEmpty() }?.let { createPayload["email"] = it.take(160) }
        photoUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { createPayload["photoUrl"] = it.take(500) }
        docRef.set(createPayload).await()
      } else {
        val updatePayload = mutableMapOf<String, Any>(
          "displayName" to cleanName,
          "preferredLanguage" to cleanLang,
          "themeMode" to cleanTheme,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        email?.trim()?.takeIf { it.isNotEmpty() }?.let { updatePayload["email"] = it.take(160) }
        photoUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { updatePayload["photoUrl"] = it.take(500) }
        docRef.update(updatePayload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  fun observeBookmarks(userId: String): Flow<List<SalonBookmark>> = flow {
    if (userId.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "users/$userId/bookmarks"
    emitAll(
      db.collection("users").document(userId).collection("bookmarks")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(SalonBookmark::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun addBookmark(serviceId: String, serviceName: String, note: String = ""): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bookmarks"
    return try {
      val uid = requireUserId()
      val cleanServiceId = serviceId.trim().take(128)
      val cleanServiceName = serviceName.trim().take(120)
      val cleanNote = note.trim().take(240)
      require(cleanServiceId.isNotEmpty()) { "Service ID is required." }
      require(cleanServiceName.isNotEmpty()) { "Service name is required." }

      val docRef = db.collection("users").document(uid).collection("bookmarks").document()
      docPath = docRef.path
      val payload = mutableMapOf<String, Any>(
        "userId" to uid,
        "serviceId" to cleanServiceId,
        "serviceName" to cleanServiceName,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (cleanNote.isNotEmpty()) {
        payload["note"] = cleanNote
      }
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateBookmarkNote(bookmarkId: String, note: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bookmarks/$bookmarkId"
    return try {
      val uid = requireUserId()
      require(bookmarkId.isNotBlank()) { "Bookmark ID is required." }
      val docRef = db.collection("users").document(uid).collection("bookmarks").document(bookmarkId)
      docPath = docRef.path
      docRef.update(
        mapOf(
          "note" to note.trim().take(240),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteBookmark(bookmarkId: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bookmarks/$bookmarkId"
    return try {
      val uid = requireUserId()
      require(bookmarkId.isNotBlank()) { "Bookmark ID is required." }
      val docRef = db.collection("users").document(uid).collection("bookmarks").document(bookmarkId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }
}
