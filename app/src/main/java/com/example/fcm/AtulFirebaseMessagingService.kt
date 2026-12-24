package com.example.fcm

import com.example.data.LocalNotificationHelper
import com.example.data.SessionStore
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.data.SupabaseSalonStore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AtulFirebaseMessagingService : FirebaseMessagingService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    serviceScope.launch {
      val store = SessionStore(applicationContext)
      store.saveFcmToken(token)
      if (SupabaseConfig.isConfigured) {
        runCatching {
          val session = store.loadSession()
          if (session != null) {
            SupabaseSalonStore(SupabaseClient(), store).registerPushToken("android", token)
          }
        }
      }
    }
  }

  override fun onMessageReceived(remoteMessage: RemoteMessage) {
    super.onMessageReceived(remoteMessage)
    val title = remoteMessage.notification?.title
      ?: remoteMessage.data["title"]
      ?: "Atul Salon"
    val body = remoteMessage.notification?.body
      ?: remoteMessage.data["body"]
      ?: remoteMessage.data["message"]
      ?: "Booking update available"
    val notificationId = remoteMessage.messageId?.hashCode() ?: System.currentTimeMillis().toInt()
    LocalNotificationHelper.showNotification(applicationContext, title, body, notificationId)
  }
}
