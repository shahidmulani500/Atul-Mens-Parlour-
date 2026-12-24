package com.example.data

import com.example.BuildConfig

object SupabaseConfig {
  val url: String
    get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

  val anonKey: String
    get() = BuildConfig.SUPABASE_ANON_KEY.trim()

  val isConfigured: Boolean
    get() = isValidConfig(url, anonKey)

  fun isValidConfig(candidateUrl: String, candidateKey: String): Boolean {
    val u = candidateUrl.trim().trimEnd('/')
    val k = candidateKey.trim()
    return u.startsWith("https://") &&
      !u.contains("YOUR_PROJECT_REF", ignoreCase = true) &&
      k.isNotBlank() &&
      !k.contains("YOUR_SUPABASE_ANON_KEY", ignoreCase = true)
  }

  val realtimeWebSocketUrl: String
    get() = url.replaceFirst("https://", "wss://")
      .replaceFirst("http://", "ws://") +
      "/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
}
