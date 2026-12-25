package com.example.viewmodel

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuthRepository
import com.example.data.BookingRepository
import com.example.data.LocalNotificationHelper
import com.example.data.LocalSalonStore
import com.example.data.NotificationRepository
import com.example.data.SalonRuleException
import com.example.data.SampleCatalogData
import com.example.data.ServiceRepository
import com.example.data.SessionStore
import com.example.data.SettingsRepository
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.data.SupabaseSalonStore
import com.example.i18n.SalonStrings
import com.example.model.AccentPreset
import com.example.model.AdminAnalytics
import com.example.model.AdminAuditLog
import com.example.model.AppErrorLog
import com.example.model.AppLanguage
import com.example.model.AppNotification
import com.example.model.AuthSession
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.GalleryPhoto
import com.example.model.HairstylePreference
import com.example.model.PaymentRecord
import com.example.model.SalonOffer
import com.example.model.SalonReview
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.SlotBoardEntry
import com.example.model.Stylist
import com.example.model.ThemeMode
import com.example.model.UserProfile
import com.example.model.WorkingHour
import com.example.security.PinAndBiometricManager
import com.example.security.PinVerifyResult
import com.example.util.ErrorLogger
import com.example.util.SalonTimeAndValidation
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen {
  HOME,
  SLOT_BOARD,
  BOOKING,
  MY_BOOKINGS,
  PROFILE,
  NOTIFICATIONS,
  SETTINGS,
  AUTH,
  RESET_PASSWORD,
  SALON_DETAILS,
  TRUST_INFO,
  ADMIN,
}

data class SalonUiState(
  val isLocalMode: Boolean = !SupabaseConfig.isConfigured,
  val isSupabaseConfigured: Boolean = SupabaseConfig.isConfigured,
  val isDatabaseSchemaMissing: Boolean = false,
  val isBootstrapping: Boolean = true,
  val isBusy: Boolean = false,
  val isOffline: Boolean = false,
  val currentScreen: AppScreen = AppScreen.HOME,
  val previousScreen: AppScreen = AppScreen.HOME,
  val authIntentAdminTab: Boolean = false,
  val trustPageType: String = "privacy", // privacy | terms | cancellation | help

  // Preferences (instant live preview; persisted on Save, reverted on leave without Save)
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val accentHex: String = AccentPreset.DEFAULT_HEX,
  val notificationsEnabled: Boolean = true,
  val language: AppLanguage = AppLanguage.EN,
  val biometricEnabled: Boolean = false,
  val settingsDirty: Boolean = false,

  // App Lock (PIN & Biometric)
  val hasPinSet: Boolean = false,
  val isPinLocked: Boolean = false,
  val biometricAvailable: Boolean = false,
  val biometricNotice: String? = null,
  val pinRemainingAttempts: Int = PinAndBiometricManager.MAX_ATTEMPTS,
  val pinLockSecondsRemaining: Int = 0,

  // Auth & Password Reset Deep Link
  val session: AuthSession? = null,
  val profile: UserProfile? = null,
  val authNotice: String? = null,
  val pendingEmailConfirmation: String? = null,
  val recoveryAccessToken: String? = null,
  val resetLinkError: Boolean = false,

  // Public / Shop Data
  val shopSettings: ShopSettings = SampleCatalogData.defaultShopSettings(),
  val workingHours: List<WorkingHour> = SampleCatalogData.defaultWorkingHours(),
  val blockedSlots: List<BlockedSlot> = emptyList(),
  val services: List<SalonService> = emptyList(),
  val stylists: List<Stylist> = SampleCatalogData.defaultStylists(),
  val offers: List<SalonOffer> = emptyList(),
  val galleryPhotos: List<GalleryPhoto> = emptyList(),
  val reviews: List<SalonReview> = emptyList(),
  val slotBoard: List<SlotBoardEntry> = emptyList(),

  // User Data
  val bookings: List<Booking> = emptyList(),
  val notifications: List<AppNotification> = emptyList(),
  val hairstylePreferences: List<HairstylePreference> = emptyList(),

  // Admin Data
  val adminCustomers: List<UserProfile> = emptyList(),
  val adminPayments: List<PaymentRecord> = emptyList(),
  val adminAuditLogs: List<AdminAuditLog> = emptyList(),
  val adminErrorLogs: List<AppErrorLog> = emptyList(),
  val adminAnalytics: AdminAnalytics = AdminAnalytics(),

  // Filters & Pre-selection
  val searchQuery: String = "",
  val selectedCategory: String = "All",
  val selectedDate: String = SalonTimeAndValidation.todayIsoDate(),
  val preselectedServiceId: String? = null,
  val preselectedServiceIds: List<String> = emptyList(),
  val preselectedSlotTime: String? = null,
  val preselectedOfferId: String? = null,
  val preselectedHairstyle: String? = null,
  val preselectedHairstyleNotes: String? = null,

  // Update available banner
  val updateBannerDismissed: Boolean = false,

  // Screen-scoped inline errors & notices
  val snackbarMessage: String? = null,
  val authError: String? = null,
  val bookingError: String? = null,
  val settingsError: String? = null,
  val adminError: String? = null,
  val pinError: String? = null,
  val settingsSavedNotice: Boolean = false,
  val isRealtimeConnected: Boolean = true,
) {
  val unreadNotificationsCount: Int get() = notifications.count { !it.isRead }
  val pendingBookingsCount: Int get() = bookings.count { it.status == "pending" }
  val isUpdateAvailable: Boolean
    get() = !updateBannerDismissed && SalonTimeAndValidation.isNewerVersion(
      shopSettings.latestAppVersion,
      ErrorLogger.appVersionName(),
    )
  val lunchOverlapBookings: List<Booking>
    get() = SalonTimeAndValidation.findLunchOverlapBookings(
      bookings = bookings,
      lunchBreakEnabled = shopSettings.lunchBreakEnabled,
      lunchBreakStart = shopSettings.lunchBreakStart,
      lunchBreakEnd = shopSettings.lunchBreakEnd,
    )

  val approvedReviews: List<SalonReview>
    get() = reviews.filter { it.approvalStatus == "approved" && it.isVisible }

  val averageRating: Double
    get() = approvedReviews.let { vis ->
      if (vis.isEmpty()) 0.0 else vis.map { it.rating }.average()
    }

  fun t(key: String, vararg args: Any?): String =
    SalonStrings.get(key, language, shopSettings.i18nOverrides, *args)
}

private data class PrefSnapshot(
  val themeMode: ThemeMode,
  val accentHex: String,
  val notificationsEnabled: Boolean,
  val language: AppLanguage,
)

class SalonViewModel(application: Application) : AndroidViewModel(application) {

  companion object {
    private const val ADMIN_INACTIVITY_TIMEOUT_MS = 15 * 60 * 1000L
    const val ADMIN_ALERT_MOBILE = "9890717399"
  }

  private val useSupabase = SupabaseConfig.isConfigured
  private val sessionStore = SessionStore(application.applicationContext)
  private val pinManager = PinAndBiometricManager(application.applicationContext)
  private val supabaseClient = if (useSupabase) SupabaseClient() else null

  private val supabaseStore: SupabaseSalonStore? = supabaseClient?.let {
    SupabaseSalonStore(it, sessionStore)
  }
  private val localStore: LocalSalonStore? = if (!useSupabase) {
    LocalSalonStore(
      loadJson = sessionStore::loadLocalDbJson,
      saveJson = sessionStore::saveLocalDbJson,
      loadSessionUserId = sessionStore::loadSessionUserId,
      saveSessionUserId = sessionStore::saveSessionUserId,
    )
  } else null

  private val authRepo: AuthRepository = supabaseStore ?: localStore!!
  private val serviceRepo: ServiceRepository = supabaseStore ?: localStore!!
  private val bookingRepo: BookingRepository = supabaseStore ?: localStore!!
  private val notificationRepo: NotificationRepository = supabaseStore ?: localStore!!
  private val settingsRepo: SettingsRepository = supabaseStore ?: localStore!!

  private val seenNotificationIds = mutableSetOf<String>()
  private var connectivityManager: ConnectivityManager? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  private var adminInactivityJob: Job? = null
  private var pinCountdownJob: Job? = null
  private var lastAdminActivityMs: Long = System.currentTimeMillis()
  private var lastBackgroundAtMs: Long = 0L
  private var sessionUnlocked: Boolean = false
  private var bootstrapFinished: Boolean = false
  private var savedPrefsSnapshot: PrefSnapshot? = null
  private var isInSettingsPreview = false

  private val _uiState = MutableStateFlow(
    SalonUiState(
      hasPinSet = pinManager.hasPinSet(),
      isPinLocked = pinManager.hasPinSet(),
      biometricAvailable = pinManager.isBiometricAvailable(),
      pinRemainingAttempts = pinManager.remainingAttempts(),
      pinLockSecondsRemaining = pinManager.remainingLockSeconds(),
    )
  )
  val uiState: StateFlow<SalonUiState> = _uiState.asStateFlow()

