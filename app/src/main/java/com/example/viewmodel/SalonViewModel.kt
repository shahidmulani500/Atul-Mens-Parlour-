package com.example.viewmodel

import android.app.Application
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
import com.example.data.SupabaseConfig
import com.example.model.AccentPreset
import com.example.model.AppNotification
import com.example.model.AuthSession
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.PaymentRecord
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.SlotBoardEntry
import com.example.model.ThemeMode
import com.example.model.UserProfile
import com.example.model.WorkingHour
import com.example.util.SalonTimeAndValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
  HOME,
  SLOT_BOARD,
  BOOKING,
  MY_BOOKINGS,
  PROFILE,
  NOTIFICATIONS,
  SETTINGS,
  AUTH,
  ADMIN,
}

data class SalonUiState(
  val isLocalMode: Boolean = true,
  val isSupabaseConfigured: Boolean = SupabaseConfig.isConfigured,
  val isBootstrapping: Boolean = true,
  val isBusy: Boolean = false,
  val currentScreen: AppScreen = AppScreen.HOME,
  val previousScreen: AppScreen = AppScreen.HOME,

  // Preferences
  val themeMode: ThemeMode = ThemeMode.LIGHT,
  val accentHex: String = AccentPreset.DEFAULT_HEX,
  val notificationsEnabled: Boolean = true,

  // Auth
  val session: AuthSession? = null,
  val profile: UserProfile? = null,
  val authNotice: String? = null,

  // Public / Shop Data
  val shopSettings: ShopSettings = SampleCatalogData.defaultShopSettings(),
  val workingHours: List<WorkingHour> = SampleCatalogData.defaultWorkingHours(),
  val blockedSlots: List<BlockedSlot> = emptyList(),
  val services: List<SalonService> = emptyList(),
  val offers: List<SalonOffer> = emptyList(),
  val slotBoard: List<SlotBoardEntry> = emptyList(),

  // User Data
  val bookings: List<Booking> = emptyList(),
  val notifications: List<AppNotification> = emptyList(),

  // Admin Data
  val adminCustomers: List<UserProfile> = emptyList(),
  val adminPayments: List<PaymentRecord> = emptyList(),

  // Home filters
  val searchQuery: String = "",
  val selectedCategory: String = "All",

  // Slot board & booking pre-selection
  val selectedDate: String = SalonTimeAndValidation.todayIsoDate(),
  val preselectedServiceId: String? = null,
  val preselectedSlotTime: String? = null,
  val preselectedOfferId: String? = null,

  // Feedback
  val snackbarMessage: String? = null,
  val errorMessage: String? = null,
  val isRealtimeConnected: Boolean = true,
) {
  val unreadNotificationsCount: Int
    get() = notifications.count { !it.isRead }
}

/**
 * ViewModel consuming repository interfaces ([AuthRepository], [ServiceRepository],
 * [BookingRepository], [NotificationRepository], [SettingsRepository]).
 * Currently backed by instant offline-first [LocalSalonStore]; Supabase can replace it later
 * with zero changes to any screen.
 */
class SalonViewModel(application: Application) : AndroidViewModel(application) {

  private val sessionStore = SessionStore(application.applicationContext)
  private val localStore = LocalSalonStore(
    loadJson = sessionStore::loadLocalDbJson,
    saveJson = sessionStore::saveLocalDbJson,
    loadSessionUserId = sessionStore::loadSessionUserId,
    saveSessionUserId = sessionStore::saveSessionUserId,
  )

  private val authRepo: AuthRepository = localStore
  private val serviceRepo: ServiceRepository = localStore
  private val bookingRepo: BookingRepository = localStore
  private val notificationRepo: NotificationRepository = localStore
  private val settingsRepo: SettingsRepository = localStore

  private val seenNotificationIds = mutableSetOf<String>()

  private val _uiState = MutableStateFlow(SalonUiState())
  val uiState: StateFlow<SalonUiState> = _uiState.asStateFlow()

  init {
    observeLocalPrefs()
    bootstrap()
  }

  private fun observeLocalPrefs() {
    viewModelScope.launch {
      sessionStore.localPrefs.collect { prefs ->
        _uiState.update {
          it.copy(
            themeMode = prefs.themeMode,
            accentHex = prefs.accentHex,
            notificationsEnabled = prefs.notificationsEnabled,
          )
        }
      }
    }
  }

