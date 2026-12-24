package com.example.data

import com.example.model.AdminAuditLog
import com.example.model.AppErrorLog
import com.example.model.AppNotification
import com.example.model.AuthLockStatus
import com.example.model.AuthSession
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.GalleryPhoto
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
      if (e.code == 404) {
        // Fallback when Edge Function is not deployed yet: direct Supabase Auth login via resolved email
        val session = client.signIn(cleanId, password)
        val profile = client.fetchMyProfile(session.accessToken, session.userId)
          ?: throw SalonRuleException("Profile not found. Run supabase/schema.sql in Supabase first.")
        session to profile
      } else {
        throw e
      }
    }

    val (session, profile) = result
    if (profile.isBlocked) {
      runCatching { client.signOut(session.accessToken) }
      throw SalonRuleException("Your account is restricted${profile.blockedReason?.let { ": $it" } ?: "."}")
    }
    if (isAdminAttempt && !profile.isAdmin) {
      runCatching { client.signOut(session.accessToken) }
      throw SalonRuleException("This account does not have Admin permissions.")
    }

    currentSession = session
    sessionStore.saveSession(session)
    return session to profile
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

  override suspend fun changePassword(userId: String, newPassword: String) {
    client.changePassword(requireToken(), newPassword)
  }

  override suspend fun updateProfile(
    userId: String,
    fullName: String,
    mobile: String,
    themeMode: String?,
    accentColor: String?,
    notificationsEnabled: Boolean?,
    preferredLanguage: String?,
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
  ): SalonReview = client.submitBookingReview(requireToken(), bookingId, rating, comment)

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
  ): Booking {
    val ids = serviceIds.ifEmpty { listOf(serviceId) }
    val token = requireToken()
    return if (ids.size > 1 || stylistId != null) {
      runCatching {
        client.createMultiBookingSecure(token, ids, stylistId, bookingDate, startTime, paymentMethod, utrReference, customerNote, offerId)
      }.getOrElse {
        client.createBookingSecure(token, ids.first(), bookingDate, startTime, paymentMethod, utrReference, customerNote, offerId)
      }
    } else {
      client.createBookingSecure(token, ids.first(), bookingDate, startTime, paymentMethod, utrReference, customerNote, offerId)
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
