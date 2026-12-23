package com.example.data

import com.example.model.AppNotification
import com.example.model.AuthSession
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.PaymentRecord
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.SlotBoardEntry
import com.example.model.UserProfile
import com.example.model.WorkingHour
import com.example.util.SalonTimeAndValidation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Calendar
import java.util.UUID

class SalonRuleException(message: String) : Exception(message)

/**
 * Fast local repository store backing Auth, Services, Bookings, Notifications, and Settings.
 * Designed so Supabase can swap in behind the repository interfaces without changing any screen.
 * Optionally persists JSON off the main thread via [saveJson]/[loadJson] lambdas.
 */
class LocalSalonStore(
  private val loadJson: (suspend () -> String?)? = null,
  private val saveJson: (suspend (String) -> Unit)? = null,
  private val loadSessionUserId: (suspend () -> String?)? = null,
  private val saveSessionUserId: (suspend (String?) -> Unit)? = null,
) : AuthRepository, ServiceRepository, BookingRepository, NotificationRepository, SettingsRepository {

  private val mutex = Mutex()
  private var initialized = false

  private var shopSettings: ShopSettings = SampleCatalogData.defaultShopSettings()
  private var workingHours: MutableList<WorkingHour> = SampleCatalogData.defaultWorkingHours().toMutableList()
  private var blockedSlots: MutableList<BlockedSlot> = SampleCatalogData.defaultBlockedSlots().toMutableList()
  private var services: MutableList<SalonService> = SampleCatalogData.defaultServices().toMutableList()
  private var offers: MutableList<SalonOffer> = SampleCatalogData.defaultOffers().toMutableList()
  private var users: MutableList<UserProfile> = SampleCatalogData.defaultUsers().toMutableList()
  private var passwordHashes: MutableMap<String, String> = mutableMapOf(
    SampleCatalogData.ADMIN_ID to hashPassword(SampleCatalogData.DEMO_ADMIN_PASS),
    SampleCatalogData.DEMO_CUSTOMER_ID to hashPassword(SampleCatalogData.DEMO_CUSTOMER_PASS),
    "user-cust-vikram" to hashPassword("User@123"),
    "user-cust-aarav" to hashPassword("User@123"),
    "user-cust-siddharth" to hashPassword("User@123"),
  )
  private var bookings: MutableList<Booking> = SampleCatalogData.defaultBookings().toMutableList()
  private var payments: MutableList<PaymentRecord> = SampleCatalogData.defaultPayments(bookings).toMutableList()
  private var notifications: MutableList<AppNotification> = SampleCatalogData.defaultNotifications().toMutableList()
  private var currentUserId: String? = null

  private suspend fun ensureLoaded() = mutex.withLock {
    if (initialized) return
    val raw = withContext(Dispatchers.IO) { runCatching { loadJson?.invoke() }.getOrNull() }
    if (!raw.isNullOrBlank()) {
      runCatching { decodeState(raw) }
    }
    currentUserId = withContext(Dispatchers.IO) { runCatching { loadSessionUserId?.invoke() }.getOrNull() }
    initialized = true
  }

  private suspend fun persistLocked() {
    val writer = saveJson ?: return
    val snapshot = encodeState()
    withContext(Dispatchers.IO) {
      runCatching { writer(snapshot) }
    }
  }

  private fun hashPassword(password: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest("atul_saloon_salt:$password".toByteArray())
    return digest.joinToString("") { "%02x".format(it) }
  }

  private fun extractFirstName(fullName: String): String =
    fullName.trim().substringBefore(" ").ifBlank { "Guest" }

  private fun makeBookingCode(prefix: String = "AT"): String =
    "$prefix-${UUID.randomUUID().toString().replace("-", "").take(5).uppercase()}"

  private fun nowIso(): String =
    "${SalonTimeAndValidation.todayIsoDate()}T${SalonTimeAndValidation.minutesToTime24(
      SalonTimeAndValidation.nowCalendarIst().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    )}:00Z"

  private fun notifyAdminsLocked(bookingId: String?, title: String, message: String, type: String) {
    users.filter { it.isAdmin }.forEach { admin ->
      notifications.add(
        0,
        AppNotification(
          id = "notif-${UUID.randomUUID()}",
          recipientId = admin.id,
          bookingId = bookingId,
          title = title,
          message = message,
          type = type,
          isRead = false,
          createdAt = nowIso(),
        )
      )
    }
  }

  private fun notifyUserLocked(userId: String?, bookingId: String?, title: String, message: String, type: String) {
    if (userId.isNullOrBlank()) return
    notifications.add(
      0,
      AppNotification(
        id = "notif-${UUID.randomUUID()}",
        recipientId = userId,
        bookingId = bookingId,
        title = title,
        message = message,
        type = type,
        isRead = false,
        createdAt = nowIso(),
      )
    )
  }

  private fun validateSlotRulesLocked(
    bookingDate: String,
    startTime: String,
    durationMinutes: Int,
    ignoreBookingId: String? = null,
    allowPastForWalkIn: Boolean = false,
  ): Pair<String, String> {
    val start24 = SalonTimeAndValidation.normalizeTime24(startTime)
    val startMin = SalonTimeAndValidation.timeToMinutes(start24)
    val endMin = startMin + durationMinutes.coerceAtLeast(10)
    val end24 = SalonTimeAndValidation.minutesToTime24(endMin)

    val dow = SalonTimeAndValidation.dayOfWeekIndex(bookingDate)
    val hours = workingHours.firstOrNull { it.dayOfWeek == dow }
      ?: throw SalonRuleException("Working hours not configured for this day.")
    if (!hours.isOpen) throw SalonRuleException("${shopSettings.shopName} is closed on ${hours.dayName}.")

    val openMin = SalonTimeAndValidation.timeToMinutes(hours.openTime)
    val closeMin = SalonTimeAndValidation.timeToMinutes(hours.closeTime)
    if (startMin < openMin || endMin > closeMin) {
      throw SalonRuleException("Selected service must finish before closing time (${SalonTimeAndValidation.formatTime12(hours.closeTime)}).")
    }

    if (!allowPastForWalkIn) {
      val nowCal = SalonTimeAndValidation.nowCalendarIst()
      val today = SalonTimeAndValidation.formatDateIso(nowCal.time)
      val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
      if (bookingDate < today || (bookingDate == today && startMin <= nowMin)) {
        throw SalonRuleException("Cannot book a past time slot.")
      }
    }

    val blocked = blockedSlots.firstOrNull { blk ->
      blk.blockDate == bookingDate && (
        blk.isFullDay || (
          blk.startTime != null && blk.endTime != null &&
            SalonTimeAndValidation.hasOverlap(
              startMin,
              endMin,
              SalonTimeAndValidation.timeToMinutes(blk.startTime),
              SalonTimeAndValidation.timeToMinutes(blk.endTime),
            )
          )
        )
    }
    if (blocked != null) {
      throw SalonRuleException("Slot is blocked: ${blocked.reason.ifBlank { "Holiday / Unavailable" }}.")
    }

    val conflict = bookings.firstOrNull { existing ->
      existing.id != ignoreBookingId &&
        existing.bookingDate == bookingDate &&
        existing.status in setOf("pending", "confirmed") &&
        SalonTimeAndValidation.hasOverlap(
          startMin,
          endMin,
          SalonTimeAndValidation.timeToMinutes(existing.startTime),
          SalonTimeAndValidation.timeToMinutes(existing.endTime),
        )
    }
    if (conflict != null) {
      throw SalonRuleException("This time slot overlaps an existing booking (${SalonTimeAndValidation.formatTime12(conflict.startTime)}–${SalonTimeAndValidation.formatTime12(conflict.endTime)}). Please pick another free slot.")
    }

    return start24 to end24
  }

  // ---- AuthRepository ----

  override suspend fun restoreSession(): Pair<AuthSession, UserProfile>? {
    ensureLoaded()
    return mutex.withLock {
      val uid = currentUserId ?: return@withLock null
      val profile = users.firstOrNull { it.id == uid } ?: return@withLock null
      AuthSession("local-$uid", "local-refresh-$uid", uid, profile.email) to profile
    }
  }

  override suspend fun signIn(email: String, password: String): Pair<AuthSession, UserProfile> {
    ensureLoaded()
    val cleanEmail = email.trim().lowercase()
    return mutex.withLock {
      val user = users.firstOrNull { it.email.equals(cleanEmail, ignoreCase = true) }
        ?: throw SalonRuleException("No account found for $cleanEmail.")
      val expectedHash = passwordHashes[user.id]
      if (expectedHash != null && expectedHash != hashPassword(password)) {
        throw SalonRuleException("Incorrect password. Please try again.")
      }
      currentUserId = user.id
      withContext(Dispatchers.IO) { runCatching { saveSessionUserId?.invoke(user.id) } }
      AuthSession("local-${user.id}", "local-refresh-${user.id}", user.id, user.email) to user
    }
  }

  override suspend fun signUp(fullName: String, mobile: String, email: String, password: String): Pair<AuthSession, UserProfile> {
    ensureLoaded()
    val cleanEmail = email.trim().lowercase()
    val cleanMobile = mobile.trim()
    return mutex.withLock {
      if (users.any { it.email.equals(cleanEmail, ignoreCase = true) }) {
        throw SalonRuleException("An account with this email already exists.")
      }
      if (users.any { it.mobile == cleanMobile }) {
        throw SalonRuleException("This mobile number is already registered.")
      }
      val newUser = UserProfile(
        id = "user-${UUID.randomUUID().toString().take(8)}",
        fullName = fullName.trim(),
        firstName = extractFirstName(fullName),
        mobile = cleanMobile,
        email = cleanEmail,
        role = "customer", // Strictly customer — never selectable at sign-up
        createdAt = nowIso(),
      )
      users.add(newUser)
      passwordHashes[newUser.id] = hashPassword(password)
      currentUserId = newUser.id
      persistLocked()
      withContext(Dispatchers.IO) { runCatching { saveSessionUserId?.invoke(newUser.id) } }
      AuthSession("local-${newUser.id}", "local-refresh-${newUser.id}", newUser.id, newUser.email) to newUser
    }
  }

  override suspend fun sendPasswordReset(email: String) {
    ensureLoaded()
    mutex.withLock {
      val exists = users.any { it.email.equals(email.trim(), ignoreCase = true) }
      if (!exists) throw SalonRuleException("No account found with that email address.")
    }
  }

  override suspend fun changePassword(userId: String, newPassword: String) {
    ensureLoaded()
    mutex.withLock {
      if (users.none { it.id == userId }) throw SalonRuleException("Account not found.")
      passwordHashes[userId] = hashPassword(newPassword)
      persistLocked()
    }
  }

  override suspend fun updateProfile(
    userId: String,
    fullName: String,
    mobile: String,
    themeMode: String?,
    accentColor: String?,
    notificationsEnabled: Boolean?,
  ): UserProfile {
    ensureLoaded()
    return mutex.withLock {
      val idx = users.indexOfFirst { it.id == userId }
      if (idx == -1) throw SalonRuleException("Profile not found.")
      val old = users[idx]
      val updated = old.copy(
        fullName = fullName.trim(),
        firstName = extractFirstName(fullName),
        mobile = mobile.trim(),
        themeMode = themeMode ?: old.themeMode,
        accentColor = accentColor ?: old.accentColor,
        notificationsEnabled = notificationsEnabled ?: old.notificationsEnabled,
      )
      users[idx] = updated
      persistLocked()
      updated
    }
  }

  override suspend fun deleteAccount(userId: String) {
    ensureLoaded()
    mutex.withLock {
      users.removeAll { it.id == userId }
      passwordHashes.remove(userId)
      if (currentUserId == userId) {
        currentUserId = null
        withContext(Dispatchers.IO) { runCatching { saveSessionUserId?.invoke(null) } }
      }
      persistLocked()
    }
  }

  override suspend fun signOut() {
    currentUserId = null
    withContext(Dispatchers.IO) { runCatching { saveSessionUserId?.invoke(null) } }
  }

  override suspend fun fetchAllCustomers(): List<UserProfile> {
    ensureLoaded()
    return mutex.withLock { users.toList() }
  }

  // ---- ServiceRepository ----

  override suspend fun fetchServices(includeInactive: Boolean): List<SalonService> {
    ensureLoaded()
    return mutex.withLock {
      services
        .filter { includeInactive || it.isActive }
        .sortedWith(compareBy({ it.sortOrder }, { it.name }))
    }
  }

  override suspend fun upsertService(service: SalonService, isNew: Boolean): List<SalonService> {
    ensureLoaded()
    return mutex.withLock {
      if (isNew || service.id.isBlank()) {
        services.add(service.copy(id = "svc-${UUID.randomUUID().toString().take(8)}", sortOrder = services.size + 1))
      } else {
        val idx = services.indexOfFirst { it.id == service.id }
        if (idx != -1) services[idx] = service else services.add(service)
      }
      persistLocked()
      services.sortedWith(compareBy({ it.sortOrder }, { it.name }))
    }
  }

  override suspend fun deleteService(serviceId: String): List<SalonService> {
    ensureLoaded()
    return mutex.withLock {
      services.removeAll { it.id == serviceId }
      persistLocked()
      services.sortedWith(compareBy({ it.sortOrder }, { it.name }))
    }
  }

  override suspend fun fetchOffers(includeInactive: Boolean): List<SalonOffer> {
    ensureLoaded()
    return mutex.withLock { offers.filter { includeInactive || it.isActive } }
  }

  override suspend fun upsertOffer(offer: SalonOffer, isNew: Boolean): List<SalonOffer> {
    ensureLoaded()
    return mutex.withLock {
      if (isNew || offer.id.isBlank()) {
        offers.add(0, offer.copy(id = "offer-${UUID.randomUUID().toString().take(8)}"))
      } else {
        val idx = offers.indexOfFirst { it.id == offer.id }
        if (idx != -1) offers[idx] = offer else offers.add(offer)
      }
      persistLocked()
      offers.toList()
    }
  }

  // ---- BookingRepository ----

  override suspend fun fetchSlotBoard(fromDate: String): List<SlotBoardEntry> {
    ensureLoaded()
    return mutex.withLock {
      bookings
        .asSequence()
        .filter { it.bookingDate >= fromDate && it.status in setOf("pending", "confirmed") }
        .map { b ->
          val fullName = b.walkInName ?: users.firstOrNull { it.id == b.customerId }?.fullName ?: "Guest"
          // STRICT PRIVACY: ONLY date, time, status, and first name!
          SlotBoardEntry(
            id = "sb-${b.id}",
            bookingDate = b.bookingDate,
            startTime = b.startTime,
            endTime = b.endTime,
            status = if (b.status == "confirmed") "booked" else "pending",
            firstName = extractFirstName(fullName),
          )
        }
        .sortedWith(compareBy({ it.bookingDate }, { it.startTime }))
        .toList()
    }
  }

  override suspend fun fetchBookings(userId: String?, isAdmin: Boolean): List<Booking> {
    ensureLoaded()
    return mutex.withLock {
      bookings
        .filter { isAdmin || (userId != null && it.customerId == userId) }
        .sortedWith(compareByDescending<Booking> { it.bookingDate }.thenByDescending { it.startTime })
    }
  }

  override suspend fun fetchPayments(): List<PaymentRecord> {
    ensureLoaded()
    return mutex.withLock { payments.sortedByDescending { it.createdAt } }
  }

  override suspend fun createBooking(
    customer: UserProfile,
    serviceId: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    customerNote: String?,
    offerId: String?,
  ): Booking {
    ensureLoaded()
    return mutex.withLock {
      val service = services.firstOrNull { it.id == serviceId && it.isActive }
        ?: throw SalonRuleException("Selected service is unavailable.")
      val (start24, end24) = validateSlotRulesLocked(bookingDate, startTime, service.durationMinutes)

      val offer = if (!offerId.isNullOrBlank()) {
        offers.firstOrNull {
          it.id == offerId && it.isActive &&
            bookingDate >= it.validFrom && bookingDate <= it.validTo &&
            (it.serviceId == null || it.serviceId == service.id)
        }
      } else null
      val (discount, finalPrice) = SalonTimeAndValidation.computeDiscountedPrice(service.priceInr, offer)

      val cleanUtr = utrReference?.trim()?.takeIf { it.isNotBlank() }
      val paymentStatus = if (paymentMethod == "upi") {
        if (cleanUtr == null || !SalonTimeAndValidation.isValidUtr(cleanUtr)) {
          throw SalonRuleException("Enter a valid UPI UTR / transaction reference (at least 6 characters).")
        }
        "verification_pending" // NEVER mark UPI paid automatically!
      } else "unpaid"

      val booking = Booking(
        id = "bk-${UUID.randomUUID().toString().take(8)}",
        bookingCode = makeBookingCode("AT"),
        customerId = customer.id,
        walkInName = customer.fullName,
        walkInMobile = customer.mobile,
        serviceId = service.id,
        serviceName = service.name,
        priceInr = service.priceInr,
        durationMinutes = service.durationMinutes,
        offerId = offer?.id,
        discountInr = discount,
        finalPriceInr = finalPrice,
        bookingDate = bookingDate,
        startTime = start24,
        endTime = end24,
        status = "pending",
        paymentMethod = paymentMethod,
        paymentStatus = paymentStatus,
        utrReference = if (paymentMethod == "upi") cleanUtr else null,
        rejectionReason = null,
        customerNote = customerNote?.trim()?.takeIf { it.isNotBlank() },
        requestedRescheduleDate = null,
        requestedRescheduleTime = null,
        isWalkIn = false,
        createdAt = nowIso(),
      )
      bookings.add(0, booking)
      payments.add(
        0,
        PaymentRecord(
          id = "pay-${booking.id}",
          bookingId = booking.id,
          customerId = customer.id,
          customerName = customer.fullName,
          amountInr = finalPrice,
          method = paymentMethod,
          status = paymentStatus,
          utrReference = booking.utrReference,
          verifiedAt = null,
          createdAt = booking.createdAt,
        )
      )
      notifyAdminsLocked(
        booking.id,
        "New Booking Request",
        "${customer.firstName} requested ${service.name} for ${SalonTimeAndValidation.friendlyDate(bookingDate)} at ${SalonTimeAndValidation.formatTime12(start24)} (${SalonTimeAndValidation.formatInr(finalPrice)}).",
        "new_booking",
      )
      persistLocked()
      booking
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
  ): Booking {
    ensureLoaded()
    return mutex.withLock {
      if (customerName.trim().length < 2) throw SalonRuleException("Please enter walk-in customer name.")
      val service = services.firstOrNull { it.id == serviceId }
        ?: throw SalonRuleException("Service not found.")
      val (start24, end24) = validateSlotRulesLocked(
        bookingDate = bookingDate,
        startTime = startTime,
        durationMinutes = service.durationMinutes,
        allowPastForWalkIn = true,
      )
      val payStatus = if (markPaid) "paid" else "unpaid"
      val booking = Booking(
        id = "bk-${UUID.randomUUID().toString().take(8)}",
        bookingCode = makeBookingCode("WK"),
        customerId = null,
        walkInName = customerName.trim(),
        walkInMobile = customerMobile.trim().takeIf { it.isNotBlank() },
        serviceId = service.id,
        serviceName = service.name,
        priceInr = service.priceInr,
        durationMinutes = service.durationMinutes,
        offerId = null,
        discountInr = 0,
        finalPriceInr = service.priceInr,
        bookingDate = bookingDate,
        startTime = start24,
        endTime = end24,
        status = "confirmed",
        paymentMethod = if (paymentMethod == "upi") "upi" else "cash",
        paymentStatus = payStatus,
        utrReference = null,
        rejectionReason = null,
        customerNote = null,
        requestedRescheduleDate = null,
        requestedRescheduleTime = null,
        isWalkIn = true,
        createdAt = nowIso(),
      )
      bookings.add(0, booking)
      payments.add(
        0,
        PaymentRecord(
          id = "pay-${booking.id}",
          bookingId = booking.id,
          customerId = null,
          customerName = customerName.trim(),
          amountInr = service.priceInr,
          method = booking.paymentMethod,
          status = payStatus,
          utrReference = null,
          verifiedAt = if (markPaid) nowIso() else null,
          createdAt = booking.createdAt,
        )
      )
      persistLocked()
      booking
    }
  }

  override suspend fun cancelBooking(userId: String, bookingId: String) {
    ensureLoaded()
    mutex.withLock {
      val idx = bookings.indexOfFirst { it.id == bookingId && it.customerId == userId }
      if (idx == -1) throw SalonRuleException("Booking not found.")
      val b = bookings[idx]
      if (b.status !in setOf("pending", "confirmed")) {
        throw SalonRuleException("This booking can no longer be cancelled.")
      }
      bookings[idx] = b.copy(status = "cancelled")
      notifyAdminsLocked(
        b.id,
        "Booking Cancelled",
        "Booking #${b.bookingCode} (${b.serviceName}) was cancelled by the customer.",
        "cancelled",
      )
      persistLocked()
    }
  }

  override suspend fun requestReschedule(userId: String, bookingId: String, newDate: String, newTime: String) {
    ensureLoaded()
    mutex.withLock {
      val idx = bookings.indexOfFirst { it.id == bookingId && it.customerId == userId }
      if (idx == -1) throw SalonRuleException("Booking not found.")
      val b = bookings[idx]
      if (b.status !in setOf("pending", "confirmed")) {
        throw SalonRuleException("Only pending or confirmed bookings can be rescheduled.")
      }
      validateSlotRulesLocked(newDate, newTime, b.durationMinutes, ignoreBookingId = b.id)
      val normTime = SalonTimeAndValidation.normalizeTime24(newTime)
      bookings[idx] = b.copy(requestedRescheduleDate = newDate, requestedRescheduleTime = normTime)
      notifyAdminsLocked(
        b.id,
        "Reschedule Request",
        "Booking #${b.bookingCode} requested ${SalonTimeAndValidation.friendlyDate(newDate)} at ${SalonTimeAndValidation.formatTime12(normTime)}.",
        "reschedule",
      )
      persistLocked()
    }
  }

  override suspend fun adminUpdateBooking(
    bookingId: String,
    newStatus: String,
    reason: String?,
    newDate: String?,
    newTime: String?,
  ) {
    ensureLoaded()
    mutex.withLock {
      val idx = bookings.indexOfFirst { it.id == bookingId }
      if (idx == -1) throw SalonRuleException("Booking not found.")
      val b = bookings[idx]

      if (newStatus == "reschedule") {
        if (newDate.isNullOrBlank() || newTime.isNullOrBlank()) {
          throw SalonRuleException("New date and time are required to reschedule.")
        }
        val (s24, e24) = validateSlotRulesLocked(newDate, newTime, b.durationMinutes, ignoreBookingId = b.id)
        bookings[idx] = b.copy(
          bookingDate = newDate,
          startTime = s24,
          endTime = e24,
          status = "confirmed",
          requestedRescheduleDate = null,
          requestedRescheduleTime = null,
        )
        notifyUserLocked(
          b.customerId,
          b.id,
          "Booking Rescheduled",
          "Your ${b.serviceName} is now on ${SalonTimeAndValidation.friendlyDate(newDate)} at ${SalonTimeAndValidation.formatTime12(s24)}.",
          "status_update",
        )
      } else {
        if (newStatus == "rejected" && reason.orEmpty().trim().length < 3) {
          throw SalonRuleException("Please provide a rejection reason.")
        }
        bookings[idx] = b.copy(
          status = newStatus,
          rejectionReason = if (newStatus == "rejected") reason?.trim() else b.rejectionReason,
        )
        val (title, msg) = when (newStatus) {
          "confirmed" -> "Booking Accepted" to "${shopSettings.shopName} accepted your ${b.serviceName} on ${SalonTimeAndValidation.friendlyDate(b.bookingDate)} at ${SalonTimeAndValidation.formatTime12(b.startTime)}."
          "rejected" -> "Booking Rejected" to "Reason: ${reason?.trim().orEmpty()}"
          "completed" -> "Visit Completed" to "Thank you for visiting ${shopSettings.shopName}!"
          "no_show" -> "Marked No-Show" to "You were marked as no-show for ${b.serviceName}."
          else -> "Booking Cancelled" to "Booking #${b.bookingCode} was cancelled."
        }
        notifyUserLocked(b.customerId, b.id, title, msg, "status_update")
      }
      persistLocked()
    }
  }

  override suspend fun adminVerifyPayment(bookingId: String, status: String) {
    ensureLoaded()
    mutex.withLock {
      val bIdx = bookings.indexOfFirst { it.id == bookingId }
      if (bIdx == -1) throw SalonRuleException("Booking not found.")
      val b = bookings[bIdx]
      bookings[bIdx] = b.copy(paymentStatus = status)

      val pIdx = payments.indexOfFirst { it.bookingId == bookingId }
      if (pIdx != -1) {
        payments[pIdx] = payments[pIdx].copy(
          status = status,
          verifiedAt = if (status == "paid") nowIso() else null,
        )
      }
      if (status == "paid") {
        notifyUserLocked(
          b.customerId,
          b.id,
          "Payment Confirmed",
          "Your payment of ${SalonTimeAndValidation.formatInr(b.finalPriceInr)} has been verified by ${shopSettings.shopName}.",
          "payment",
        )
      }
      persistLocked()
    }
  }

  // ---- NotificationRepository ----

  override suspend fun fetchNotifications(userId: String): List<AppNotification> {
    ensureLoaded()
    return mutex.withLock { notifications.filter { it.recipientId == userId } }
  }

  override suspend fun markRead(notificationId: String) {
    ensureLoaded()
    mutex.withLock {
      val idx = notifications.indexOfFirst { it.id == notificationId }
      if (idx != -1) {
        notifications[idx] = notifications[idx].copy(isRead = true)
        persistLocked()
      }
    }
  }

  override suspend fun markAllRead(userId: String) {
    ensureLoaded()
    mutex.withLock {
      for (i in notifications.indices) {
        if (notifications[i].recipientId == userId && !notifications[i].isRead) {
          notifications[i] = notifications[i].copy(isRead = true)
        }
      }
      persistLocked()
    }
  }

  // ---- SettingsRepository ----

  override suspend fun fetchShopSettings(): ShopSettings {
    ensureLoaded()
    return mutex.withLock { shopSettings }
  }

  override suspend fun saveShopSettings(settings: ShopSettings) {
    ensureLoaded()
    mutex.withLock {
      shopSettings = settings
      persistLocked()
    }
  }

  override suspend fun fetchWorkingHours(): List<WorkingHour> {
    ensureLoaded()
    return mutex.withLock { workingHours.sortedBy { it.dayOfWeek } }
  }

  override suspend fun saveWorkingHour(hour: WorkingHour) {
    ensureLoaded()
    mutex.withLock {
      val idx = workingHours.indexOfFirst { it.dayOfWeek == hour.dayOfWeek }
      if (idx != -1) workingHours[idx] = hour else workingHours.add(hour)
      persistLocked()
    }
  }

  override suspend fun fetchBlockedSlots(): List<BlockedSlot> {
    ensureLoaded()
    return mutex.withLock { blockedSlots.sortedBy { it.blockDate } }
  }

  override suspend fun addBlockedSlot(block: BlockedSlot) {
    ensureLoaded()
    mutex.withLock {
      blockedSlots.add(block.copy(id = "blk-${UUID.randomUUID().toString().take(8)}"))
      persistLocked()
    }
  }

  override suspend fun deleteBlockedSlot(id: String) {
    ensureLoaded()
    mutex.withLock {
      blockedSlots.removeAll { it.id == id }
      persistLocked()
    }
  }

  // ---- Lightweight JSON Serialization ----

  private fun encodeState(): String = JSONObject().apply {
    put("shopSettings", JSONObject().apply {
      put("shopName", shopSettings.shopName)
      put("ownerName", shopSettings.ownerName)
      put("ownerMobile", shopSettings.ownerMobile)
      put("upiId", shopSettings.upiId)
      put("upiPayeeName", shopSettings.upiPayeeName)
      put("timezone", shopSettings.timezone)
      put("slotIntervalMinutes", shopSettings.slotIntervalMinutes)
      put("cancellationWindowHours", shopSettings.cancellationWindowHours)
      put("address", shopSettings.address)
    })
    put("workingHours", JSONArray().apply {
      workingHours.forEach { h ->
        put(JSONObject().apply {
          put("dayOfWeek", h.dayOfWeek)
          put("dayName", h.dayName)
          put("isOpen", h.isOpen)
          put("openTime", h.openTime)
          put("closeTime", h.closeTime)
        })
      }
    })
    put("blockedSlots", JSONArray().apply {
      blockedSlots.forEach { b ->
        put(JSONObject().apply {
          put("id", b.id)
          put("blockDate", b.blockDate)
          put("isFullDay", b.isFullDay)
          put("startTime", b.startTime ?: JSONObject.NULL)
          put("endTime", b.endTime ?: JSONObject.NULL)
          put("reason", b.reason)
        })
      }
    })
    put("services", JSONArray().apply {
      services.forEach { s ->
        put(JSONObject().apply {
          put("id", s.id)
          put("name", s.name)
          put("category", s.category)
          put("description", s.description)
          put("durationMinutes", s.durationMinutes)
          put("priceInr", s.priceInr)
          put("imageKey", s.imageKey)
          put("isPopular", s.isPopular)
          put("isActive", s.isActive)
          put("sortOrder", s.sortOrder)
        })
      }
    })
    put("offers", JSONArray().apply {
      offers.forEach { o ->
        put(JSONObject().apply {
          put("id", o.id)
          put("title", o.title)
          put("subtitle", o.subtitle)
          put("discountPercent", o.discountPercent)
          put("validFrom", o.validFrom)
          put("validTo", o.validTo)
          put("serviceId", o.serviceId ?: JSONObject.NULL)
          put("isActive", o.isActive)
          put("code", o.code)
        })
      }
    })
    put("users", JSONArray().apply {
      users.forEach { u ->
        put(JSONObject().apply {
          put("id", u.id)
          put("fullName", u.fullName)
          put("firstName", u.firstName)
          put("mobile", u.mobile)
          put("email", u.email)
          put("role", u.role)
          put("themeMode", u.themeMode)
          put("accentColor", u.accentColor)
          put("notificationsEnabled", u.notificationsEnabled)
          put("createdAt", u.createdAt)
        })
      }
    })
    put("passwordHashes", JSONObject().apply {
      passwordHashes.forEach { (k, v) -> put(k, v) }
    })
    put("bookings", JSONArray().apply {
      bookings.forEach { b ->
        put(JSONObject().apply {
          put("id", b.id)
          put("bookingCode", b.bookingCode)
          put("customerId", b.customerId ?: JSONObject.NULL)
          put("walkInName", b.walkInName ?: JSONObject.NULL)
          put("walkInMobile", b.walkInMobile ?: JSONObject.NULL)
          put("serviceId", b.serviceId ?: JSONObject.NULL)
          put("serviceName", b.serviceName)
          put("priceInr", b.priceInr)
          put("durationMinutes", b.durationMinutes)
          put("offerId", b.offerId ?: JSONObject.NULL)
          put("discountInr", b.discountInr)
          put("finalPriceInr", b.finalPriceInr)
          put("bookingDate", b.bookingDate)
          put("startTime", b.startTime)
          put("endTime", b.endTime)
          put("status", b.status)
          put("paymentMethod", b.paymentMethod)
          put("paymentStatus", b.paymentStatus)
          put("utrReference", b.utrReference ?: JSONObject.NULL)
          put("rejectionReason", b.rejectionReason ?: JSONObject.NULL)
          put("customerNote", b.customerNote ?: JSONObject.NULL)
          put("requestedRescheduleDate", b.requestedRescheduleDate ?: JSONObject.NULL)
          put("requestedRescheduleTime", b.requestedRescheduleTime ?: JSONObject.NULL)
          put("isWalkIn", b.isWalkIn)
          put("createdAt", b.createdAt)
        })
      }
    })
    put("payments", JSONArray().apply {
      payments.forEach { p ->
        put(JSONObject().apply {
          put("id", p.id)
          put("bookingId", p.bookingId)
          put("customerId", p.customerId ?: JSONObject.NULL)
          put("customerName", p.customerName)
          put("amountInr", p.amountInr)
          put("method", p.method)
          put("status", p.status)
          put("utrReference", p.utrReference ?: JSONObject.NULL)
          put("verifiedAt", p.verifiedAt ?: JSONObject.NULL)
          put("createdAt", p.createdAt)
        })
      }
    })
    put("notifications", JSONArray().apply {
      notifications.forEach { n ->
        put(JSONObject().apply {
          put("id", n.id)
          put("recipientId", n.recipientId)
          put("bookingId", n.bookingId ?: JSONObject.NULL)
          put("title", n.title)
          put("message", n.message)
          put("type", n.type)
          put("isRead", n.isRead)
          put("createdAt", n.createdAt)
        })
      }
    })
  }.toString()

  private fun optNullable(o: JSONObject, key: String): String? =
    if (o.isNull(key)) null else o.optString(key).takeIf { it.isNotBlank() && it != "null" }

  private fun decodeState(raw: String) {
    val root = JSONObject(raw)
    root.optJSONObject("shopSettings")?.let { s ->
      shopSettings = ShopSettings(
        shopName = s.optString("shopName", "Atul Saloon"),
        ownerName = s.optString("ownerName", "Atul Tathe"),
        ownerMobile = s.optString("ownerMobile", "9028502770"),
        upiId = s.optString("upiId", "shahidmulani500@oksbi"),
        upiPayeeName = s.optString("upiPayeeName", "Atul Saloon"),
        timezone = s.optString("timezone", "Asia/Kolkata"),
        slotIntervalMinutes = s.optInt("slotIntervalMinutes", 30),
        cancellationWindowHours = s.optInt("cancellationWindowHours", 2),
        address = s.optString("address", "Daund, Pune, Maharashtra, Pin - 413801"),
      )
    }
    root.optJSONArray("workingHours")?.let { arr ->
      if (arr.length() > 0) {
        workingHours = (0 until arr.length()).map { i ->
          val o = arr.getJSONObject(i)
          WorkingHour(o.getInt("dayOfWeek"), o.optString("dayName"), o.optBoolean("isOpen", true), o.optString("openTime", "09:00"), o.optString("closeTime", "21:00"))
        }.toMutableList()
      }
    }
    root.optJSONArray("blockedSlots")?.let { arr ->
      blockedSlots = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        BlockedSlot(o.getString("id"), o.getString("blockDate"), o.optBoolean("isFullDay", true), optNullable(o, "startTime"), optNullable(o, "endTime"), o.optString("reason", "Closed"))
      }.toMutableList()
    }
    root.optJSONArray("services")?.let { arr ->
      if (arr.length() > 0) {
        services = (0 until arr.length()).map { i ->
          val o = arr.getJSONObject(i)
          SalonService(
            id = o.getString("id"),
            name = o.getString("name"),
            category = o.getString("category"),
            description = o.optString("description"),
            durationMinutes = o.getInt("durationMinutes"),
            priceInr = o.getInt("priceInr"),
            imageKey = o.optString("imageKey", "haircut"),
            isPopular = o.optBoolean("isPopular", false),
            isActive = o.optBoolean("isActive", true),
            sortOrder = o.optInt("sortOrder", i + 1),
          )
        }.toMutableList()
      }
    }
    root.optJSONArray("offers")?.let { arr ->
      offers = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        SalonOffer(
          id = o.getString("id"),
          title = o.getString("title"),
          subtitle = o.optString("subtitle"),
          discountPercent = o.getInt("discountPercent"),
          validFrom = o.getString("validFrom"),
          validTo = o.getString("validTo"),
          serviceId = optNullable(o, "serviceId"),
          isActive = o.optBoolean("isActive", true),
          code = o.optString("code", "ATUL20"),
        )
      }.toMutableList()
    }
    root.optJSONArray("users")?.let { arr ->
      if (arr.length() > 0) {
        users = (0 until arr.length()).map { i ->
          val o = arr.getJSONObject(i)
          UserProfile(
            id = o.getString("id"),
            fullName = o.getString("fullName"),
            firstName = o.optString("firstName", extractFirstName(o.getString("fullName"))),
            mobile = o.optString("mobile"),
            email = o.optString("email"),
            role = o.optString("role", "customer"),
            themeMode = o.optString("themeMode", "light"),
            accentColor = o.optString("accentColor", "#EE8E2E"),
            notificationsEnabled = o.optBoolean("notificationsEnabled", true),
            createdAt = o.optString("createdAt"),
          )
        }.toMutableList()
      }
    }
    root.optJSONObject("passwordHashes")?.let { obj ->
      val map = mutableMapOf<String, String>()
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        map[k] = obj.getString(k)
      }
      if (map.isNotEmpty()) passwordHashes = map
    }
    root.optJSONArray("bookings")?.let { arr ->
      bookings = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Booking(
          id = o.getString("id"),
          bookingCode = o.optString("bookingCode"),
          customerId = optNullable(o, "customerId"),
          walkInName = optNullable(o, "walkInName"),
          walkInMobile = optNullable(o, "walkInMobile"),
          serviceId = optNullable(o, "serviceId"),
          serviceName = o.optString("serviceName"),
          priceInr = o.optInt("priceInr"),
          durationMinutes = o.optInt("durationMinutes", 30),
          offerId = optNullable(o, "offerId"),
          discountInr = o.optInt("discountInr"),
          finalPriceInr = o.optInt("finalPriceInr"),
          bookingDate = o.optString("bookingDate"),
          startTime = o.optString("startTime"),
          endTime = o.optString("endTime"),
          status = o.optString("status", "pending"),
          paymentMethod = o.optString("paymentMethod", "cash"),
          paymentStatus = o.optString("paymentStatus", "unpaid"),
          utrReference = optNullable(o, "utrReference"),
          rejectionReason = optNullable(o, "rejectionReason"),
          customerNote = optNullable(o, "customerNote"),
          requestedRescheduleDate = optNullable(o, "requestedRescheduleDate"),
          requestedRescheduleTime = optNullable(o, "requestedRescheduleTime"),
          isWalkIn = o.optBoolean("isWalkIn", false),
          createdAt = o.optString("createdAt"),
        )
      }.toMutableList()
    }
    root.optJSONArray("payments")?.let { arr ->
      payments = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        PaymentRecord(
          id = o.getString("id"),
          bookingId = o.getString("bookingId"),
          customerId = optNullable(o, "customerId"),
          customerName = o.optString("customerName", "Customer"),
          amountInr = o.optInt("amountInr"),
          method = o.optString("method", "cash"),
          status = o.optString("status", "unpaid"),
          utrReference = optNullable(o, "utrReference"),
          verifiedAt = optNullable(o, "verifiedAt"),
          createdAt = o.optString("createdAt"),
        )
      }.toMutableList()
    }
    root.optJSONArray("notifications")?.let { arr ->
      notifications = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        AppNotification(
          id = o.getString("id"),
          recipientId = o.getString("recipientId"),
          bookingId = optNullable(o, "bookingId"),
          title = o.optString("title"),
          message = o.optString("message"),
          type = o.optString("type", "booking"),
          isRead = o.optBoolean("isRead", false),
          createdAt = o.optString("createdAt"),
        )
      }.toMutableList()
    }
  }
}