  private fun isMissingSchemaError(message: String?): Boolean {
    val m = message.orEmpty()
    return m.contains("schema cache", ignoreCase = true) ||
      m.contains("PGRST205", ignoreCase = true) ||
      m.contains("PGRST202", ignoreCase = true) ||
      m.contains("Could not find the table", ignoreCase = true) ||
      m.contains("Could not find the function", ignoreCase = true)
  }

  init {
    ErrorLogger.installGlobalHandler(application)
    ErrorLogger.attachRemoteSink { screen, message, trace ->
      if (!isMissingSchemaError(message)) {
        authRepo.logError(screen, message, trace)
      }
    }
    observeLocalPrefs()
    observeConnectivity()
    if (pinManager.remainingLockSeconds() > 0) startPinLockCountdown()
    bootstrap()
  }

  private fun observeLocalPrefs() {
    viewModelScope.launch {
      sessionStore.localPrefs.collect { prefs ->
        if (!isInSettingsPreview) {
          _uiState.update {
            it.copy(
              themeMode = prefs.themeMode,
              accentHex = prefs.accentHex,
              notificationsEnabled = prefs.notificationsEnabled,
              language = prefs.language,
              biometricEnabled = prefs.biometricEnabled,
            )
          }
        } else {
          _uiState.update { it.copy(biometricEnabled = prefs.biometricEnabled) }
        }
      }
    }
  }

