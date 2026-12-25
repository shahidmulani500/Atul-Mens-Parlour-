package com.example.data

import com.example.BuildConfig

object SupabaseConfig {
  val url: String
    get() = normalizeUrl(BuildConfig.SUPABASE_URL)

  val anonKey: String
    get() = BuildConfig.SUPABASE_ANON_KEY.trim().trim('"', '\'')

  val isConfigured: Boolean
    get() = isValidConfig(url, anonKey)

  fun normalizeUrl(raw: String): String {
    val cleaned = raw.trim().trim('"', '\'').trimEnd('/')
    val dashboardMatch = Regex("^https?://(?:app\\.)?supabase\\.com/(?:dashboard/)?project/([a-z0-9]+)(?:/.*)?$", RegexOption.IGNORE_CASE)
      .find(cleaned)
    if (dashboardMatch != null) {
      val ref = dashboardMatch.groupValues[1]
      return "https://$ref.supabase.co"
    }
    return cleaned
      .removeSuffix("/rest/v1")
      .removeSuffix("/auth/v1")
      .trimEnd('/')
  }

  fun isValidConfig(candidateUrl: String, candidateKey: String): Boolean {
    val u = normalizeUrl(candidateUrl)
    val k = candidateKey.trim().trim('"', '\'')
    val looksLikeHostUrl = Regex("^https://[a-z0-9.-]+(?::\\d+)?$", RegexOption.IGNORE_CASE).matches(u)
    return looksLikeHostUrl &&
      !u.contains("YOUR_PROJECT_REF", ignoreCase = true) &&
      !u.contains("supabase.com/dashboard", ignoreCase = true) &&
      !u.startsWith("sb_", ignoreCase = true) &&
      !u.startsWith("eyJ") &&
      k.isNotBlank() &&
      !k.contains("YOUR_SUPABASE_ANON_KEY", ignoreCase = true)
  }

  val realtimeWebSocketUrl: String
    get() = url.replaceFirst("https://", "wss://")
      .replaceFirst("http://", "ws://") +
      "/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
}
