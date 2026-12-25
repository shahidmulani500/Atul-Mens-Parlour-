package com.example.data

import com.example.model.AdminAuditLog
import com.example.model.AppErrorLog
import com.example.model.AppNotification
import com.example.model.AuthLockStatus
import com.example.model.AuthSession
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.EmailUpdateResult
import com.example.model.GalleryPhoto
import com.example.model.HairstylePreference
import com.example.model.PaymentRecord
import com.example.model.SalonOffer
import com.example.model.SalonReview
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.SlotBoardEntry
import com.example.model.Stylist
import com.example.model.UserProfile
import com.example.model.WorkingHour
import com.example.util.ErrorLogger
import com.example.util.SalonTimeAndValidation
import org.json.JSONObject

class EmailConfirmationRequiredException(email: String) : Exception(
  "Confirmation email sent to $email. Please verify your email and then sign in."
)

/**
 * Production Supabase adapter implementing all 5 repository interfaces.
 */
class SupabaseSalonStore(
  private val client: SupabaseClient,
  private val sessionStore: SessionStore,
) : AuthRepository, ServiceRepository, BookingRepository, NotificationRepository, SettingsRepository {

  @Volatile
  private var currentSession: AuthSession? = null

  private suspend fun requireToken(): String {
    val sess = currentSession ?: sessionStore.loadSession()?.also { currentSession = it }
      ?: throw SalonRuleException("Please sign in to continue.")
    return sess.accessToken
  }

  private suspend fun optionalToken(): String? =
    (currentSession ?: sessionStore.loadSession()?.also { currentSession = it })?.accessToken

  fun connectRealtime(onChange: (table: String, record: JSONObject?) -> Unit) {
    client.connectRealtime(currentSession?.accessToken, onChange)
  }

  fun disconnectRealtime() {
    client.disconnectRealtime()
  }

  // ---- AuthRepository ----

  override suspend fun restoreSession(): Pair<AuthSession, UserProfile>? {
    val saved = sessionStore.loadSession() ?: return null
    val active = runCatching {
      if (saved.refreshToken.isNotBlank()) {
        client.refreshSession(saved.refreshToken).also { sessionStore.saveSession(it) }
      } else saved
    }.getOrElse { saved }

    return runCatching {
      val profile = client.fetchMyProfile(active.accessToken, active.userId)
      if (profile != null && !profile.isBlocked) {
        currentSession = active
        active to profile
      } else {
        sessionStore.clearSession()
        currentSession = null
        null
      }
    }.getOrElse {
      currentSession = null
      null
    }
  }

  override suspend fun checkAuthLock(identifier: String, action: String): AuthLockStatus =
    client.checkAuthLockStatus(identifier, action)

  override suspend fun recordAuthAttempt(identifier: String, action: String, success: Boolean): AuthLockStatus =
    client.recordAuthAttempt(identifier, action, success)

  override suspend fun signIn(
    identifier: String,
    password: String,
    isAdminLogin: Boolean,
  ): Pair<AuthSession, UserProfile> {
    val cleanId = identifier.trim()
    val isAdminAttempt = isAdminLogin || cleanId.equals("Atul2026", ignoreCase = true)

    if (!SalonTimeAndValidation.isValidPassword(password)) {
      throw SalonRuleException("Password must be at least 8 characters.")
    }

    // Prefer the server-side mobile-login Edge Function (keeps email private and enforces server lockout)
    val result: Pair<AuthSession, UserProfile> = try {
      client.signInViaEdgeFunction(cleanId, password, isAdminAttempt)
    } catch (e: SupabaseApiException) {
      val shouldFallback = e.code == 404 && e.errorCode != "account_not_found" && e.errorCode != "profile_not_found" ||
        e.errorCode == "config_missing"
      if (shouldFallback) {
        // Fallback when Edge Function is not deployed yet: direct Supabase Auth login via resolved email
        val session = try {
          client.signIn(cleanId, password)
        } catch (authErr: SupabaseApiException) {
          throw mapAuthError(authErr, isAdminAttempt)
        }
        val profile = try {
          client.fetchMyProfile(session.accessToken, session.userId)
        } catch (profErr: SupabaseApiException) {
          runCatching { client.signOut(session.accessToken) }
          throw SalonRuleException("Authentication succeeded, but your profile could not be loaded. Please try again shortly.")
        } ?: run {
          runCatching { client.signOut(session.accessToken) }
          throw SalonRuleException(
            if (isAdminAttempt) "Admin profile is missing in the database. Link this user in public.profiles with role = 'admin'."
            else "Account profile not found. Please contact salon support."
          )
        }
        session to profile
      } else {
        throw mapAuthError(e, isAdminAttempt)
      }
    } catch (e: java.io.IOException) {
      throw SalonRuleException("Network error while signing in. Please check your internet connection and try again.")
    }

    val (session, profile) = result
    if (profile.isBlocked) {
      runCatching { client.signOut(session.accessToken) }
      throw SalonRuleException("Your account has been disabled${profile.blockedReason?.let { ": $it" } ?: "."}")
    }
    if (isAdminAttempt && !profile.isAdmin) {
      runCatching { client.signOut(session.accessToken) }
      throw SalonRuleException("Admin role is not assigned to this account. Please sign in from the Customer tab or contact the salon owner.")
    }

    currentSession = session
    sessionStore.saveSession(session)
    return session to profile
  }

  private fun mapAuthError(e: SupabaseApiException, isAdminAttempt: Boolean): SalonRuleException {
    val msg = e.message.orEmpty()
    val mapped = when {
      e.errorCode == "account_not_found" ->
        if (isAdminAttempt) "Admin account not found. Check your admin email or username."
        else "No account found with those details."
      e.errorCode == "email_not_confirmed" || msg.contains("email not confirmed", ignoreCase = true) ->
        "Email address is not confirmed yet. Confirm it in Supabase Authentication → Users and try again."
      e.errorCode == "account_disabled" || msg.contains("banned", ignoreCase = true) || msg.contains("disabled", ignoreCase = true) ->
        "This account is disabled. Please contact the salon administrator."
      e.errorCode == "role_not_assigned" ->
        "Admin role is not assigned to this account."
      e.errorCode == "profile_not_found" ->
        if (isAdminAttempt) "Admin profile not found in public.profiles. Link your Auth user ID and set role = 'admin'."
        else "Account profile could not be found."
      e.errorCode == "profile_load_failed" ->
        "Authentication succeeded, but loading your profile failed. Please try again."
      e.errorCode == "account_locked" || e.code == 429 ->
        msg.ifBlank { "Too many failed login attempts. Please wait a few minutes and try again." }
      e.errorCode == "invalid_credentials" || e.code == 401 || msg.contains("invalid login credentials", ignoreCase = true) ->
        if (isAdminAttempt) "Incorrect admin password or email mismatch. Please verify your password and try again."
        else "Incorrect password or account credentials. Please try again."
      msg.contains("jwt expired", ignoreCase = true) || msg.contains("session", ignoreCase = true) && msg.contains("expired", ignoreCase = true) ->
        "Your session has expired. Please sign in again."
      e.code in 500..599 ->
        "Authentication service is temporarily unavailable (${e.code}). Please try again."
      else -> msg.ifBlank { "Unable to sign in. Please try again." }
    }
    return SalonRuleException(mapped)
  }

  override suspend fun signUp(
    fullName: String,
    mobile: String,
    email: String,
    password: String,
  ): Pair<AuthSession, UserProfile> {
    val cleanMobile = SalonTimeAndValidation.normalizeIndianMobile(mobile)
    val (session, needsEmailConfirm) = client.signUp(fullName.trim(), cleanMobile, email.trim(), password)
    if (needsEmailConfirm || session == null) {
      throw EmailConfirmationRequiredException(email.trim())
    }
    currentSession = session
    sessionStore.saveSession(session)
    val profile = client.fetchMyProfile(session.accessToken, session.userId)
      ?: UserProfile(
        id = session.userId,
        fullName = fullName.trim(),
        firstName = fullName.trim().substringBefore(' ').ifBlank { "Guest" },
        mobile = cleanMobile,
        email = email.trim(),
        role = "customer",
        phoneVerified = true,
      )
    return session to profile
  }

  override suspend fun sendPasswordReset(email: String, redirectTo: String) {
    client.sendPasswordReset(email.trim(), redirectTo)
  }

  override suspend fun changePassword(userId: String, currentPassword: String, newPassword: String) {
    val token = requireToken()
    val sess = currentSession ?: sessionStore.loadSession()
    val profile = runCatching { client.fetchMyProfile(token, userId) }.getOrNull()
    val identifier = sess?.email?.takeIf { it.contains("@") }
      ?: profile?.email?.takeIf { it.contains("@") }
      ?: profile?.mobile?.takeIf { it.isNotBlank() }
      ?: profile?.username?.takeIf { it.isNotBlank() }
      ?: throw SalonRuleException("Unable to verify your current password right now. Please sign in again.")
    try {
      client.verifyCurrentPassword(identifier, currentPassword)
    } catch (e: SupabaseApiException) {
      throw SalonRuleException("Your current password is incorrect. Please try again.")
    }
    client.changePassword(token, newPassword)
  }

  override suspend fun updateEmail(userId: String, newEmail: String): EmailUpdateResult {
    val cleanEmail = newEmail.trim().lowercase()
    if (!SalonTimeAndValidation.isValidEmail(cleanEmail)) {
      throw SalonRuleException("Enter a valid email address.")
    }
    val token = requireToken()
    val existing = client.fetchMyProfile(token, userId)
      ?: throw SalonRuleException("Unable to load your profile.")
    if (existing.email.equals(cleanEmail, ignoreCase = true)) {
      return EmailUpdateResult(profile = existing, pendingConfirmationEmail = null)
    }
    val available = client.checkEmailAvailable(token, cleanEmail)
    if (!available) {
      throw SalonRuleException("This email address is already registered to another account. Please use another email.")
    }
    val (updatedOrCurrent, pendingConfirmation) = try {
      client.updateUserEmail(token, cleanEmail)
    } catch (e: SupabaseApiException) {
      val msg = e.message.orEmpty()
      if (msg.contains("already", ignoreCase = true) || msg.contains("exists", ignoreCase = true) || e.code == 422) {
        throw SalonRuleException("This email address is already registered to another account. Please use another email.")
      }
      throw SalonRuleException(msg.ifBlank { "Unable to update email address." })
    }
    if (pendingConfirmation) {
      return EmailUpdateResult(profile = existing, pendingConfirmationEmail = cleanEmail)
    }
    val synced = client.syncMyAuthEmail(token) ?: run {
      client.updateMyProfile(
        accessToken = token,
        userId = userId,
        fullName = existing.fullName,
        mobile = existing.mobile,
        email = updatedOrCurrent,
      )
      client.fetchMyProfile(token, userId) ?: existing.copy(email = updatedOrCurrent)
    }
    currentSession = currentSession?.copy(email = synced.email)?.also { sessionStore.saveSession(it) }
    return EmailUpdateResult(profile = synced, pendingConfirmationEmail = null)
  }

  override suspend fun updateProfile(
    userId: String,
    fullName: String,
    mobile: String,
    themeMode: String?,
    accentColor: String?,
    notificationsEnabled: Boolean?,
    preferredLanguage: String?,
    email: String?,
  ): UserProfile {
    val token = requireToken()
    client.updateMyProfile(
      accessToken = token,
      userId = userId,
      fullName = fullName,
      mobile = mobile,
      themeMode = themeMode,
      accentColor = accentColor,
      notificationsEnabled = notificationsEnabled,
      preferredLanguage = preferredLanguage,
      email = email,
    )
    return client.fetchMyProfile(token, userId)
      ?: throw SalonRuleException("Unable to reload updated profile.")
  }

  override suspend fun registerPushToken(platform: String, token: String) {
    val authToken = optionalToken() ?: return
    runCatching { client.registerPushToken(authToken, platform, token) }
  }

  override suspend fun deleteAccount(userId: String) {
    val token = requireToken()
    client.deleteMyAccount(token)
    disconnectRealtime()
    sessionStore.clearSession()
    currentSession = null
  }

  override suspend fun signOut() {
    val token = currentSession?.accessToken
    disconnectRealtime()
    if (!token.isNullOrBlank()) {
      client.signOut(token)
    }
    sessionStore.clearSession()
    currentSession = null
  }

  override suspend fun fetchAllCustomers(): List<UserProfile> =
    client.adminFetchCustomers(requireToken())

  override suspend fun toggleUserBlock(userId: String, blocked: Boolean, reason: String?): UserProfile =
    client.adminToggleUserBlock(requireToken(), userId, blocked, reason)

  override suspend fun setUserRole(userId: String, role: String): UserProfile =
    client.adminSetUserRole(requireToken(), userId, role)

  override suspend fun createAdminAccount(
    fullName: String,
    mobile: String,
    email: String,
    password: String,
  ): UserProfile =
    client.adminCreateAdmin(requireToken(), fullName, mobile, email, password)

  override suspend fun fetchAuditLogs(): List<AdminAuditLog> =
    client.adminFetchAuditLogs(requireToken())

  override suspend fun fetchErrorLogs(): List<AppErrorLog> =
    runCatching { client.fetchErrorLogs(requireToken()) }.getOrDefault(emptyList())

  override suspend fun logError(screen: String, message: String, stackTrace: String) {
    client.insertErrorLog("android", screen, message, stackTrace, ErrorLogger.appVersionName(), optionalToken())
  }

  // ---- ServiceRepository ----

  override suspend fun fetchServices(includeInactive: Boolean): List<SalonService> =
    client.fetchServices(optionalToken(), includeInactive)

  override suspend fun upsertService(service: SalonService, isNew: Boolean): List<SalonService> {
    val token = requireToken()
    client.adminUpsertService(token, service, isNew)
    return client.fetchServices(token, includeInactive = true)
  }

  override suspend fun deleteService(serviceId: String): List<SalonService> {
    val token = requireToken()
    client.adminDeleteService(token, serviceId)
    return client.fetchServices(token, includeInactive = true)
  }

  override suspend fun fetchOffers(includeInactive: Boolean): List<SalonOffer> =
    client.fetchOffers(optionalToken(), includeInactive)

  override suspend fun upsertOffer(offer: SalonOffer, isNew: Boolean): List<SalonOffer> {
    val token = requireToken()
    client.adminSaveOffer(token, offer, isNew)
    return client.fetchOffers(token, includeInactive = true)
  }

  override suspend fun deleteOffer(offerId: String): List<SalonOffer> {
    val token = requireToken()
    client.adminDeleteOffer(token, offerId)
    return client.fetchOffers(token, includeInactive = true)
  }

  override suspend fun fetchStylists(includeInactive: Boolean): List<Stylist> =
    runCatching { client.fetchStylists(includeInactive) }.getOrDefault(SampleCatalogData.defaultStylists())

  override suspend fun upsertStylist(stylist: Stylist, isNew: Boolean): List<Stylist> {
    client.adminUpsertStylist(requireToken(), stylist, isNew)
    return client.fetchStylists(includeInactive = true)
  }

  override suspend fun deleteStylist(stylistId: String): List<Stylist> {
    client.adminDeleteStylist(requireToken(), stylistId)
    return client.fetchStylists(includeInactive = true)
  }

  override suspend fun fetchGalleryPhotos(includeInactive: Boolean): List<GalleryPhoto> =
    runCatching { client.fetchGalleryPhotos(includeInactive, optionalToken()) }.getOrDefault(emptyList())

  override suspend fun upsertGalleryPhoto(photo: GalleryPhoto, isNew: Boolean): List<GalleryPhoto> {
    val token = requireToken()
    client.adminUpsertGalleryPhoto(token, photo, isNew)
    return client.fetchGalleryPhotos(includeInactive = true, accessToken = token)
  }

  override suspend fun deleteGalleryPhoto(photoId: String): List<GalleryPhoto> {
    val token = requireToken()
    client.adminDeleteGalleryPhoto(token, photoId)
    return client.fetchGalleryPhotos(includeInactive = true, accessToken = token)
  }

  override suspend fun fetchReviews(includeHidden: Boolean): List<SalonReview> =
    runCatching { client.fetchReviews(includeHidden, optionalToken()) }.getOrDefault(emptyList())

  override suspend fun submitReview(
    bookingId: String,
    customerId: String,
    customerName: String,
    rating: Int,
    comment: String,
    serviceId: String?,
    serviceName: String,
    stylistName: String,
    serviceExperience: String,
    stylistRating: Int?,
    suggestions: String,
  ): SalonReview = client.submitBookingReview(
    accessToken = requireToken(),
    bookingId = bookingId,
    rating = rating,
    comment = comment,
    serviceId = serviceId,
    serviceName = serviceName,
    stylistName = stylistName,
    serviceExperience = serviceExperience,
    stylistRating = stylistRating,
    suggestions = suggestions,
  )

  override suspend fun moderateReview(
    reviewId: String,
    approvalStatus: String,
    isVisible: Boolean?,
    moderationNote: String?,
  ): List<SalonReview> {
    val token = requireToken()
    client.adminModerateReview(token, reviewId, approvalStatus, isVisible, moderationNote)
    return client.fetchReviews(includeHidden = true, accessToken = token)
  }

  override suspend fun deleteReview(reviewId: String): List<SalonReview> {
    val token = requireToken()
    client.adminDeleteReview(token, reviewId)
    return client.fetchReviews(includeHidden = true, accessToken = token)
  }

  override suspend fun toggleReviewVisibility(reviewId: String, isVisible: Boolean): List<SalonReview> {
    val token = requireToken()
    client.adminToggleReviewVisibility(token, reviewId, isVisible)
    return client.fetchReviews(includeHidden = true, accessToken = token)
  }

  override suspend fun fetchHairstylePreferences(userId: String): List<HairstylePreference> =
    optionalToken()?.let { client.fetchHairstylePreferences(it, userId) } ?: emptyList()

  override suspend fun saveHairstylePreference(
    customerId: String,
    faceShape: String,
    selectedHairstyle: String,
    recommendedServiceId: String?,
    notes: String,
  ): HairstylePreference = client.saveHairstylePreference(
    accessToken = requireToken(),
    customerId = customerId,
    faceShape = faceShape,
    selectedHairstyle = selectedHairstyle,
    recommendedServiceId = recommendedServiceId,
    notes = notes,
  )

  // ---- BookingRepository ----

  override suspend fun fetchSlotBoard(fromDate: String): List<SlotBoardEntry> =
    client.fetchSlotBoard(fromDate)

  override suspend fun fetchBookings(userId: String?, isAdmin: Boolean): List<Booking> =
    client.fetchBookings(requireToken(), isAdmin, userId.orEmpty())

  override suspend fun fetchPayments(): List<PaymentRecord> =
    client.adminFetchPayments(requireToken())

  override suspend fun createBooking(
    customer: UserProfile,
    serviceId: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    customerNote: String?,
    offerId: String?,
    serviceIds: List<String>,
    stylistId: String?,
    stylistName: String,
    selectedHairstyle: String?,
    hairstyleNotes: String?,
  ): Booking {
    val ids = serviceIds.ifEmpty { listOf(serviceId) }
    val token = requireToken()
    return if (ids.size > 1 || stylistId != null) {
      try {
        client.createMultiBookingSecure(
          accessToken = token,
          serviceIds = ids,
          stylistId = stylistId,
          bookingDate = bookingDate,
          startTime = startTime,
          paymentMethod = paymentMethod,
          utrReference = utrReference,
          customerNote = customerNote,
          offerId = offerId,
          selectedHairstyle = selectedHairstyle,
          hairstyleNotes = hairstyleNotes,
        )
      } catch (e: SupabaseApiException) {
        val msg = e.message.orEmpty()
        if (msg.contains("PGRST202", ignoreCase = true) || msg.contains("Could not find the function", ignoreCase = true)) {
          client.createBookingSecure(
            accessToken = token,
            serviceId = ids.first(),
            bookingDate = bookingDate,
            startTime = startTime,
            paymentMethod = paymentMethod,
            utrReference = utrReference,
            customerNote = customerNote,
            offerId = offerId,
            selectedHairstyle = selectedHairstyle,
            hairstyleNotes = hairstyleNotes,
          )
        } else {
          throw e
        }
      }
    } else {
      client.createBookingSecure(
        accessToken = token,
        serviceId = ids.first(),
        bookingDate = bookingDate,
        startTime = startTime,
        paymentMethod = paymentMethod,
        utrReference = utrReference,
        customerNote = customerNote,
        offerId = offerId,
        selectedHairstyle = selectedHairstyle,
        hairstyleNotes = hairstyleNotes,
      )
    }
  }

  override suspend fun createWalkIn(
    customerName: String,
    customerMobile: String,
    serviceId: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    markPaid: Boolean,
  ): Booking = client.adminCreateWalkIn(
    accessToken = requireToken(),
    customerName = customerName,
    customerMobile = customerMobile,
    serviceId = serviceId,
    bookingDate = bookingDate,
    startTime = startTime,
    paymentMethod = paymentMethod,
    markPaid = markPaid,
  )

  override suspend fun cancelBooking(userId: String, bookingId: String) {
    client.customerCancelBooking(requireToken(), bookingId)
  }

  override suspend fun requestReschedule(
    userId: String,
    bookingId: String,
    newDate: String,
    newTime: String,
  ) {
    client.customerRequestReschedule(requireToken(), bookingId, newDate, newTime)
  }

  override suspend fun adminUpdateBooking(
    bookingId: String,
    newStatus: String,
    reason: String?,
    newDate: String?,
    newTime: String?,
  ) {
    client.adminUpdateBookingStatus(requireToken(), bookingId, newStatus, reason, newDate, newTime)
  }

  override suspend fun adminVerifyPayment(bookingId: String, status: String) {
    client.adminVerifyPayment(requireToken(), bookingId, status)
  }

  // ---- NotificationRepository ----

  override suspend fun fetchNotifications(userId: String): List<AppNotification> =
    client.fetchNotifications(requireToken(), userId)

  override suspend fun markRead(notificationId: String) {
    client.markNotificationRead(requireToken(), notificationId)
  }

  override suspend fun markAllRead(userId: String) {
    client.markAllNotificationsRead(requireToken(), userId)
  }

  // ---- SettingsRepository ----

  override suspend fun fetchShopSettings(): ShopSettings =
    client.fetchShopSettings()

  override suspend fun saveShopSettings(settings: ShopSettings) {
    client.adminSaveShopSettings(requireToken(), settings)
  }

  override suspend fun fetchWorkingHours(): List<WorkingHour> =
    client.fetchWorkingHours()

  override suspend fun saveWorkingHour(hour: WorkingHour) {
    client.adminSaveWorkingHour(requireToken(), hour)
  }

  override suspend fun fetchBlockedSlots(): List<BlockedSlot> =
    client.fetchBlockedSlots()

  override suspend fun addBlockedSlot(block: BlockedSlot) {
    client.adminAddBlockedSlot(requireToken(), block)
  }

  override suspend fun deleteBlockedSlot(id: String) {
    client.adminDeleteBlockedSlot(requireToken(), id)
  }
}