  private fun observeConnectivity() {
    runCatching {
      val cm = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
      connectivityManager = cm
      val currentCaps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
      val onlineNow = currentCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
      _uiState.update { it.copy(isOffline = !onlineNow) }

      val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          val wasOffline = _uiState.value.isOffline
          _uiState.update { it.copy(isOffline = false) }
          if (bootstrapFinished && (wasOffline || _uiState.value.isDatabaseSchemaMissing)) {
            refreshAllData(silent = true)
          }
        }

        override fun onLost(network: Network) {
          val stillOnline = cm?.activeNetwork?.let {
            cm.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
          } == true
          _uiState.update { it.copy(isOffline = !stillOnline) }
        }
      }
      networkCallback = callback
      cm?.registerNetworkCallback(
        NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
        callback,
      )
    }
  }

  fun bootstrap() {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isBootstrapping = true,
          services = SampleCatalogData.defaultServices(),
          stylists = SampleCatalogData.defaultStylists(),
          workingHours = SampleCatalogData.defaultWorkingHours(),
        )
      }
      try {
        val restored = runCatching { authRepo.restoreSession() }.getOrNull()
        if (restored != null) {
          _uiState.update { it.copy(session = restored.first, profile = restored.second) }
          if (restored.second.isAdmin) startAdminInactivityWatcher()
          registerFcmTokenIfAvailable()
        }
        loadSnapshotLocked(notifyOnNew = false)
        startRealtimeIfNeeded()
        _uiState.update {
          it.copy(
            isBootstrapping = false,
            isRealtimeConnected = true,
            isDatabaseSchemaMissing = false,
          )
        }
      } catch (e: Exception) {
        val missingSchema = isMissingSchemaError(e.message)
        if (missingSchema) {
          // Keep launch smooth with no blocking error popup when Supabase tables are not created yet.
          _uiState.update {
            it.copy(
              isBootstrapping = false,
              isRealtimeConnected = false,
              isDatabaseSchemaMissing = true,
            )
          }
        } else {
          ErrorLogger.record(getApplication(), "bootstrap", e.message ?: "bootstrap failed", e)
          _uiState.update { it.copy(isBootstrapping = false, isRealtimeConnected = false) }
        }
      } finally {
        bootstrapFinished = true
      }
    }
  }

  private fun startRealtimeIfNeeded() {
    val store = supabaseStore ?: return
    store.connectRealtime { table, _ ->
      viewModelScope.launch {
        runCatching {
          when (table) {
            "slot_board" -> refreshSlotBoardOnly()
            "services", "offers", "shop_settings", "stylists", "gallery_photos", "reviews" -> {
              val settings = settingsRepo.fetchShopSettings()
              _uiState.update { it.copy(shopSettings = settings) }
              refreshCatalogOnly()
            }
            "bookings", "notifications" -> {
              refreshSlotBoardOnly()
              refreshBookingsAndAlerts()
            }
          }
        }
      }
    }
  }

  fun registerFcmTokenIfAvailable() {
    val app = getApplication<Application>()
    if (FirebaseApp.getApps(app).isEmpty()) return
    runCatching {
      FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
        if (!token.isNullOrBlank()) {
          viewModelScope.launch {
            sessionStore.saveFcmToken(token)
            if (_uiState.value.session != null) authRepo.registerPushToken("android", token)
          }
        }
      }
    }
  }

  override fun onCleared() {
    adminInactivityJob?.cancel()
    pinCountdownJob?.cancel()
    supabaseStore?.disconnectRealtime()
    runCatching { networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) } }
    super.onCleared()
  }

  // ---- LIFECYCLE: LOCK ON RETURN FROM BACKGROUND & ADMIN INACTIVITY ----

  fun onAppBackgrounded() {
    lastBackgroundAtMs = System.currentTimeMillis()
  }

  fun onAppForegrounded() {
    val bioAvail = pinManager.isBiometricAvailable()
    // Keep the app unlocked for the entire session once valid credentials/biometric succeed.
    // Only require lock again after a full app close/restart or explicit sign-out.
    if (!sessionUnlocked && pinManager.hasPinSet()) {
      val lockSecs = pinManager.remainingLockSeconds()
      _uiState.update {
        it.copy(
          hasPinSet = true,
          isPinLocked = true,
          biometricAvailable = bioAvail,
          pinRemainingAttempts = pinManager.remainingAttempts(),
          pinLockSecondsRemaining = lockSecs,
        )
      }
      if (lockSecs > 0) startPinLockCountdown()
    } else {
      _uiState.update { it.copy(biometricAvailable = bioAvail) }
    }
    checkAdminInactivityTimeout()
  }

  fun touchAdminActivity() {
    if (_uiState.value.profile?.isAdmin == true) lastAdminActivityMs = System.currentTimeMillis()
  }

  private fun startAdminInactivityWatcher() {
    lastAdminActivityMs = System.currentTimeMillis()
    adminInactivityJob?.cancel()
    adminInactivityJob = viewModelScope.launch {
      while (true) {
        delay(30_000L)
        if (checkAdminInactivityTimeout()) break
      }
    }
  }

  private fun checkAdminInactivityTimeout(): Boolean {
    val st = _uiState.value
    if (st.profile?.isAdmin == true && System.currentTimeMillis() - lastAdminActivityMs >= ADMIN_INACTIVITY_TIMEOUT_MS) {
      adminInactivityJob?.cancel()
      signOut(message = st.t("admin_inactivity_logout"))
      return true
    }
    return false
  }

  // ---- PIN & BIOMETRIC ----

  private fun startPinLockCountdown() {
    pinCountdownJob?.cancel()
    pinCountdownJob = viewModelScope.launch {
      while (true) {
        val secs = pinManager.remainingLockSeconds()
        _uiState.update { it.copy(pinLockSecondsRemaining = secs) }
        if (secs <= 0) {
          _uiState.update { it.copy(pinRemainingAttempts = pinManager.remainingAttempts(), pinError = null) }
          break
        }
        delay(1000L)
      }
    }
  }

  fun savePin(pin: String, confirmPin: String, oldPin: String = ""): Boolean {
    if (pinManager.hasPinSet()) {
      val check = pinManager.verifyPin(oldPin)
      if (check.result != PinVerifyResult.SUCCESS) {
        val msg = if (check.result == PinVerifyResult.LOCKED_OUT) {
          "Too many wrong PIN attempts. Wait ${check.lockSecondsRemaining}s."
        } else {
          "Current PIN is incorrect (${check.remainingAttempts} tries left)."
        }
        _uiState.update { it.copy(settingsError = msg) }
        if (check.lockSecondsRemaining > 0) startPinLockCountdown()
        return false
      }
    }
    if (!SalonTimeAndValidation.isValidPin(pin)) {
      _uiState.update { it.copy(settingsError = _uiState.value.t("err_invalid_pin")) }
      return false
    }
    if (pin != confirmPin) {
      _uiState.update { it.copy(settingsError = _uiState.value.t("err_pin_mismatch")) }
      return false
    }
    pinManager.setPin(pin)
    sessionUnlocked = true
    _uiState.update {
      it.copy(
        hasPinSet = true,
        isPinLocked = false,
        pinRemainingAttempts = PinAndBiometricManager.MAX_ATTEMPTS,
        pinLockSecondsRemaining = 0,
        settingsError = null,
        biometricNotice = null,
        settingsSavedNotice = true,
        snackbarMessage = _uiState.value.t("saved_label"),
      )
    }
    return true
  }

  fun removePin(oldPin: String): Boolean {
    if (pinManager.hasPinSet()) {
      val check = pinManager.verifyPin(oldPin)
      if (check.result != PinVerifyResult.SUCCESS) {
        _uiState.update { it.copy(settingsError = "Enter your current PIN to turn off App Lock.") }
        return false
      }
    }
    pinManager.clearPin()
    viewModelScope.launch { sessionStore.saveBiometricEnabled(false) }
    _uiState.update {
      it.copy(
        hasPinSet = false,
        isPinLocked = false,
        biometricEnabled = false,
        pinError = null,
        settingsSavedNotice = true,
        snackbarMessage = _uiState.value.t("saved_label"),
      )
    }
    return true
  }

  /**
   * Simple On/Off switch: does NOT prompt for a fingerprint when toggling.
   * If no fingerprint/biometric is enrolled in the phone, keeps it Off and shows a short message.
   */
  fun setBiometricPreference(enabled: Boolean) {
    val statusMsg = pinManager.biometricStatusMessage()
    val available = statusMsg == null
    _uiState.update { it.copy(biometricAvailable = available) }
    if (!enabled) {
      viewModelScope.launch { sessionStore.saveBiometricEnabled(false) }
      _uiState.update { it.copy(biometricEnabled = false, biometricNotice = null, settingsError = null) }
      return
    }
    if (!available) {
      viewModelScope.launch { sessionStore.saveBiometricEnabled(false) }
      val msg = statusMsg ?: "No fingerprint or face lock is saved on this phone."
      _uiState.update {
        it.copy(
          biometricEnabled = false,
          biometricNotice = msg,
          snackbarMessage = msg,
        )
      }
      return
    }
    if (!pinManager.hasPinSet()) {
      val msg = "Set an App PIN first so it can be used as backup."
      _uiState.update {
        it.copy(
          biometricEnabled = false,
          biometricNotice = msg,
          snackbarMessage = msg,
        )
      }
      return
    }
    viewModelScope.launch { sessionStore.saveBiometricEnabled(true) }
    _uiState.update {
      it.copy(
        biometricEnabled = true,
        biometricNotice = null,
        settingsError = null,
        snackbarMessage = "Biometric unlock turned On.",
      )
    }
  }

  fun verifyPin(pin: String) {
    viewModelScope.launch {
      val outcome = withContext(Dispatchers.Default) { pinManager.verifyPin(pin) }
      when (outcome.result) {
        PinVerifyResult.SUCCESS, PinVerifyResult.NO_PIN_SET -> {
          sessionUnlocked = true
          pinCountdownJob?.cancel()
          _uiState.update {
            it.copy(
              isPinLocked = false,
              pinError = null,
              pinRemainingAttempts = PinAndBiometricManager.MAX_ATTEMPTS,
              pinLockSecondsRemaining = 0,
            )
          }
        }
        PinVerifyResult.INVALID_PIN -> {
          _uiState.update {
            it.copy(
              pinRemainingAttempts = outcome.remainingAttempts,
              pinError = _uiState.value.t("err_wrong_pin_attempts", outcome.remainingAttempts),
            )
          }
        }
        PinVerifyResult.LOCKED_OUT -> {
          _uiState.update {
            it.copy(
              pinRemainingAttempts = 0,
              pinLockSecondsRemaining = outcome.lockSecondsRemaining,
              pinError = "Too many wrong attempts. Try again in ${outcome.lockSecondsRemaining}s.",
            )
          }
          startPinLockCountdown()
        }
      }
    }
  }

  fun unlockWithBiometric(activity: FragmentActivity) {
    if (sessionUnlocked || !_uiState.value.isPinLocked) return
    val unavailable = pinManager.biometricStatusMessage()
    if (unavailable != null) {
      _uiState.update { it.copy(biometricAvailable = false, pinError = unavailable) }
      return
    }
    val t = _uiState.value
    pinManager.promptBiometric(
      activity = activity,
      title = t.t("app_name"),
      subtitle = t.t("biometric_unlock"),
      negativeButtonText = t.t("enter_pin_title"),
      onSuccess = {
        sessionUnlocked = true
        pinCountdownJob?.cancel()
        _uiState.update {
          it.copy(
            isPinLocked = false,
            pinError = null,
            pinRemainingAttempts = PinAndBiometricManager.MAX_ATTEMPTS,
            pinLockSecondsRemaining = 0,
          )
        }
      },
      onError = { msg -> _uiState.update { it.copy(pinError = msg) } },
    )
  }

  fun forgotPin() {
    pinManager.clearPin()
    sessionUnlocked = false
    pinCountdownJob?.cancel()
    viewModelScope.launch { sessionStore.saveBiometricEnabled(false) }
    signOut(message = "PIN cleared. Please sign in again.", navigateToAuth = true)
  }

  // ---- NAVIGATION & SETTINGS PREVIEW / REVERT ----

  fun navigateTo(screen: AppScreen, openAdminLogin: Boolean = false, trustPage: String = "privacy") {
    // If leaving Settings without saving, restore old values!
    if (_uiState.value.currentScreen == AppScreen.SETTINGS && screen != AppScreen.SETTINGS) {
      discardSettingsPreview()
    }
    if (screen == AppScreen.SETTINGS) {
      val cur = _uiState.value
      savedPrefsSnapshot = PrefSnapshot(cur.themeMode, cur.accentHex, cur.notificationsEnabled, cur.language)
      isInSettingsPreview = true
    }

    _uiState.update { current ->
      if (screen == AppScreen.ADMIN && current.profile?.isAdmin != true) {
        val prev = if (current.currentScreen in listOf(
            AppScreen.HOME, AppScreen.SLOT_BOARD, AppScreen.MY_BOOKINGS, AppScreen.PROFILE
          )
        ) current.currentScreen else current.previousScreen
        return@update current.copy(
          currentScreen = AppScreen.AUTH,
          previousScreen = prev,
          authIntentAdminTab = true,
          authError = null,
        )
      }
      val prev = if (current.currentScreen in listOf(
          AppScreen.HOME, AppScreen.SLOT_BOARD, AppScreen.MY_BOOKINGS, AppScreen.PROFILE
        )
      ) current.currentScreen else current.previousScreen
      current.copy(
        currentScreen = screen,
        previousScreen = prev,
        trustPageType = if (screen == AppScreen.TRUST_INFO) trustPage else current.trustPageType,
        authIntentAdminTab = if (screen == AppScreen.AUTH) openAdminLogin else false,
        authError = null,
        bookingError = null,
        settingsError = null,
        adminError = null,
        settingsSavedNotice = false,
      )
    }
    if (screen == AppScreen.ADMIN) touchAdminActivity()
  }

  fun openAdminTab() {
    if (_uiState.value.profile?.isAdmin == true) navigateTo(AppScreen.ADMIN)
    else navigateTo(AppScreen.AUTH, openAdminLogin = true)
  }

  fun navigateBack() {
    if (_uiState.value.currentScreen == AppScreen.SETTINGS) {
      discardSettingsPreview()
    }
    _uiState.update {
      it.copy(
        currentScreen = it.previousScreen,
        authIntentAdminTab = false,
        authError = null,
        bookingError = null,
        settingsError = null,
        adminError = null,
      )
    }
  }

  fun previewSettings(
    language: AppLanguage? = null,
    themeMode: ThemeMode? = null,
    accentHex: String? = null,
    notificationsEnabled: Boolean? = null,
  ) {
    isInSettingsPreview = true
    _uiState.update {
      it.copy(
        language = language ?: it.language,
        themeMode = themeMode ?: it.themeMode,
        accentHex = accentHex ?: it.accentHex,
        notificationsEnabled = notificationsEnabled ?: it.notificationsEnabled,
        settingsDirty = true,
        settingsSavedNotice = false,
      )
    }
  }

  fun discardSettingsPreview() {
    val snap = savedPrefsSnapshot
    if (snap != null && _uiState.value.settingsDirty) {
      _uiState.update {
        it.copy(
          themeMode = snap.themeMode,
          accentHex = snap.accentHex,
          notificationsEnabled = snap.notificationsEnabled,
          language = snap.language,
          settingsDirty = false,
        )
      }
    }
    savedPrefsSnapshot = null
    isInSettingsPreview = false
  }

  fun startBooking(
    serviceId: String? = null,
    serviceIds: List<String> = emptyList(),
    slotTime: String? = null,
    date: String? = null,
    offerId: String? = null,
    selectedHairstyle: String? = null,
    hairstyleNotes: String? = null,
  ) {
    val ids = when {
      serviceIds.isNotEmpty() -> serviceIds
      !serviceId.isNullOrBlank() -> listOf(serviceId)
      else -> emptyList()
    }
    _uiState.update {
      it.copy(
        preselectedServiceId = ids.firstOrNull() ?: serviceId,
        preselectedServiceIds = ids,
        preselectedSlotTime = slotTime,
        selectedDate = date ?: it.selectedDate,
        preselectedOfferId = offerId,
        preselectedHairstyle = selectedHairstyle?.trim()?.takeIf { s -> s.isNotBlank() } ?: it.preselectedHairstyle,
        preselectedHairstyleNotes = hairstyleNotes?.trim()?.takeIf { s -> s.isNotBlank() } ?: it.preselectedHairstyleNotes,
        previousScreen = it.currentScreen,
        currentScreen = AppScreen.BOOKING,
        bookingError = null,
      )
    }
  }

  fun clearPreselectedHairstyle() {
    _uiState.update { it.copy(preselectedHairstyle = null, preselectedHairstyleNotes = null) }
  }

  fun bookAgain(booking: Booking) {
    val ids = booking.serviceIds.ifEmpty { listOfNotNull(booking.serviceId) }
    startBooking(
      serviceId = ids.firstOrNull(),
      serviceIds = ids,
      selectedHairstyle = booking.selectedHairstyle,
      hairstyleNotes = booking.hairstyleNotes,
    )
  }

  fun dismissUpdateBanner() = _uiState.update { it.copy(updateBannerDismissed = true) }
  fun clearSnackbar() = _uiState.update { it.copy(snackbarMessage = null) }
  fun showMessage(message: String) = _uiState.update { it.copy(snackbarMessage = message) }
  fun clearAuthError() = _uiState.update { it.copy(authError = null, authNotice = null) }
  fun clearBookingError() = _uiState.update { it.copy(bookingError = null) }
  fun clearSettingsError() = _uiState.update { it.copy(settingsError = null, settingsSavedNotice = false) }
  fun clearAdminError() = _uiState.update { it.copy(adminError = null) }
  fun clearPinError() = _uiState.update { it.copy(pinError = null) }
  fun updateSearchQuery(q: String) = _uiState.update { it.copy(searchQuery = q) }
  fun selectCategory(cat: String) = _uiState.update { it.copy(selectedCategory = cat) }
  fun selectDate(date: String) = _uiState.update { it.copy(selectedDate = date, bookingError = null) }

  // ---- PASSWORD RESET DEEP LINK ----

  fun handlePasswordResetDeepLink(accessToken: String, refreshToken: String = "") {
    if (accessToken.isBlank()) return
    _uiState.update {
      it.copy(
        recoveryAccessToken = accessToken,
        resetLinkError = false,
        currentScreen = AppScreen.RESET_PASSWORD,
        authError = null,
        authNotice = null,
      )
    }
  }

  fun handlePasswordResetError(errorMsg: String) {
    val clean = errorMsg.ifBlank { _uiState.value.t("reset_link_expired_msg") }
    _uiState.update {
      it.copy(
        recoveryAccessToken = null,
        resetLinkError = true,
        currentScreen = AppScreen.RESET_PASSWORD,
        authError = clean,
        authNotice = null,
      )
    }
  }

  fun sendPasswordResetEmail(email: String) {
    if (_uiState.value.isBusy) return
    val clean = email.trim()
    if (!SalonTimeAndValidation.isValidEmail(clean)) {
      _uiState.update { it.copy(authError = _uiState.value.t("err_invalid_email")) }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, authError = null, authNotice = null, resetLinkError = false) }
      try {
        authRepo.sendPasswordReset(clean, "atulsalon://reset-password")
        _uiState.update {
          it.copy(
            authNotice = _uiState.value.t("reset_link_sent_to", clean),
          )
        }
      } catch (e: Exception) {
        ErrorLogger.record(getApplication(), "reset_email", e.message ?: "reset failed", e)
        _uiState.update { it.copy(authError = e.message ?: _uiState.value.t("reset_link_send_failed")) }
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun completePasswordReset(newPassword: String, confirmPassword: String) {
    if (_uiState.value.isBusy) return
    if (!SalonTimeAndValidation.isValidPassword(newPassword)) {
      _uiState.update { it.copy(authError = _uiState.value.t("err_invalid_password")) }
      return
    }
    if (newPassword != confirmPassword) {
      _uiState.update { it.copy(authError = _uiState.value.t("err_password_mismatch")) }
      return
    }
    val token = _uiState.value.recoveryAccessToken
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, authError = null) }
      try {
        if (!token.isNullOrBlank() && supabaseClient != null) {
          supabaseClient.changePassword(token, newPassword)
        } else if (localStore != null) {
          val uid = _uiState.value.session?.userId
            ?: _uiState.value.adminCustomers.firstOrNull()?.id
            ?: throw SalonRuleException(_uiState.value.t("reset_link_expired_msg"))
          localStore.resetPasswordWithoutCurrentForRecovery(uid, newPassword)
        } else {
          throw SalonRuleException(_uiState.value.t("reset_link_expired_msg"))
        }
        _uiState.update {
          it.copy(
            recoveryAccessToken = null,
            resetLinkError = false,
            currentScreen = AppScreen.AUTH,
            authIntentAdminTab = false,
            authNotice = "Your password has been updated successfully.",
            snackbarMessage = "Your password has been updated successfully.",
          )
        }
      } catch (e: Exception) {
        ErrorLogger.record(getApplication(), "reset_password", e.message ?: "update failed", e)
        _uiState.update {
          it.copy(
            resetLinkError = true,
            authError = e.message ?: _uiState.value.t("reset_link_expired_msg"),
          )
        }
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  // ---- DATA REFRESH & ANALYTICS ----

  fun refreshAllData(silent: Boolean = false) {
    if (!silent && _uiState.value.isBusy) return
    viewModelScope.launch {
      if (!silent) _uiState.update { it.copy(isBusy = true, adminError = null, bookingError = null) }
      try {
        loadSnapshotLocked(notifyOnNew = true)
      } catch (e: Exception) {
        if (isMissingSchemaError(e.message)) {
          val notice = "Database tables are not set up yet. Run supabase/schema.sql in your Supabase SQL Editor."
          _uiState.update {
            it.copy(
              isRealtimeConnected = false,
              isDatabaseSchemaMissing = true,
              adminError = if (!silent && it.currentScreen == AppScreen.ADMIN) notice else it.adminError,
            )
          }
        } else {
          ErrorLogger.record(getApplication(), "refresh", e.message ?: "refresh failed", e)
          if (!silent) {
            val msg = e.message ?: "Unable to refresh data."
            _uiState.update {
              if (it.currentScreen == AppScreen.ADMIN) it.copy(adminError = msg)
              else it.copy(bookingError = msg)
            }
          }
        }
      } finally {
        if (!silent) _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  private fun computeAnalytics(bookings: List<Booking>): AdminAnalytics {
    val today = SalonTimeAndValidation.todayIsoDate()
    val monthPrefix = today.take(7) // YYYY-MM
    val paidOrDone = bookings.filter { it.paymentStatus == "paid" || it.status == "completed" }
    val todayCount = bookings.count { it.bookingDate == today && it.status != "cancelled" && it.status != "rejected" }
    val dailyEarnings = paidOrDone.filter { it.bookingDate == today }.sumOf { it.finalPriceInr }
    val monthlyEarnings = paidOrDone.filter { it.bookingDate.startsWith(monthPrefix) }.sumOf { it.finalPriceInr }
    val popular = bookings
      .filter { it.status !in setOf("cancelled", "rejected") }
      .flatMap { it.serviceName.split(" + ").map(String::trim) }
      .filter { it.isNotBlank() }
      .groupingBy { it }
      .eachCount()
      .entries
      .sortedByDescending { it.value }
      .take(5)
      .map { it.key to it.value }
    val repeatCustomers = bookings
      .mapNotNull { it.customerId ?: it.walkInMobile }
      .groupingBy { it }
      .eachCount()
      .count { it.value >= 2 }
    val noShows = bookings.count { it.status == "no_show" }
    return AdminAnalytics(todayCount, dailyEarnings, monthlyEarnings, popular, repeatCustomers, noShows)
  }

  private suspend fun loadSnapshotLocked(notifyOnNew: Boolean) = coroutineScope {
    val sess = _uiState.value.session
    val isAdmin = _uiState.value.profile?.isAdmin == true
    // Probe shop_settings first so a missing schema short-circuits immediately instead of hanging on 14 sequential 404s.
    val settings = settingsRepo.fetchShopSettings()
    val hoursDef = async { settingsRepo.fetchWorkingHours().ifEmpty { SampleCatalogData.defaultWorkingHours() } }
    val blocksDef = async { settingsRepo.fetchBlockedSlots() }
    val servicesDef = async { serviceRepo.fetchServices(includeInactive = isAdmin).ifEmpty { SampleCatalogData.defaultServices() } }
    val stylistsDef = async { serviceRepo.fetchStylists(includeInactive = isAdmin).ifEmpty { SampleCatalogData.defaultStylists() } }
    val offersDef = async { serviceRepo.fetchOffers(includeInactive = isAdmin) }
    val galleryDef = async { serviceRepo.fetchGalleryPhotos(includeInactive = isAdmin) }
    val reviewsDef = async { serviceRepo.fetchReviews(includeHidden = isAdmin) }
    val slotBoardDef = async { bookingRepo.fetchSlotBoard(SalonTimeAndValidation.todayIsoDate()) }
    val bookingsDef = async { if (sess != null) bookingRepo.fetchBookings(sess.userId, isAdmin) else emptyList() }
    val notifsDef = async { if (sess != null) notificationRepo.fetchNotifications(sess.userId) else emptyList() }
    val prefsDef = async { if (sess != null) serviceRepo.fetchHairstylePreferences(sess.userId) else emptyList() }
    val customersDef = async { if (sess != null && isAdmin) authRepo.fetchAllCustomers() else emptyList() }
    val paymentsDef = async { if (sess != null && isAdmin) bookingRepo.fetchPayments() else emptyList() }
    val auditLogsDef = async { if (sess != null && isAdmin) authRepo.fetchAuditLogs() else emptyList() }
    val errorLogsDef = async { if (sess != null && isAdmin) authRepo.fetchErrorLogs() else emptyList() }

    val hours = hoursDef.await()
    val blocks = blocksDef.await()
    val services = servicesDef.await()
    val stylists = stylistsDef.await()
    val offers = offersDef.await()
    val gallery = galleryDef.await()
    val reviews = reviewsDef.await()
    val slotBoard = slotBoardDef.await()
    val bookings = bookingsDef.await()
    val notifs = notifsDef.await()
    val stylePrefs = prefsDef.await()
    val customers = customersDef.await()
    val payments = paymentsDef.await()
    val auditLogs = auditLogsDef.await()
    val errorLogs = errorLogsDef.await()

    if (notifyOnNew && _uiState.value.notificationsEnabled) {
      notifs.firstOrNull { !it.isRead && it.id !in seenNotificationIds }?.let { fresh ->
        LocalNotificationHelper.showNotification(getApplication(), fresh.title, fresh.message, fresh.id.hashCode())
      }
    }
    seenNotificationIds.addAll(notifs.map { it.id })

    _uiState.update {
      it.copy(
        isDatabaseSchemaMissing = false,
        shopSettings = settings,
        workingHours = hours,
        blockedSlots = blocks,
        services = services,
        stylists = stylists,
        offers = offers,
        galleryPhotos = gallery,
        reviews = reviews,
        slotBoard = slotBoard,
        bookings = bookings,
        notifications = notifs,
        hairstylePreferences = stylePrefs,
        adminCustomers = customers,
        adminPayments = payments,
        adminAuditLogs = auditLogs,
        adminErrorLogs = errorLogs,
        adminAnalytics = computeAnalytics(bookings),
      )
    }
  }

  private suspend fun refreshSlotBoardOnly() {
    _uiState.update { it.copy(slotBoard = bookingRepo.fetchSlotBoard(SalonTimeAndValidation.todayIsoDate())) }
  }

  private suspend fun refreshCatalogOnly() {
    val isAdmin = _uiState.value.profile?.isAdmin == true
    val s = serviceRepo.fetchServices(includeInactive = isAdmin).ifEmpty { SampleCatalogData.defaultServices() }
    val st = serviceRepo.fetchStylists(includeInactive = isAdmin).ifEmpty { SampleCatalogData.defaultStylists() }
    val o = serviceRepo.fetchOffers(includeInactive = isAdmin)
    val g = serviceRepo.fetchGalleryPhotos(includeInactive = isAdmin)
    val r = serviceRepo.fetchReviews(includeHidden = isAdmin)
    _uiState.update { it.copy(services = s, stylists = st, offers = o, galleryPhotos = g, reviews = r) }
  }

  private suspend fun refreshBookingsAndAlerts() {
    val sess = _uiState.value.session ?: return
    val isAdmin = _uiState.value.profile?.isAdmin == true
    val list = bookingRepo.fetchBookings(sess.userId, isAdmin)
    val notifs = notificationRepo.fetchNotifications(sess.userId)
    val customers = if (isAdmin) authRepo.fetchAllCustomers() else emptyList()
    val payments = if (isAdmin) bookingRepo.fetchPayments() else emptyList()
    val logs = if (isAdmin) authRepo.fetchAuditLogs() else emptyList()
    val errors = if (isAdmin) authRepo.fetchErrorLogs() else emptyList()
    _uiState.update {
      it.copy(
        bookings = list,
        notifications = notifs,
        adminCustomers = customers,
        adminPayments = payments,
        adminAuditLogs = logs,
        adminErrorLogs = errors,
        adminAnalytics = computeAnalytics(list),
      )
    }
  }

  // ---- AUTH ACTIONS (NO OTP) ----

  fun signIn(mobileOrUsername: String, password: String, isAdminLogin: Boolean = false) {
    if (_uiState.value.isBusy) return
    val cleanId = mobileOrUsername.trim()
    if (cleanId.isBlank()) {
      _uiState.update { it.copy(authError = if (isAdminLogin) "Enter admin username." else "Enter your mobile number.") }
      return
    }
    if (!SalonTimeAndValidation.isValidPassword(password)) {
      _uiState.update { it.copy(authError = "Password must be at least 8 characters.") }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, authError = null, authNotice = null) }
      try {
        val (session, profile) = authRepo.signIn(cleanId, password, isAdminLogin)
        sessionUnlocked = true
        seenNotificationIds.clear()
        _uiState.update {
          it.copy(
            session = session,
            profile = profile,
            isPinLocked = false,
            authIntentAdminTab = false,
          )
        }
        sessionStore.loadFcmToken()?.let { fcm -> authRepo.registerPushToken("android", fcm) }
        registerFcmTokenIfAvailable()
        loadSnapshotLocked(notifyOnNew = false)
        startRealtimeIfNeeded()
        if (profile.isAdmin) {
          startAdminInactivityWatcher()
          _uiState.update { it.copy(snackbarMessage = "Admin signed in.") }
          navigateTo(AppScreen.ADMIN)
        } else {
          _uiState.update { it.copy(snackbarMessage = _uiState.value.t("signed_in_msg")) }
          navigateTo(AppScreen.HOME)
        }
      } catch (e: Exception) {
        val msg = e.message.orEmpty()
        val isExpectedAuthRejection = isMissingSchemaError(msg) ||
          e is SalonRuleException ||
          msg.contains("Incorrect", ignoreCase = true) ||
          msg.contains("Invalid login credentials", ignoreCase = true) ||
          msg.contains("Email not confirmed", ignoreCase = true) ||
          msg.contains("not confirmed", ignoreCase = true) ||
          msg.contains("No account found", ignoreCase = true) ||
          msg.contains("account not found", ignoreCase = true) ||
          msg.contains("disabled", ignoreCase = true) ||
          msg.contains("role is not assigned", ignoreCase = true) ||
          msg.contains("not linked to a Supabase Auth user", ignoreCase = true) ||
          msg.contains("Too many", ignoreCase = true) ||
          msg.contains("Network error", ignoreCase = true) ||
          msg.contains("session has expired", ignoreCase = true)
        if (!isExpectedAuthRejection) {
          ErrorLogger.record(getApplication(), "sign_in", msg.ifBlank { "login failed" }, e)
        }
        val displayMsg = when {
          e is SalonRuleException && msg.isNotBlank() -> msg
          msg.contains("Invalid login credentials", ignoreCase = true) ->
            if (isAdminLogin) "Incorrect admin password or email mismatch. Please verify your admin credentials."
            else "Incorrect password or account credentials. Please try again."
          msg.contains("email not confirmed", ignoreCase = true) ->
            "Email address is not confirmed yet. Confirm it in Supabase Authentication → Users."
          msg.contains("timeout", ignoreCase = true) || msg.contains("unable to resolve host", ignoreCase = true) || msg.contains("failed to connect", ignoreCase = true) ->
            "Network error. Please check your internet connection and try again."
          else -> msg.ifBlank { "Unable to sign in. Please try again." }
        }
        _uiState.update { it.copy(authError = displayMsg) }
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun signUp(fullName: String, mobile: String, email: String, password: String) {
    if (_uiState.value.isBusy) return
    if (!_uiState.value.shopSettings.registrationEnabled) {
      _uiState.update { it.copy(authError = "New customer registrations are temporarily paused by the salon administrator.") }
      return
    }
    val cleanMobile = SalonTimeAndValidation.normalizeIndianMobile(mobile)
    when {
      !SalonTimeAndValidation.isValidName(fullName) ->
        return _uiState.update { it.copy(authError = _uiState.value.t("err_invalid_name")) }
      !SalonTimeAndValidation.isValidIndianMobile(cleanMobile) ->
        return _uiState.update { it.copy(authError = _uiState.value.t("err_invalid_mobile")) }
      !SalonTimeAndValidation.isValidEmail(email) ->
        return _uiState.update { it.copy(authError = _uiState.value.t("err_invalid_email")) }
      !SalonTimeAndValidation.isValidPassword(password) ->
        return _uiState.update { it.copy(authError = _uiState.value.t("err_invalid_password")) }
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, authError = null, authNotice = null) }
      try {
        val (session, profile) = authRepo.signUp(fullName.trim(), cleanMobile, email.trim(), password)
        sessionUnlocked = true
        seenNotificationIds.clear()
        _uiState.update {
          it.copy(
            session = session,
            profile = profile,
            isPinLocked = false,
            snackbarMessage = "Account created!",
          )
        }
        sessionStore.loadFcmToken()?.let { fcm -> authRepo.registerPushToken("android", fcm) }
        registerFcmTokenIfAvailable()
        loadSnapshotLocked(notifyOnNew = false)
        startRealtimeIfNeeded()
        navigateTo(AppScreen.HOME)
      } catch (e: Exception) {
        ErrorLogger.record(getApplication(), "sign_up", e.message ?: "signup failed", e)
        _uiState.update { it.copy(authError = e.message ?: "Unable to create account.") }
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun signOut(message: String = "Signed out.", navigateToAuth: Boolean = false) {
    viewModelScope.launch {
      adminInactivityJob?.cancel()
      sessionUnlocked = false
      authRepo.signOut()
      seenNotificationIds.clear()
      _uiState.update {
        it.copy(
          session = null,
          profile = null,
          bookings = emptyList(),
          notifications = emptyList(),
          adminCustomers = emptyList(),
          adminPayments = emptyList(),
          adminAuditLogs = emptyList(),
          adminErrorLogs = emptyList(),
          adminAnalytics = AdminAnalytics(),
          currentScreen = if (navigateToAuth) AppScreen.AUTH else AppScreen.HOME,
          snackbarMessage = message,
        )
      }
      refreshCatalogOnly()
      startRealtimeIfNeeded()
    }
  }

  // ---- BOOKINGS & REVIEWS ----

  fun createBooking(
    serviceIds: List<String>,
    stylistId: String?,
    stylistName: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    customerNote: String?,
    offerId: String?,
    selectedHairstyle: String? = null,
    hairstyleNotes: String? = null,
    onSuccess: (Booking) -> Unit,
  ) {
    if (_uiState.value.isBusy) return
    val profile = _uiState.value.profile
    if (profile == null) {
      _uiState.update { it.copy(snackbarMessage = "Please sign in to confirm your booking.", currentScreen = AppScreen.AUTH) }
      return
    }
    if (serviceIds.isEmpty()) {
      _uiState.update { it.copy(bookingError = "Please select at least one service.") }
      return
    }
    if (profile.isBlocked) {
      _uiState.update { it.copy(bookingError = _uiState.value.t("err_account_blocked")) }
      return
    }
    val s = _uiState.value.shopSettings
    val totalDuration = serviceIds.mapNotNull { id -> _uiState.value.services.firstOrNull { it.id == id }?.durationMinutes }.sum().coerceAtLeast(15)
    if (SalonTimeAndValidation.isInLunchBreak(startTime, totalDuration, s.lunchBreakEnabled, s.lunchBreakStart, s.lunchBreakEnd)) {
      _uiState.update { it.copy(bookingError = SalonTimeAndValidation.lunchBreakMessage(s.lunchBreakStart, s.lunchBreakEnd)) }
      return
    }
    if (paymentMethod == "cash" && !s.cashEnabled) {
      _uiState.update { it.copy(bookingError = "Cash payment is currently disabled. Please pay via UPI.") }
      return
    }
    if (paymentMethod == "upi" && !s.upiEnabled) {
      _uiState.update { it.copy(bookingError = "UPI payment is currently disabled. Please choose Cash at Salon.") }
      return
    }
    if (paymentMethod == "upi" && !SalonTimeAndValidation.isValidUtr(utrReference.orEmpty())) {
      _uiState.update { it.copy(bookingError = _uiState.value.t("err_invalid_utr")) }
      return
    }
    launchScopedAction(
      target = ErrorTarget.BOOKING,
      successMessage = if (paymentMethod == "upi") "Booking submitted! Payment verification pending." else "Booking request received!",
    ) {
      val created = bookingRepo.createBooking(
        customer = profile,
        serviceId = serviceIds.first(),
        bookingDate = bookingDate,
        startTime = startTime,
        paymentMethod = paymentMethod,
        utrReference = utrReference?.trim(),
        customerNote = customerNote?.trim(),
        offerId = offerId,
        serviceIds = serviceIds,
        stylistId = stylistId,
        stylistName = stylistName,
        selectedHairstyle = selectedHairstyle ?: _uiState.value.preselectedHairstyle,
        hairstyleNotes = hairstyleNotes ?: _uiState.value.preselectedHairstyleNotes,
      )
      _uiState.update { it.copy(preselectedHairstyle = null, preselectedHairstyleNotes = null) }
      refreshSlotBoardOnly()
      refreshBookingsAndAlerts()
      onSuccess(created)
      navigateTo(AppScreen.MY_BOOKINGS)
    }
  }

  fun saveHairstyleFavorite(
    faceShape: String,
    selectedHairstyle: String,
    recommendedServiceId: String?,
    notes: String,
  ) {
    val profile = _uiState.value.profile
    if (profile == null) {
      _uiState.update { it.copy(snackbarMessage = _uiState.value.t("ai_signin_save_favorite")) }
      return
    }
    viewModelScope.launch {
      runCatching {
        val saved = serviceRepo.saveHairstylePreference(
          customerId = profile.id,
          faceShape = faceShape,
          selectedHairstyle = selectedHairstyle,
          recommendedServiceId = recommendedServiceId,
          notes = notes,
        )
        _uiState.update {
          it.copy(
            hairstylePreferences = listOf(saved) + it.hairstylePreferences,
            snackbarMessage = _uiState.value.t("ai_favorite_saved"),
          )
        }
      }.onFailure { e ->
        _uiState.update { it.copy(snackbarMessage = e.message ?: "Unable to save hairstyle preference.") }
      }
    }
  }

  fun cancelBooking(bookingId: String) {
    if (_uiState.value.isBusy) return
    val sess = _uiState.value.session ?: return
    launchScopedAction(ErrorTarget.BOOKING, "Booking cancelled.") {
      bookingRepo.cancelBooking(sess.userId, bookingId)
      refreshSlotBoardOnly()
      refreshBookingsAndAlerts()
    }
  }

  fun requestReschedule(bookingId: String, newDate: String, newTime: String) {
    if (_uiState.value.isBusy) return
    val sess = _uiState.value.session ?: return
    val s = _uiState.value.shopSettings
    val existing = _uiState.value.bookings.firstOrNull { it.id == bookingId }
    val duration = existing?.durationMinutes ?: 30
    if (SalonTimeAndValidation.isInLunchBreak(newTime, duration, s.lunchBreakEnabled, s.lunchBreakStart, s.lunchBreakEnd)) {
      _uiState.update { it.copy(bookingError = SalonTimeAndValidation.lunchBreakMessage(s.lunchBreakStart, s.lunchBreakEnd)) }
      return
    }
    launchScopedAction(ErrorTarget.BOOKING, "Reschedule request sent to Atul Salon.") {
      bookingRepo.requestReschedule(sess.userId, bookingId, newDate, newTime)
      refreshBookingsAndAlerts()
    }
  }

  fun submitReview(
    bookingId: String,
    rating: Int,
    comment: String,
    serviceId: String? = null,
    serviceName: String = "",
    stylistName: String = "",
    serviceExperience: String = "",
    stylistRating: Int? = null,
    suggestions: String = "",
  ) {
    val profile = _uiState.value.profile ?: return
    launchScopedAction(ErrorTarget.BOOKING, _uiState.value.t("review_submitted_pending_msg")) {
      serviceRepo.submitReview(
        bookingId = bookingId,
        customerId = profile.id,
        customerName = profile.fullName,
        rating = rating,
        comment = comment,
        serviceId = serviceId,
        serviceName = serviceName,
        stylistName = stylistName,
        serviceExperience = serviceExperience,
        stylistRating = stylistRating,
        suggestions = suggestions,
      )
      refreshCatalogOnly()
      refreshBookingsAndAlerts()
    }
  }

  // ---- NOTIFICATIONS ----

  fun markNotificationRead(id: String) {
    val sess = _uiState.value.session ?: return
    viewModelScope.launch {
      runCatching {
        notificationRepo.markRead(id)
        _uiState.update { it.copy(notifications = notificationRepo.fetchNotifications(sess.userId)) }
      }
    }
  }

  fun markAllNotificationsRead() {
    val sess = _uiState.value.session ?: return
    viewModelScope.launch {
      runCatching {
        notificationRepo.markAllRead(sess.userId)
        _uiState.update {
          it.copy(
            notifications = notificationRepo.fetchNotifications(sess.userId),
            snackbarMessage = "All notifications marked read.",
          )
        }
      }
    }
  }

  // ---- SETTINGS (INSTANT PREVIEW + SAVE / REVERT) ----

  fun saveSettings(
    language: AppLanguage,
    themeMode: ThemeMode,
    accentHex: String,
    notificationsEnabled: Boolean,
    fullName: String,
    mobile: String,
    email: String? = null,
  ) {
    if (_uiState.value.isBusy) return
    val sess = _uiState.value.session
    val normMobile = SalonTimeAndValidation.normalizeIndianMobile(mobile)
    val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    if (sess != null) {
      if (!SalonTimeAndValidation.isValidName(fullName)) {
        _uiState.update { it.copy(settingsError = _uiState.value.t("err_invalid_name")) }
        return
      }
      if (!SalonTimeAndValidation.isValidIndianMobile(normMobile)) {
        _uiState.update { it.copy(settingsError = _uiState.value.t("err_invalid_mobile")) }
        return
      }
      if (cleanEmail != null && !SalonTimeAndValidation.isValidEmail(cleanEmail)) {
        _uiState.update { it.copy(settingsError = _uiState.value.t("err_invalid_email")) }
        return
      }
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, settingsError = null, settingsSavedNotice = false) }
      try {
        sessionStore.saveLanguage(language)
        sessionStore.saveThemeMode(themeMode)
        sessionStore.saveAccentHex(accentHex)
        sessionStore.saveNotificationsEnabled(notificationsEnabled)

        var updatedProfile = _uiState.value.profile
        if (sess != null) {
          updatedProfile = authRepo.updateProfile(
            userId = sess.userId,
            fullName = fullName.trim(),
            mobile = normMobile,
            themeMode = themeMode.key,
            accentColor = accentHex,
            notificationsEnabled = notificationsEnabled,
            preferredLanguage = language.code,
            email = cleanEmail,
          )
        }
        savedPrefsSnapshot = PrefSnapshot(themeMode, accentHex, notificationsEnabled, language)
        _uiState.update {
          it.copy(
            language = language,
            themeMode = themeMode,
            accentHex = accentHex,
            notificationsEnabled = notificationsEnabled,
            profile = updatedProfile,
            settingsDirty = false,
            settingsSavedNotice = true,
            snackbarMessage = _uiState.value.t("saved_label"),
          )
        }
      } catch (e: Exception) {
        ErrorLogger.record(getApplication(), "save_settings", e.message ?: "save failed", e)
        _uiState.update { it.copy(settingsError = e.message ?: "Unable to save settings.") }
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun updateCustomerEmail(newEmail: String) {
    if (_uiState.value.isBusy) return
    val sess = _uiState.value.session ?: return
    val cleanEmail = newEmail.trim().lowercase()
    if (!SalonTimeAndValidation.isValidEmail(cleanEmail)) {
      _uiState.update { it.copy(settingsError = _uiState.value.t("err_invalid_email")) }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, settingsError = null, pendingEmailConfirmation = null) }
      try {
        val result = authRepo.updateEmail(sess.userId, cleanEmail)
        _uiState.update {
          it.copy(
            profile = result.profile,
            pendingEmailConfirmation = result.pendingConfirmationEmail,
            snackbarMessage = if (result.pendingConfirmationEmail != null) {
              _uiState.value.t("email_confirmation_pending_msg", result.pendingConfirmationEmail)
            } else {
              _uiState.value.t("email_updated_success_msg")
            },
          )
        }
      } catch (e: Exception) {
        ErrorLogger.record(getApplication(), "update_email", e.message ?: "email update failed", e)
        _uiState.update { it.copy(settingsError = e.message ?: "Unable to update email address.") }
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun changePassword(currentPassword: String, newPassword: String) {
    if (_uiState.value.isBusy) return
    val sess = _uiState.value.session ?: return
    if (currentPassword.isBlank()) {
      _uiState.update { it.copy(settingsError = _uiState.value.t("err_current_password_required")) }
      return
    }
    if (!SalonTimeAndValidation.isValidPassword(newPassword)) {
      _uiState.update { it.copy(settingsError = _uiState.value.t("err_invalid_password")) }
      return
    }
    val successMsg = "Your password has been updated successfully."
    val onTarget = if (_uiState.value.currentScreen == AppScreen.ADMIN) ErrorTarget.ADMIN else ErrorTarget.SETTINGS
    launchScopedAction(onTarget, successMsg) {
      authRepo.changePassword(sess.userId, currentPassword, newPassword)
    }
  }

  fun deleteAccount() {
    if (_uiState.value.isBusy) return
    val sess = _uiState.value.session ?: return
    launchScopedAction(ErrorTarget.SETTINGS, "Account deleted.") {
      authRepo.deleteAccount(sess.userId)
      pinManager.clearPin()
      sessionUnlocked = false
      sessionStore.saveBiometricEnabled(false)
      seenNotificationIds.clear()
      adminInactivityJob?.cancel()
      _uiState.update {
        it.copy(
          hasPinSet = false,
          isPinLocked = false,
          biometricEnabled = false,
          session = null,
          profile = null,
          bookings = emptyList(),
          notifications = emptyList(),
          adminCustomers = emptyList(),
          adminPayments = emptyList(),
          adminAuditLogs = emptyList(),
          adminErrorLogs = emptyList(),
          currentScreen = AppScreen.HOME,
        )
      }
      refreshCatalogOnly()
    }
  }

  // ---- ADMIN ACTIONS ----

  private fun requireAdmin(): Boolean {
    if (_uiState.value.profile?.isAdmin != true) {
      _uiState.update { it.copy(adminError = "Admin session required.") }
      return false
    }
    touchAdminActivity()
    return true
  }

  fun adminUpdateBooking(
    bookingId: String,
    newStatus: String,
    reason: String? = null,
    newDate: String? = null,
    newTime: String? = null,
  ) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    if (newStatus == "reschedule" && !newTime.isNullOrBlank()) {
      val s = _uiState.value.shopSettings
      val duration = _uiState.value.bookings.firstOrNull { it.id == bookingId }?.durationMinutes ?: 30
      if (SalonTimeAndValidation.isInLunchBreak(newTime, duration, s.lunchBreakEnabled, s.lunchBreakStart, s.lunchBreakEnd)) {
        _uiState.update { it.copy(adminError = SalonTimeAndValidation.lunchBreakMessage(s.lunchBreakStart, s.lunchBreakEnd)) }
        return
      }
    }
    launchScopedAction(ErrorTarget.ADMIN, "Booking updated.") {
      bookingRepo.adminUpdateBooking(bookingId, newStatus, reason, newDate, newTime)
      refreshSlotBoardOnly()
      refreshBookingsAndAlerts()
    }
  }

  fun adminVerifyPayment(bookingId: String, status: String) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Payment marked as $status.") {
      bookingRepo.adminVerifyPayment(bookingId, status)
      refreshBookingsAndAlerts()
    }
  }

  fun adminAddWalkIn(
    name: String,
    mobile: String,
    serviceId: String,
    date: String,
    time: String,
    paymentMethod: String,
    markPaid: Boolean,
  ) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    val s = _uiState.value.shopSettings
    val duration = _uiState.value.services.firstOrNull { it.id == serviceId }?.durationMinutes ?: 30
    if (SalonTimeAndValidation.isInLunchBreak(time, duration, s.lunchBreakEnabled, s.lunchBreakStart, s.lunchBreakEnd)) {
      _uiState.update { it.copy(adminError = SalonTimeAndValidation.lunchBreakMessage(s.lunchBreakStart, s.lunchBreakEnd)) }
      return
    }
    launchScopedAction(ErrorTarget.ADMIN, "Walk-in booking added.") {
      bookingRepo.createWalkIn(name, mobile, serviceId, date, time, paymentMethod, markPaid)
      refreshSlotBoardOnly()
      refreshBookingsAndAlerts()
    }
  }

  fun adminSaveService(service: SalonService, isNew: Boolean) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, if (isNew) "Service added." else "Service updated.") {
      val list = serviceRepo.upsertService(service, isNew)
      _uiState.update { it.copy(services = list, adminAuditLogs = authRepo.fetchAuditLogs()) }
    }
  }

  fun adminDeleteService(serviceId: String) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Service deleted.") {
      val list = serviceRepo.deleteService(serviceId)
      _uiState.update { it.copy(services = list, adminAuditLogs = authRepo.fetchAuditLogs()) }
    }
  }

  fun adminSaveStylist(stylist: Stylist, isNew: Boolean) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Stylist saved.") {
      val list = serviceRepo.upsertStylist(stylist, isNew)
      _uiState.update { it.copy(stylists = list) }
    }
  }

  fun adminDeleteStylist(id: String) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Stylist deleted.") {
      _uiState.update { it.copy(stylists = serviceRepo.deleteStylist(id)) }
    }
  }

  fun adminSaveGalleryPhoto(photo: GalleryPhoto, isNew: Boolean) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Gallery photo saved.") {
      _uiState.update { it.copy(galleryPhotos = serviceRepo.upsertGalleryPhoto(photo, isNew)) }
    }
  }

  fun adminDeleteGalleryPhoto(id: String) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Gallery photo removed.") {
      _uiState.update { it.copy(galleryPhotos = serviceRepo.deleteGalleryPhoto(id)) }
    }
  }

  fun adminModerateReview(
    id: String,
    approvalStatus: String,
    isVisible: Boolean? = null,
    moderationNote: String? = null,
  ) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    val label = when (approvalStatus.lowercase()) {
      "approved" -> _uiState.value.t("review_approved_msg")
      "rejected" -> _uiState.value.t("review_rejected_msg")
      else -> _uiState.value.t("review_updated_msg")
    }
    launchScopedAction(ErrorTarget.ADMIN, label) {
      val list = serviceRepo.moderateReview(id, approvalStatus, isVisible, moderationNote)
      _uiState.update { it.copy(reviews = list, adminAuditLogs = authRepo.fetchAuditLogs()) }
    }
  }

  fun adminDeleteReview(id: String) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Review deleted.") {
      _uiState.update { it.copy(reviews = serviceRepo.deleteReview(id)) }
    }
  }

  fun adminToggleReviewVisibility(id: String, visible: Boolean) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, if (visible) "Review shown." else "Review hidden.") {
      _uiState.update { it.copy(reviews = serviceRepo.toggleReviewVisibility(id, visible)) }
    }
  }

  fun adminSaveOffer(offer: SalonOffer, isNew: Boolean) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, if (isNew) "Offer added." else "Offer updated.") {
      val list = serviceRepo.upsertOffer(offer, isNew)
      _uiState.update { it.copy(offers = list, adminAuditLogs = authRepo.fetchAuditLogs()) }
    }
  }

  fun adminDeleteOffer(offerId: String) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Offer deleted.") {
      val list = serviceRepo.deleteOffer(offerId)
      _uiState.update { it.copy(offers = list, adminAuditLogs = authRepo.fetchAuditLogs()) }
    }
  }

  fun adminSaveShopSettings(settings: ShopSettings) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    if (settings.shopName.isBlank()) {
      _uiState.update { it.copy(adminError = "Salon name cannot be empty.") }
      return
    }
    if (!settings.cashEnabled && !settings.upiEnabled) {
      _uiState.update { it.copy(adminError = "Enable at least one payment method (Cash or UPI).") }
      return
    }
    if (settings.upiEnabled && !SalonTimeAndValidation.isValidUpiId(settings.upiId)) {
      _uiState.update { it.copy(adminError = "Please enter a valid UPI ID (e.g., name@oksbi).") }
      return
    }
    if (settings.lunchBreakEnabled) {
      val sMin = SalonTimeAndValidation.timeToMinutes(settings.lunchBreakStart)
      val eMin = SalonTimeAndValidation.timeToMinutes(settings.lunchBreakEnd)
      if (eMin <= sMin) {
        _uiState.update { it.copy(adminError = "Lunch break end time must be after start time.") }
        return
      }
    }
    if (settings.maxAdvanceDays !in 1..365) {
      _uiState.update { it.copy(adminError = "Advance booking days must be between 1 and 365.") }
      return
    }
    if (settings.rescheduleWindowHours !in 0..168 || settings.cancellationWindowHours !in 0..168) {
      _uiState.update { it.copy(adminError = "Cancellation and reschedule windows must be between 0 and 168 hours.") }
      return
    }
    launchScopedAction(ErrorTarget.ADMIN, "Shop settings saved.") {
      settingsRepo.saveShopSettings(settings)
      _uiState.update { it.copy(shopSettings = settings, adminAuditLogs = authRepo.fetchAuditLogs()) }
    }
  }

  fun adminSaveWorkingHour(hour: WorkingHour) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "${hour.dayName} hours updated.") {
      settingsRepo.saveWorkingHour(hour)
      _uiState.update {
        it.copy(
          workingHours = settingsRepo.fetchWorkingHours(),
          adminAuditLogs = authRepo.fetchAuditLogs(),
        )
      }
    }
  }

  fun adminAddBlock(block: BlockedSlot) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Date/time blocked.") {
      settingsRepo.addBlockedSlot(block)
      _uiState.update {
        it.copy(
          blockedSlots = settingsRepo.fetchBlockedSlots(),
          adminAuditLogs = authRepo.fetchAuditLogs(),
        )
      }
    }
  }

  fun adminDeleteBlock(id: String) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, "Block removed.") {
      settingsRepo.deleteBlockedSlot(id)
      _uiState.update {
        it.copy(
          blockedSlots = settingsRepo.fetchBlockedSlots(),
          adminAuditLogs = authRepo.fetchAuditLogs(),
        )
      }
    }
  }

  fun adminToggleUserBlock(userId: String, blocked: Boolean, reason: String?) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    launchScopedAction(ErrorTarget.ADMIN, if (blocked) "Customer blocked." else "Customer unblocked.") {
      authRepo.toggleUserBlock(userId, blocked, reason)
      _uiState.update {
        it.copy(
          adminCustomers = authRepo.fetchAllCustomers(),
          adminAuditLogs = authRepo.fetchAuditLogs(),
        )
      }
    }
  }

  fun adminSetUserRole(userId: String, role: String) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    val label = if (role == "admin") "User promoted to admin." else "Admin access removed."
    launchScopedAction(ErrorTarget.ADMIN, label) {
      authRepo.setUserRole(userId, role)
      _uiState.update {
        it.copy(
          adminCustomers = authRepo.fetchAllCustomers(),
          adminAuditLogs = authRepo.fetchAuditLogs(),
        )
      }
    }
  }

  fun adminCreateAdmin(
    fullName: String,
    mobile: String,
    email: String,
    password: String,
    onSuccess: () -> Unit = {},
  ) {
    if (!requireAdmin() || _uiState.value.isBusy) return
    val cleanMobile = SalonTimeAndValidation.normalizeIndianMobile(mobile)
    if (!SalonTimeAndValidation.isValidName(fullName)) {
      _uiState.update { it.copy(adminError = "Please enter a valid full name.") }
      return
    }
    if (!SalonTimeAndValidation.isValidIndianMobile(cleanMobile)) {
      _uiState.update { it.copy(adminError = "Please enter a valid 10-digit Indian mobile number.") }
      return
    }
    if (!SalonTimeAndValidation.isValidEmail(email.trim())) {
      _uiState.update { it.copy(adminError = "Please enter a valid email address.") }
      return
    }
    if (!SalonTimeAndValidation.isValidPassword(password)) {
      _uiState.update { it.copy(adminError = "Password must be at least 8 characters.") }
      return
    }
    launchScopedAction(ErrorTarget.ADMIN, "Admin account created.") {
      authRepo.createAdminAccount(fullName.trim(), cleanMobile, email.trim().lowercase(), password)
      _uiState.update {
        it.copy(
          adminCustomers = authRepo.fetchAllCustomers(),
          adminAuditLogs = authRepo.fetchAuditLogs(),
        )
      }
      onSuccess()
    }
  }

  fun buildExportCsv(): String {
    val sb = StringBuilder("Code,Date,Start,End,Customer,Mobile,Services,Stylist,Amount,Status,PaymentMethod,PaymentStatus\n")
    _uiState.value.bookings.forEach { b ->
      sb.append(
        listOf(
          b.bookingCode, b.bookingDate, b.startTime, b.endTime,
          b.walkInName.orEmpty(), b.walkInMobile.orEmpty(),
          b.serviceName, b.stylistName, b.finalPriceInr.toString(),
          b.status, b.paymentMethod, b.paymentStatus,
        ).joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" },
      ).append("\n")
    }
    return sb.toString()
  }

  private enum class ErrorTarget { AUTH, BOOKING, SETTINGS, ADMIN }

  private fun launchScopedAction(
    target: ErrorTarget,
    successMessage: String,
    block: suspend () -> Unit,
  ) {
    viewModelScope.launch {
      _uiState.update {
        when (target) {
          ErrorTarget.AUTH -> it.copy(isBusy = true, authError = null)
          ErrorTarget.BOOKING -> it.copy(isBusy = true, bookingError = null)
          ErrorTarget.SETTINGS -> it.copy(isBusy = true, settingsError = null)
          ErrorTarget.ADMIN -> it.copy(isBusy = true, adminError = null)
        }
      }
      try {
        block()
        _uiState.update { it.copy(snackbarMessage = successMessage) }
      } catch (e: SalonRuleException) {
        setScopedError(target, e.message ?: "Action cannot be completed.")
      } catch (e: Exception) {
        val raw = e.message.orEmpty()
        ErrorLogger.record(getApplication(), target.name, raw.ifBlank { "error" }, e)
        val displayMsg = if (target == ErrorTarget.BOOKING && (
            raw.contains("gen_random_bytes", ignoreCase = true) ||
            raw.contains("42883", ignoreCase = true) ||
            raw.contains("does not exist", ignoreCase = true) ||
            raw.contains("PGRST", ignoreCase = true) ||
            raw.contains("postgres", ignoreCase = true) ||
            raw.contains("exclusion_violation", ignoreCase = true) ||
            raw.contains("duplicate key", ignoreCase = true)
          )) {
          if (raw.contains("exclusion_violation", ignoreCase = true)) {
            "This appointment slot has already been booked. Please pick another available slot."
          } else {
            "Unable to complete your booking. Please try again."
          }
        } else {
          raw.ifBlank { "Something went wrong." }
        }
        setScopedError(target, displayMsg)
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  private fun setScopedError(target: ErrorTarget, message: String) {
    _uiState.update {
      when (target) {
        ErrorTarget.AUTH -> it.copy(authError = message)
        ErrorTarget.BOOKING -> it.copy(bookingError = message)
        ErrorTarget.SETTINGS -> it.copy(settingsError = message)
        ErrorTarget.ADMIN -> it.copy(adminError = message)
      }
    }
  }
}