  fun bootstrap() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBootstrapping = true, errorMessage = null) }
      val restored = runCatching { authRepo.restoreSession() }.getOrNull()
      if (restored != null) {
        _uiState.update { it.copy(session = restored.first, profile = restored.second) }
      }
      loadSnapshotLocked(notifyOnNew = false)
      _uiState.update { it.copy(isBootstrapping = false, isRealtimeConnected = true) }
    }
  }

  // ---- NAVIGATION ----

  fun navigateTo(screen: AppScreen) {
    _uiState.update { current ->
      if (screen == AppScreen.ADMIN && current.profile?.isAdmin != true) {
        return@update current.copy(snackbarMessage = "Admin access required.")
      }
      val prev = if (current.currentScreen in listOf(
          AppScreen.HOME, AppScreen.SLOT_BOARD, AppScreen.MY_BOOKINGS, AppScreen.PROFILE
        )
      ) current.currentScreen else current.previousScreen
      current.copy(currentScreen = screen, previousScreen = prev)
    }
  }

  fun navigateBack() {
    _uiState.update { it.copy(currentScreen = it.previousScreen) }
  }

  fun startBooking(
    serviceId: String? = null,
    slotTime: String? = null,
    date: String? = null,
    offerId: String? = null,
  ) {
    _uiState.update {
      it.copy(
        preselectedServiceId = serviceId,
        preselectedSlotTime = slotTime,
        selectedDate = date ?: it.selectedDate,
        preselectedOfferId = offerId,
        previousScreen = it.currentScreen,
        currentScreen = AppScreen.BOOKING,
      )
    }
  }

  fun clearSnackbar() = _uiState.update { it.copy(snackbarMessage = null) }
  fun showMessage(message: String) = _uiState.update { it.copy(snackbarMessage = message) }
  fun clearError() = _uiState.update { it.copy(errorMessage = null) }
  fun updateSearchQuery(q: String) = _uiState.update { it.copy(searchQuery = q) }
  fun selectCategory(cat: String) = _uiState.update { it.copy(selectedCategory = cat) }
  fun selectDate(date: String) = _uiState.update { it.copy(selectedDate = date) }

  // ---- DATA REFRESH ----

  fun refreshAllData(silent: Boolean = false) {
    viewModelScope.launch {
      if (!silent) _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      try {
        loadSnapshotLocked(notifyOnNew = true)
      } catch (e: Exception) {
        _uiState.update { it.copy(errorMessage = e.message ?: "Unable to refresh data.") }
      } finally {
        if (!silent) _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  private suspend fun loadSnapshotLocked(notifyOnNew: Boolean) {
    val sess = _uiState.value.session
    val profile = _uiState.value.profile
    val isAdmin = profile?.isAdmin == true
    val settings = settingsRepo.fetchShopSettings()
    val hours = settingsRepo.fetchWorkingHours().ifEmpty { SampleCatalogData.defaultWorkingHours() }
    val blocks = settingsRepo.fetchBlockedSlots()
    val services = serviceRepo.fetchServices(includeInactive = isAdmin)
    val offers = serviceRepo.fetchOffers(includeInactive = isAdmin)
    val slotBoard = bookingRepo.fetchSlotBoard(SalonTimeAndValidation.todayIsoDate())
    val bookings = if (sess != null) bookingRepo.fetchBookings(sess.userId, isAdmin) else emptyList()
    val notifs = if (sess != null) notificationRepo.fetchNotifications(sess.userId) else emptyList()
    val customers = if (sess != null && isAdmin) authRepo.fetchAllCustomers() else emptyList()
    val payments = if (sess != null && isAdmin) bookingRepo.fetchPayments() else emptyList()

    if (notifyOnNew && _uiState.value.notificationsEnabled) {
      notifs.firstOrNull { !it.isRead && it.id !in seenNotificationIds }?.let { fresh ->
        LocalNotificationHelper.showNotification(
          getApplication(),
          fresh.title,
          fresh.message,
          fresh.id.hashCode(),
        )
      }
    }
    seenNotificationIds.addAll(notifs.map { it.id })

    _uiState.update {
      it.copy(
        shopSettings = settings,
        workingHours = hours,
        blockedSlots = blocks,
        services = services,
        offers = offers,
        slotBoard = slotBoard,
        bookings = bookings,
        notifications = notifs,
        adminCustomers = customers,
        adminPayments = payments,
        errorMessage = null,
      )
    }
  }

  private suspend fun refreshSlotBoardOnly() {
    val board = bookingRepo.fetchSlotBoard(SalonTimeAndValidation.todayIsoDate())
    _uiState.update { it.copy(slotBoard = board) }
  }

  private suspend fun refreshCatalogOnly() {
    val isAdmin = _uiState.value.profile?.isAdmin == true
    val s = serviceRepo.fetchServices(includeInactive = isAdmin)
    val o = serviceRepo.fetchOffers(includeInactive = isAdmin)
    _uiState.update { it.copy(services = s, offers = o) }
  }

  private suspend fun refreshBookingsAndAlerts() {
    val sess = _uiState.value.session ?: return
    val isAdmin = _uiState.value.profile?.isAdmin == true
    val list = bookingRepo.fetchBookings(sess.userId, isAdmin)
    val notifs = notificationRepo.fetchNotifications(sess.userId)
    val customers = if (isAdmin) authRepo.fetchAllCustomers() else emptyList()
    val payments = if (isAdmin) bookingRepo.fetchPayments() else emptyList()

    if (_uiState.value.notificationsEnabled) {
      notifs.firstOrNull { !it.isRead && it.id !in seenNotificationIds }?.let { fresh ->
        LocalNotificationHelper.showNotification(
          getApplication(),
          fresh.title,
          fresh.message,
          fresh.id.hashCode(),
        )
      }
    }
    seenNotificationIds.addAll(notifs.map { it.id })

    _uiState.update {
      it.copy(
        bookings = list,
        notifications = notifs,
        adminCustomers = customers,
        adminPayments = payments,
      )
    }
  }

  // ---- AUTH ACTIONS ----

  fun signIn(email: String, password: String) {
    if (!SalonTimeAndValidation.isValidEmail(email)) {
      _uiState.update { it.copy(errorMessage = "Please enter a valid email address.") }
      return
    }
    if (!SalonTimeAndValidation.isValidPassword(password)) {
      _uiState.update { it.copy(errorMessage = "Password must be at least 6 characters.") }
      return
    }
    launchAction("Signed in successfully!") {
      val (session, profile) = authRepo.signIn(email, password)
      seenNotificationIds.clear()
      _uiState.update { it.copy(session = session, profile = profile, authNotice = null) }
      loadSnapshotLocked(notifyOnNew = false)
      navigateTo(if (profile.isAdmin) AppScreen.ADMIN else AppScreen.HOME)
    }
  }

  fun signUp(fullName: String, mobile: String, email: String, password: String) {
    when {
      !SalonTimeAndValidation.isValidName(fullName) ->
        return _uiState.update { it.copy(errorMessage = "Enter your full name (at least 2 characters).") }
      !SalonTimeAndValidation.isValidIndianMobile(mobile) ->
        return _uiState.update { it.copy(errorMessage = "Enter a valid 10-digit Indian mobile number.") }
      !SalonTimeAndValidation.isValidEmail(email) ->
        return _uiState.update { it.copy(errorMessage = "Enter a valid email address.") }
      !SalonTimeAndValidation.isValidPassword(password) ->
        return _uiState.update { it.copy(errorMessage = "Password must be at least 6 characters.") }
    }
    launchAction("Account created! Welcome to Atul Saloon.") {
      val (session, profile) = authRepo.signUp(fullName, mobile, email, password)
      seenNotificationIds.clear()
      _uiState.update { it.copy(session = session, profile = profile, authNotice = null) }
      loadSnapshotLocked(notifyOnNew = false)
      navigateTo(AppScreen.HOME)
    }
  }

  fun sendForgotPassword(email: String) {
    if (!SalonTimeAndValidation.isValidEmail(email)) {
      _uiState.update { it.copy(errorMessage = "Enter a valid email address.") }
      return
    }
    launchAction("Password reset instructions prepared.") {
      authRepo.sendPasswordReset(email)
      _uiState.update {
        it.copy(authNotice = "Reset link simulated locally for $email. Use demo login or update password in Settings.")
      }
    }
  }

  fun signOut() {
    viewModelScope.launch {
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
          currentScreen = AppScreen.HOME,
          snackbarMessage = "Signed out.",
        )
      }
      refreshCatalogOnly()
    }
  }

  // ---- BOOKING ACTIONS (CUSTOMER) ----

  fun createBooking(
    serviceId: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    customerNote: String?,
    offerId: String?,
    onSuccess: () -> Unit,
  ) {
    val profile = _uiState.value.profile
    if (profile == null) {
      _uiState.update {
        it.copy(snackbarMessage = "Please sign in to confirm your booking.", currentScreen = AppScreen.AUTH)
      }
      return
    }
    if (paymentMethod == "upi" && !SalonTimeAndValidation.isValidUtr(utrReference.orEmpty())) {
      _uiState.update {
        it.copy(errorMessage = "Enter a valid UPI UTR / transaction reference (at least 6 characters).")
      }
      return
    }
    launchAction(
      if (paymentMethod == "upi")
        "Booking submitted! Payment verification pending."
      else "Booking request sent! Waiting for Atul Saloon confirmation."
    ) {
      bookingRepo.createBooking(
        customer = profile,
        serviceId = serviceId,
        bookingDate = bookingDate,
        startTime = startTime,
        paymentMethod = paymentMethod,
        utrReference = utrReference?.trim(),
        customerNote = customerNote?.trim(),
        offerId = offerId,
      )
      refreshSlotBoardOnly()
      refreshBookingsAndAlerts()
      onSuccess()
      navigateTo(AppScreen.MY_BOOKINGS)
    }
  }

  fun cancelBooking(bookingId: String) {
    val sess = _uiState.value.session ?: return
    launchAction("Booking cancelled.") {
      bookingRepo.cancelBooking(sess.userId, bookingId)
      refreshSlotBoardOnly()
      refreshBookingsAndAlerts()
    }
  }

  fun requestReschedule(bookingId: String, newDate: String, newTime: String) {
    val sess = _uiState.value.session ?: return
    launchAction("Reschedule request sent to Atul Saloon.") {
      bookingRepo.requestReschedule(sess.userId, bookingId, newDate, newTime)
      refreshBookingsAndAlerts()
    }
  }

  // ---- NOTIFICATIONS ----

  fun markNotificationRead(id: String) {
    val sess = _uiState.value.session ?: return
    viewModelScope.launch {
      notificationRepo.markRead(id)
      val notifs = notificationRepo.fetchNotifications(sess.userId)
      _uiState.update { it.copy(notifications = notifs) }
    }
  }

  fun markAllNotificationsRead() {
    val sess = _uiState.value.session ?: return
    viewModelScope.launch {
      notificationRepo.markAllRead(sess.userId)
      val notifs = notificationRepo.fetchNotifications(sess.userId)
      _uiState.update {
        it.copy(notifications = notifs, snackbarMessage = "All notifications marked read.")
      }
    }
  }

  // ---- SETTINGS ----

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch {
      sessionStore.saveThemeMode(mode)
      syncProfilePrefs(themeMode = mode.key)
    }
  }

  fun setAccentColor(hex: String) {
    viewModelScope.launch {
      sessionStore.saveAccentHex(hex)
      syncProfilePrefs(accentColor = hex)
    }
  }

  fun setNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch {
      sessionStore.saveNotificationsEnabled(enabled)
      syncProfilePrefs(notificationsEnabled = enabled)
    }
  }

  private suspend fun syncProfilePrefs(
    themeMode: String? = null,
    accentColor: String? = null,
    notificationsEnabled: Boolean? = null,
  ) {
    val sess = _uiState.value.session ?: return
    val p = _uiState.value.profile ?: return
    runCatching {
      val updated = authRepo.updateProfile(
        userId = sess.userId,
        fullName = p.fullName,
        mobile = p.mobile,
        themeMode = themeMode,
        accentColor = accentColor,
        notificationsEnabled = notificationsEnabled,
      )
      _uiState.update { it.copy(profile = updated) }
    }
  }

  fun updateProfile(fullName: String, mobile: String) {
    val sess = _uiState.value.session ?: return
    if (!SalonTimeAndValidation.isValidName(fullName)) {
      _uiState.update { it.copy(errorMessage = "Please enter a valid name.") }
      return
    }
    if (!SalonTimeAndValidation.isValidIndianMobile(mobile)) {
      _uiState.update { it.copy(errorMessage = "Enter a valid 10-digit Indian mobile number.") }
      return
    }
    launchAction("Profile updated.") {
      val updated = authRepo.updateProfile(sess.userId, fullName, mobile)
      _uiState.update { it.copy(profile = updated) }
    }
  }

  fun changePassword(newPassword: String) {
    val sess = _uiState.value.session ?: return
    if (!SalonTimeAndValidation.isValidPassword(newPassword)) {
      _uiState.update { it.copy(errorMessage = "New password must be at least 6 characters.") }
      return
    }
    launchAction("Password changed successfully.") {
      authRepo.changePassword(sess.userId, newPassword)
    }
  }

  fun deleteAccount() {
    val sess = _uiState.value.session ?: return
    launchAction("Account deleted.") {
      authRepo.deleteAccount(sess.userId)
      seenNotificationIds.clear()
      _uiState.update {
        it.copy(
          session = null,
          profile = null,
          bookings = emptyList(),
          notifications = emptyList(),
          currentScreen = AppScreen.HOME,
        )
      }
      refreshCatalogOnly()
    }
  }

  // ---- ADMIN ACTIONS ----

  fun adminUpdateBooking(
    bookingId: String,
    newStatus: String,
    reason: String? = null,
    newDate: String? = null,
    newTime: String? = null,
  ) {
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction("Booking updated.") {
      bookingRepo.adminUpdateBooking(bookingId, newStatus, reason, newDate, newTime)
      refreshSlotBoardOnly()
      refreshBookingsAndAlerts()
    }
  }

  fun adminVerifyPayment(bookingId: String, status: String) {
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction("Payment marked as $status.") {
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
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction("Walk-in booking added.") {
      bookingRepo.createWalkIn(name, mobile, serviceId, date, time, paymentMethod, markPaid)
      refreshSlotBoardOnly()
      refreshBookingsAndAlerts()
    }
  }

  fun adminSaveService(service: SalonService, isNew: Boolean) {
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction(if (isNew) "Service added." else "Service updated.") {
      val list = serviceRepo.upsertService(service, isNew)
      _uiState.update { it.copy(services = list) }
    }
  }

  fun adminDeleteService(serviceId: String) {
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction("Service deleted.") {
      val list = serviceRepo.deleteService(serviceId)
      _uiState.update { it.copy(services = list) }
    }
  }

  fun adminSaveOffer(offer: SalonOffer, isNew: Boolean) {
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction(if (isNew) "Offer added." else "Offer updated.") {
      val list = serviceRepo.upsertOffer(offer, isNew)
      _uiState.update { it.copy(offers = list) }
    }
  }

  fun adminSaveShopSettings(settings: ShopSettings) {
    if (_uiState.value.profile?.isAdmin != true) return
    if (!SalonTimeAndValidation.isValidUpiId(settings.upiId)) {
      _uiState.update { it.copy(errorMessage = "Please enter a valid UPI ID (e.g., name@oksbi).") }
      return
    }
    launchAction("Shop settings saved.") {
      settingsRepo.saveShopSettings(settings)
      _uiState.update { it.copy(shopSettings = settings) }
    }
  }

  fun adminSaveWorkingHour(hour: WorkingHour) {
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction("${hour.dayName} hours updated.") {
      settingsRepo.saveWorkingHour(hour)
      val updated = settingsRepo.fetchWorkingHours()
      _uiState.update { it.copy(workingHours = updated) }
    }
  }

  fun adminAddBlock(block: BlockedSlot) {
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction("Date/time blocked.") {
      settingsRepo.addBlockedSlot(block)
      val blocks = settingsRepo.fetchBlockedSlots()
      _uiState.update { it.copy(blockedSlots = blocks) }
    }
  }

  fun adminDeleteBlock(id: String) {
    if (_uiState.value.profile?.isAdmin != true) return
    launchAction("Block removed.") {
      settingsRepo.deleteBlockedSlot(id)
      val blocks = settingsRepo.fetchBlockedSlots()
      _uiState.update { it.copy(blockedSlots = blocks) }
    }
  }

  private fun launchAction(successMessage: String, block: suspend () -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      try {
        block()
        _uiState.update { it.copy(snackbarMessage = successMessage) }
      } catch (e: SalonRuleException) {
        _uiState.update { it.copy(errorMessage = e.message) }
      } catch (e: Exception) {
        _uiState.update { it.copy(errorMessage = e.message ?: "Something went wrong.") }
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }
}
