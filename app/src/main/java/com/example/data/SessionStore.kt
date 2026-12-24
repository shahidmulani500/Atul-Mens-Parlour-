package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccentPreset
import com.example.model.AppLanguage
import com.example.model.AuthSession
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.salonDataStore by preferencesDataStore(name = "atul_salon_prefs")

data class LocalPrefs(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val accentHex: String = AccentPreset.DEFAULT_HEX,
  val notificationsEnabled: Boolean = true,
  val language: AppLanguage = AppLanguage.EN,
  val biometricEnabled: Boolean = false,
)

class SessionStore(private val context: Context) {

  private object Keys {
    val ACCESS_TOKEN = stringPreferencesKey("access_token")
    val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    val USER_ID = stringPreferencesKey("user_id")
    val USER_EMAIL = stringPreferencesKey("user_email")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT_HEX = stringPreferencesKey("accent_hex")
    val NOTIFS_ENABLED = booleanPreferencesKey("notifications_enabled")
    val LANGUAGE_CODE = stringPreferencesKey("language_code")
    val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
    val FCM_TOKEN = stringPreferencesKey("fcm_token")
    val LOCAL_DB_JSON = stringPreferencesKey("local_db_json")
  }

  val localPrefs: Flow<LocalPrefs> = context.salonDataStore.data.map { prefs ->
    LocalPrefs(
      themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE] ?: "system"),
      accentHex = prefs[Keys.ACCENT_HEX] ?: AccentPreset.DEFAULT_HEX,
      notificationsEnabled = prefs[Keys.NOTIFS_ENABLED] ?: true,
      language = AppLanguage.fromCode(prefs[Keys.LANGUAGE_CODE]),
      biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
    )
  }

  suspend fun saveLocalDbJson(json: String) {
    context.salonDataStore.edit { it[Keys.LOCAL_DB_JSON] = json }
  }

  suspend fun loadLocalDbJson(): String? = context.salonDataStore.data.first()[Keys.LOCAL_DB_JSON]

  suspend fun saveSessionUserId(userId: String?) {
    context.salonDataStore.edit { prefs ->
      if (userId == null) prefs.remove(Keys.USER_ID) else prefs[Keys.USER_ID] = userId
    }
  }

  suspend fun loadSessionUserId(): String? = context.salonDataStore.data.first()[Keys.USER_ID]

  suspend fun saveSession(session: AuthSession) {
    context.salonDataStore.edit { prefs ->
      prefs[Keys.ACCESS_TOKEN] = session.accessToken
      prefs[Keys.REFRESH_TOKEN] = session.refreshToken
      prefs[Keys.USER_ID] = session.userId
      prefs[Keys.USER_EMAIL] = session.email
    }
  }

  suspend fun loadSession(): AuthSession? {
    val prefs = context.salonDataStore.data.first()
    val access = prefs[Keys.ACCESS_TOKEN] ?: return null
    val refresh = prefs[Keys.REFRESH_TOKEN].orEmpty()
    val uid = prefs[Keys.USER_ID] ?: return null
    val email = prefs[Keys.USER_EMAIL].orEmpty()
    return if (access.isNotBlank() && uid.isNotBlank()) {
      AuthSession(access, refresh, uid, email)
    } else null
  }

  suspend fun clearSession() {
    context.salonDataStore.edit { prefs ->
      prefs.remove(Keys.ACCESS_TOKEN)
      prefs.remove(Keys.REFRESH_TOKEN)
      prefs.remove(Keys.USER_ID)
      prefs.remove(Keys.USER_EMAIL)
    }
  }

  suspend fun saveThemeMode(mode: ThemeMode) {
    context.salonDataStore.edit { it[Keys.THEME_MODE] = mode.key }
  }

  suspend fun saveAccentHex(hex: String) {
    context.salonDataStore.edit { it[Keys.ACCENT_HEX] = hex }
  }

  suspend fun saveNotificationsEnabled(enabled: Boolean) {
    context.salonDataStore.edit { it[Keys.NOTIFS_ENABLED] = enabled }
  }

  suspend fun saveLanguage(language: AppLanguage) {
    context.salonDataStore.edit {
      it[Keys.LANGUAGE_CODE] = language.code
    }
  }

  suspend fun saveBiometricEnabled(enabled: Boolean) {
    context.salonDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
  }

  suspend fun saveFcmToken(token: String) {
    context.salonDataStore.edit { it[Keys.FCM_TOKEN] = token }
  }

  suspend fun loadFcmToken(): String? = context.salonDataStore.data.first()[Keys.FCM_TOKEN]
}
