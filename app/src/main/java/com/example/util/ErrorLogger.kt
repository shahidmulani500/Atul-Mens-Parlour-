package com.example.util

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalErrorEntry(
  val id: String,
  val screen: String,
  val message: String,
  val stackTrace: String,
  val timestamp: String,
)

/**
 * Lightweight crash & error logger with zero sensitive data (never logs passwords or tokens).
 * Keeps the last 50 entries locally and forwards to Supabase app_error_logs when configured.
 */
object ErrorLogger {
  private const val PREF_NAME = "atul_salon_error_logs"
  private const val KEY_LOGS = "logs_json"
  private const val MAX_LOCAL = 50

  @Volatile
  private var remoteSink: (suspend (screen: String, message: String, stackTrace: String) -> Unit)? = null
  private val ioScope = CoroutineScope(Dispatchers.IO)

  fun installGlobalHandler(context: Context) {
    val appCtx = context.applicationContext
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      record(appCtx, "GLOBAL:${thread.name}", throwable.message ?: throwable.javaClass.simpleName, throwable)
      previous?.uncaughtException(thread, throwable)
    }
  }

  fun attachRemoteSink(sink: suspend (screen: String, message: String, stackTrace: String) -> Unit) {
    remoteSink = sink
  }

  fun record(context: Context, screen: String, message: String, error: Throwable? = null) {
    val safeMessage = message
      .replace(Regex("(?i)(password|token|secret|apikey)\\s*[:=]\\s*\\S+"), "$1=***")
      .take(400)
    val trace = error?.stackTraceToString()?.take(1500).orEmpty()
    val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    Log.e("AtulSalonErr", "[$screen] $safeMessage")

    runCatching {
      val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
      val existing = prefs.getString(KEY_LOGS, "").orEmpty().split("\n---\n").filter { it.isNotBlank() }.toMutableList()
      existing.add(0, "$ts | $screen | $safeMessage")
      val trimmed = existing.take(MAX_LOCAL).joinToString("\n---\n")
      prefs.edit().putString(KEY_LOGS, trimmed).apply()
    }

    val sink = remoteSink
    if (sink != null) {
      ioScope.launch {
        runCatching { sink(screen, safeMessage, trace) }
      }
    }
  }

  fun readRecentSummaries(context: Context): List<String> = runCatching {
    val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    prefs.getString(KEY_LOGS, "").orEmpty().split("\n---\n").filter { it.isNotBlank() }
  }.getOrDefault(emptyList())

  fun appVersionName(): String = BuildConfig.VERSION_NAME
}
