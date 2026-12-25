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
 * Fallback offline/test repository store implementing the same 5 interfaces as [SupabaseSalonStore].
 * Contains zero hardcoded passwords, zero fake customers, and zero fake seed bookings.
 */
class LocalSalonStore(
  private val loadJson: (suspend () -> String?)? = null,
  private val saveJson: (suspend (String) -> Unit)? = null,
  private val loadSessionUserId: (suspend () -> String?)? = null,
  private val saveSessionUserId: (suspend (String?) -> Unit)? = null,
  seedUsers: List<UserProfile> = SampleCatalogData.defaultUsers(),
  seedPasswordPlaintext: Map<String, String> = emptyMap(),
) : AuthRepository, ServiceRepository, BookingRepository, NotificationRepository, SettingsRepository {

  private val mutex = Mutex()
  private var initialized = false

  private var shopSettings: ShopSettings = SampleCatalogData.defaultShopSettings()
  private var workingHours: MutableList<WorkingHour> = SampleCatalogData.defaultWorkingHours().toMutableList()
  private var blockedSlots: MutableList<BlockedSlot> = SampleCatalogData.defaultBlockedSlots().toMutableList()
  private var services: MutableList<SalonService> = SampleCatalogData.defaultServices().toMutableList()
  private var offers: MutableList<SalonOffer> = SampleCatalogData.defaultOffers().toMutableList()
  private var users: MutableList<UserProfile> = seedUsers.toMutableList()
  private var passwordHashes: MutableMap<String, String> = seedPasswordPlaintext
    .mapValues { (_, pass) -> hashPassword(pass) }
    .toMutableMap()
  private var bookings: MutableList<Booking> = SampleCatalogData.defaultBookings().toMutableList()
  private var payments: MutableList<PaymentRecord> = SampleCatalogData.defaultPayments(bookings).toMutableList()
  private var notifications: MutableList<AppNotification> = SampleCatalogData.defaultNotifications().toMutableList()
  private var auditLogs: MutableList<AdminAuditLog> = mutableListOf()
  private var errorLogs: MutableList<AppErrorLog> = mutableListOf()
  private var stylists: MutableList<Stylist> = SampleCatalogData.defaultStylists().toMutableList()
  private var galleryPhotos: MutableList<GalleryPhoto> = mutableListOf()
  private var reviews: MutableList<SalonReview> = mutableListOf()
  private var hairstylePreferences: MutableList<HairstylePreference> = mutableListOf()
  private var authAttemptCounts: MutableMap<String, Int> = mutableMapOf()
  private var authLockUntilMs: MutableMap<String, Long> = mutableMapOf()
  private var pushTokens: MutableMap<String, String> = mutableMapOf()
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
    val digest = MessageDigest.getInstance("SHA-256").digest("atul_salon_salt:$password".toByteArray())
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

  private fun appendAuditLocked(action: String, targetTable: String, targetId: String? = null, details: String = "") {
    val adminName = users.firstOrNull { it.id == currentUserId }?.fullName ?: "Atul Tathe"
    auditLogs.add(
      0,
      AdminAuditLog(
        id = "audit-${UUID.randomUUID().toString().take(8)}",
        adminName = adminName,
        action = action,
        targetTable = targetTable,
        targetId = targetId,
        detailsSummary = details,
        createdAt = nowIso(),
      )
    )
    if (auditLogs.size > 120) {
      auditLogs = auditLogs.take(120).toMutableList()
    }
  }

  private fun maxAttemptsFor(action: String): Int = when (action) {
    "admin_login", "otp" -> 5
    else -> 6
  }

  private fun checkLockLocked(identifier: String, action: String): AuthLockStatus {
    val key = "${action.lowercase()}:${identifier.trim().lowercase()}"
    val until = authLockUntilMs[key]
    val now = System.currentTimeMillis()
    if (until != null && until > now) {
      return AuthLockStatus(isLocked = true, remainingAttempts = 0, lockedUntil = nowIso())
    }
    if (until != null && until <= now) {
      authLockUntilMs.remove(key)
      authAttemptCounts.remove(key)
    }
    val used = authAttemptCounts[key] ?: 0
    val max = maxAttemptsFor(action)
    return AuthLockStatus(isLocked = false, remainingAttempts = (max - used).coerceAtLeast(0))
  }

  private fun recordAttemptLocked(identifier: String, action: String, success: Boolean): AuthLockStatus {
    val key = "${action.lowercase()}:${identifier.trim().lowercase()}"
    val max = maxAttemptsFor(action)
    if (success) {
      authAttemptCounts.remove(key)
      authLockUntilMs.remove(key)
      return AuthLockStatus(isLocked = false, remainingAttempts = max)
    }
    val used = (authAttemptCounts[key] ?: 0) + 1
    authAttemptCounts[key] = used
    return if (used >= max) {
      val lockMins = if (action == "admin_login" || action == "otp") 30L else 15L
      authLockUntilMs[key] = System.currentTimeMillis() + lockMins * 60_000L
      AuthLockStatus(isLocked = true, remainingAttempts = 0, lockedUntil = nowIso())
    } else {
      AuthLockStatus(isLocked = false, remainingAttempts = max - used)
    }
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

    if (SalonTimeAndValidation.isInLunchBreak(
        startTime24 = start24,
        durationMinutes = durationMinutes,
        lunchBreakEnabled = shopSettings.lunchBreakEnabled,
        lunchBreakStart = shopSettings.lunchBreakStart,
        lunchBreakEnd = shopSettings.lunchBreakEnd,
      )
    ) {
      throw SalonRuleException(
        SalonTimeAndValidation.lunchBreakMessage(shopSettings.lunchBreakStart, shopSettings.lunchBreakEnd)
      )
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
      throw SalonRuleException("This time slot overlaps an existing booking (${SalonTimeAndValidation.formatTime12(conflict.startTime)}–${SalonTimeAndValidation.formatTime12(conflict.endTime)}). Please pick another available slot.")
    }

    return start24 to end24
  }

  // ---- AuthRepository ----

  override suspend fun restoreSession(): Pair<AuthSession, UserProfile>? {
    ensureLoaded()
    return mutex.withLock {
      val uid = currentUserId ?: return@withLock null
      val profile = users.firstOrNull { it.id == uid && !it.isBlocked } ?: return@withLock null
      AuthSession("local-$uid", "local-refresh-$uid", uid, profile.email) to profile
    }
  }

  override suspend fun checkAuthLock(identifier: String, action: String): AuthLockStatus {
    ensureLoaded()
    return mutex.withLock { checkLockLocked(identifier, action) }
  }

  override suspend fun recordAuthAttempt(identifier: String, action: String, success: Boolean): AuthLockStatus {
    ensureLoaded()
    return mutex.withLock { recordAttemptLocked(identifier, action, success) }
  }

  override suspend fun signIn(
    identifier: String,
    password: String,
    isAdminLogin: Boolean,
  ): Pair<AuthSession, UserProfile> {
    ensureLoaded()
    val cleanId = identifier.trim()
    val normMobile = SalonTimeAndValidation.normalizeIndianMobile(cleanId)
    val isAdminAttempt = isAdminLogin || cleanId.equals("Atul2026", ignoreCase = true)
    val action = if (isAdminAttempt) "admin_login" else "login"

    return mutex.withLock {
      val lock = checkLockLocked(cleanId, action)
      if (lock.isLocked) {
        throw SalonRuleException("Too many failed login attempts. Try again later.")
      }

      if (!SalonTimeAndValidation.isValidPassword(password)) {
        val next = recordAttemptLocked(cleanId, action, false)
        throw SalonRuleException(
          if (next.isLocked) "Too many failed login attempts. Locked temporarily."
          else "Password must be at least 8 characters (${next.remainingAttempts} attempts left)."
        )
      }

      val user = users.firstOrNull {
        it.email.equals(cleanId, ignoreCase = true) ||
          it.mobile == cleanId ||
          (normMobile.length == 10 && it.mobile == normMobile) ||
          (!it.username.isNullOrBlank() && it.username.equals(cleanId, ignoreCase = true))
      }
      if (user == null) {
        recordAttemptLocked(cleanId, action, false)
        throw SalonRuleException("No account found for $cleanId.")
      }
      if (user.isBlocked) {
        throw SalonRuleException("Your account is restricted${user.blockedReason?.let { ": $it" } ?: "."}")
      }
      val expectedHash = passwordHashes[user.id]
      if (expectedHash != null && expectedHash != hashPassword(password)) {
        val next = recordAttemptLocked(cleanId, action, false)
        throw SalonRuleException(
          if (next.isLocked) "Too many failed attempts. Locked temporarily."
          else "Incorrect password (${next.remainingAttempts} attempts left)."
        )
      }
      if (isAdminAttempt && !user.isAdmin) {
        throw SalonRuleException("This account does not have Admin permissions.")
      }

      recordAttemptLocked(cleanId, action, true)
      currentUserId = user.id
      withContext(Dispatchers.IO) { runCatching { saveSessionUserId?.invoke(user.id) } }
      AuthSession("local-${user.id}", "local-refresh-${user.id}", user.id, user.email) to user
    }
  }

  override suspend fun signUp(fullName: String, mobile: String, email: String, password: String): Pair<AuthSession, UserProfile> {
    ensureLoaded()
    val cleanEmail = email.trim().lowercase()
    val cleanMobile = SalonTimeAndValidation.normalizeIndianMobile(mobile)
    if (!SalonTimeAndValidation.isValidName(fullName)) {
      throw SalonRuleException("Enter your full name.")
    }
    if (!SalonTimeAndValidation.isValidIndianMobile(cleanMobile)) {
      throw SalonRuleException("Enter a valid 10-digit Indian mobile number.")
    }
    if (!SalonTimeAndValidation.isValidEmail(cleanEmail)) {
      throw SalonRuleException("Enter a valid email address.")
    }
    if (!SalonTimeAndValidation.isValidPassword(password)) {
      throw SalonRuleException("Password must be at least 8 characters.")
    }
    return mutex.withLock {
      if (!shopSettings.registrationEnabled) {
        throw SalonRuleException("New customer registrations are temporarily paused by the salon administrator.")
      }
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
        role = "customer",
        phoneVerified = true,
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

  override suspend fun sendPasswordReset(email: String, redirectTo: String) {
    ensureLoaded()
    mutex.withLock {
      val exists = users.any { it.email.equals(email.trim(), ignoreCase = true) }
      if (!exists) throw SalonRuleException("No account found with that email address.")
    }
  }

  override suspend fun changePassword(userId: String, currentPassword: String, newPassword: String) {
    ensureLoaded()
    mutex.withLock {
      if (users.none { it.id == userId }) throw SalonRuleException("Account not found.")
      val expectedHash = passwordHashes[userId]
      if (expectedHash == null || expectedHash != hashPassword(currentPassword)) {
        throw SalonRuleException("Your current password is incorrect. Please try again.")
      }
      if (!SalonTimeAndValidation.isValidPassword(newPassword)) {
        throw SalonRuleException("Password must be at least 8 characters.")
      }
      passwordHashes[userId] = hashPassword(newPassword)
      persistLocked()
    }
  }

  suspend fun resetPasswordWithoutCurrentForRecovery(userId: String, newPassword: String) {
    ensureLoaded()
    mutex.withLock {
      if (users.none { it.id == userId }) throw SalonRuleException("Account not found.")
      passwordHashes[userId] = hashPassword(newPassword)
      persistLocked()
    }
  }

  override suspend fun updateEmail(userId: String, newEmail: String): EmailUpdateResult {
    ensureLoaded()
    val cleanEmail = newEmail.trim().lowercase()
    if (!SalonTimeAndValidation.isValidEmail(cleanEmail)) {
      throw SalonRuleException("Enter a valid email address.")
    }
    return mutex.withLock {
      val idx = users.indexOfFirst { it.id == userId }
      if (idx == -1) throw SalonRuleException("Profile not found.")
      val old = users[idx]
      if (old.email.equals(cleanEmail, ignoreCase = true)) {
        return@withLock EmailUpdateResult(profile = old, pendingConfirmationEmail = null)
      }
      if (users.any { it.id != userId && it.email.equals(cleanEmail, ignoreCase = true) }) {
        throw SalonRuleException("This email address is already registered to another account. Please use another email.")
      }
      val updated = old.copy(email = cleanEmail)
      users[idx] = updated
      persistLocked()
      EmailUpdateResult(profile = updated, pendingConfirmationEmail = null)
    }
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
    ensureLoaded()
    return mutex.withLock {
      val idx = users.indexOfFirst { it.id == userId }
      if (idx == -1) throw SalonRuleException("Profile not found.")
      val old = users[idx]
      val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: old.email
      val cleanMobile = SalonTimeAndValidation.normalizeIndianMobile(mobile).ifBlank { old.mobile }
      if (cleanEmail != old.email && !SalonTimeAndValidation.isValidEmail(cleanEmail)) {
        throw SalonRuleException("Enter a valid email address.")
      }
      if (cleanEmail != old.email && users.any { it.id != userId && it.email.equals(cleanEmail, ignoreCase = true) }) {
        throw SalonRuleException("This email address is already registered to another account.")
      }
      if (cleanMobile != old.mobile && users.any { it.id != userId && it.mobile == cleanMobile }) {
        throw SalonRuleException("This mobile number is already registered to another account.")
      }
      val updated = old.copy(
        fullName = fullName.trim(),
        firstName = extractFirstName(fullName),
        mobile = cleanMobile,
        email = cleanEmail,
        themeMode = themeMode ?: old.themeMode,
        accentColor = accentColor ?: old.accentColor,
        notificationsEnabled = notificationsEnabled ?: old.notificationsEnabled,
        preferredLanguage = preferredLanguage ?: old.preferredLanguage,
      )
      users[idx] = updated
      persistLocked()
      updated
    }
  }

  override suspend fun registerPushToken(platform: String, token: String) {
    ensureLoaded()
    mutex.withLock {
      val uid = currentUserId ?: return@withLock
      pushTokens[uid] = "$platform:$token"
    }
  }

  override suspend fun deleteAccount(userId: String) {
    ensureLoaded()
    mutex.withLock {
      users.removeAll { it.id == userId }
      passwordHashes.remove(userId)
      pushTokens.remove(userId)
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

  override suspend fun toggleUserBlock(userId: String, blocked: Boolean, reason: String?): UserProfile {
    ensureLoaded()
    return mutex.withLock {
      val idx = users.indexOfFirst { it.id == userId }
      if (idx == -1) throw SalonRuleException("Customer not found.")
      val target = users[idx]
      if (target.isAdmin) throw SalonRuleException("Admin accounts cannot be blocked here.")
      val updated = target.copy(
        isBlocked = blocked,
        blockedReason = if (blocked) reason?.trim()?.ifBlank { "Blocked by admin" } else null,
      )
      users[idx] = updated
      appendAuditLocked(
        action = if (blocked) "block_user" else "unblock_user",
        targetTable = "profiles",
        targetId = userId,
        details = "${updated.mobile} ${reason.orEmpty()}".trim(),
      )
      persistLocked()
      updated
    }
  }

  override suspend fun setUserRole(userId: String, role: String): UserProfile {
    ensureLoaded()
    val cleanRole = role.trim().lowercase()
    if (cleanRole !in setOf("customer", "admin")) {
      throw SalonRuleException("Invalid role.")
    }
    return mutex.withLock {
      val idx = users.indexOfFirst { it.id == userId }
      if (idx == -1) throw SalonRuleException("User not found.")
      if (userId == currentUserId && cleanRole != "admin") {
        throw SalonRuleException("You cannot remove admin access from your own account.")
      }
      val updated = users[idx].copy(role = cleanRole)
      users[idx] = updated
      appendAuditLocked(
        action = if (cleanRole == "admin") "promote_admin" else "demote_admin",
        targetTable = "profiles",
        targetId = userId,
        details = "${updated.mobile} -> $cleanRole",
      )
      persistLocked()
      updated
    }
  }

  override suspend fun createAdminAccount(
    fullName: String,
    mobile: String,
    email: String,
    password: String,
  ): UserProfile {
    ensureLoaded()
    val cleanEmail = email.trim().lowercase()
    val cleanMobile = SalonTimeAndValidation.normalizeIndianMobile(mobile)
    if (!SalonTimeAndValidation.isValidName(fullName)) {
      throw SalonRuleException("Enter a valid full name.")
    }
    if (!SalonTimeAndValidation.isValidIndianMobile(cleanMobile)) {
      throw SalonRuleException("Enter a valid 10-digit Indian mobile number.")
    }
    if (!SalonTimeAndValidation.isValidEmail(cleanEmail)) {
      throw SalonRuleException("Enter a valid email address.")
    }
    if (!SalonTimeAndValidation.isValidPassword(password)) {
      throw SalonRuleException("Password must be at least 8 characters.")
    }
    return mutex.withLock {
      if (users.any { it.email.equals(cleanEmail, ignoreCase = true) }) {
        throw SalonRuleException("An account with this email already exists.")
      }
      if (users.any { it.mobile == cleanMobile }) {
        throw SalonRuleException("This mobile number is already registered.")
      }
      val admin = UserProfile(
        id = "admin-${UUID.randomUUID().toString().take(8)}",
        fullName = fullName.trim(),
        firstName = extractFirstName(fullName),
        mobile = cleanMobile,
        email = cleanEmail,
        role = "admin",
        phoneVerified = true,
        createdAt = nowIso(),
      )
      users.add(admin)
      passwordHashes[admin.id] = hashPassword(password)
      appendAuditLocked(
        action = "create_admin",
        targetTable = "profiles",
        targetId = admin.id,
        details = "${admin.fullName} (${admin.mobile})",
      )
      persistLocked()
      admin
    }
  }

  override suspend fun fetchAuditLogs(): List<AdminAuditLog> {
    ensureLoaded()
    return mutex.withLock { auditLogs.toList() }
  }

  override suspend fun fetchErrorLogs(): List<AppErrorLog> {
    ensureLoaded()
    return mutex.withLock { errorLogs.toList() }
  }

  override suspend fun logError(screen: String, message: String, stackTrace: String) {
    ensureLoaded()
    mutex.withLock {
      errorLogs.add(
        0,
        AppErrorLog(
          id = "err-${UUID.randomUUID().toString().take(8)}",
          platform = "android",
          screen = screen,
          errorMessage = message.take(400),
          stackTrace = stackTrace.take(1500),
          appVersion = "1.0",
          createdAt = nowIso(),
        ),
      )
      if (errorLogs.size > 50) errorLogs.removeAt(errorLogs.lastIndex)
    }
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
        val created = service.copy(id = "svc-${UUID.randomUUID().toString().take(8)}", sortOrder = services.size + 1)
        services.add(created)
        appendAuditLocked("insert_services", "services", created.id, "${created.name} ₹${created.priceInr}")
      } else {
        val idx = services.indexOfFirst { it.id == service.id }
        if (idx != -1) services[idx] = service else services.add(service)
        appendAuditLocked("update_services", "services", service.id, "${service.name} ₹${service.priceInr}")
      }
      persistLocked()
      services.sortedWith(compareBy({ it.sortOrder }, { it.name }))
    }
  }

  override suspend fun deleteService(serviceId: String): List<SalonService> {
    ensureLoaded()
    return mutex.withLock {
      services.removeAll { it.id == serviceId }
      appendAuditLocked("delete_services", "services", serviceId)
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
        val created = offer.copy(id = "offer-${UUID.randomUUID().toString().take(8)}")
        offers.add(0, created)
        appendAuditLocked("insert_offers", "offers", created.id, created.title)
      } else {
        val idx = offers.indexOfFirst { it.id == offer.id }
        if (idx != -1) offers[idx] = offer else offers.add(offer)
        appendAuditLocked("update_offers", "offers", offer.id, offer.title)
      }
      persistLocked()
      offers.toList()
    }
  }

  override suspend fun deleteOffer(offerId: String): List<SalonOffer> {
    ensureLoaded()
    return mutex.withLock {
      offers.removeAll { it.id == offerId }
      appendAuditLocked("delete_offers", "offers", offerId)
      persistLocked()
      offers.toList()
    }
  }

  override suspend fun fetchStylists(includeInactive: Boolean): List<Stylist> {
    ensureLoaded()
    return mutex.withLock { stylists.filter { includeInactive || it.isActive }.sortedBy { it.sortOrder } }
  }

  override suspend fun upsertStylist(stylist: Stylist, isNew: Boolean): List<Stylist> {
    ensureLoaded()
    return mutex.withLock {
      if (isNew || stylist.id.isBlank()) {
        val created = stylist.copy(id = "sty-${UUID.randomUUID().toString().take(8)}", sortOrder = stylists.size + 1)
        stylists.add(created)
      } else {
        val idx = stylists.indexOfFirst { it.id == stylist.id }
        if (idx != -1) stylists[idx] = stylist else stylists.add(stylist)
      }
      persistLocked()
      stylists.sortedBy { it.sortOrder }
    }
  }

  override suspend fun deleteStylist(stylistId: String): List<Stylist> {
    ensureLoaded()
    return mutex.withLock {
      stylists.removeAll { it.id == stylistId }
      persistLocked()
      stylists.sortedBy { it.sortOrder }
    }
  }

  override suspend fun fetchGalleryPhotos(includeInactive: Boolean): List<GalleryPhoto> {
    ensureLoaded()
    return mutex.withLock { galleryPhotos.filter { includeInactive || it.isActive } }
  }

  override suspend fun upsertGalleryPhoto(photo: GalleryPhoto, isNew: Boolean): List<GalleryPhoto> {
    ensureLoaded()
    return mutex.withLock {
      if (isNew || photo.id.isBlank()) {
        galleryPhotos.add(0, photo.copy(id = "gal-${UUID.randomUUID().toString().take(8)}", createdAt = nowIso()))
      } else {
        val idx = galleryPhotos.indexOfFirst { it.id == photo.id }
        if (idx != -1) galleryPhotos[idx] = photo else galleryPhotos.add(0, photo)
      }
      persistLocked()
      galleryPhotos.toList()
    }
  }

  override suspend fun deleteGalleryPhoto(photoId: String): List<GalleryPhoto> {
    ensureLoaded()
    return mutex.withLock {
      galleryPhotos.removeAll { it.id == photoId }
      persistLocked()
      galleryPhotos.toList()
    }
  }

  override suspend fun fetchReviews(includeHidden: Boolean): List<SalonReview> {
    ensureLoaded()
    return mutex.withLock {
      reviews.filter { includeHidden || (it.approvalStatus == "approved" && it.isVisible) }
    }
  }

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
  ): SalonReview {
    ensureLoaded()
    return mutex.withLock {
      if (rating !in 1..5) throw SalonRuleException("Rating must be between 1 and 5 stars.")
      if (comment.trim().length < 3) throw SalonRuleException("Please enter your review comment.")
      val b = if (bookingId.isNotBlank()) {
        bookings.firstOrNull { it.id == bookingId && it.customerId == customerId }
          ?: throw SalonRuleException("Booking not found.")
      } else {
        bookings.firstOrNull { it.customerId == customerId && it.status == "completed" }
          ?: throw SalonRuleException("Only completed bookings can be reviewed.")
      }
      if (b.status != "completed") {
        throw SalonRuleException("Only completed bookings can be reviewed.")
      }
      if (bookingId.isNotBlank() && reviews.any { it.bookingId == bookingId }) {
        throw SalonRuleException("You have already submitted feedback for this booking.")
      }
      val resolvedServiceName = serviceName.trim().ifBlank { b.serviceName }
      val resolvedStylistName = stylistName.trim().ifBlank { b.stylistName }
      val rev = SalonReview(
        id = "rev-${UUID.randomUUID().toString().take(8)}",
        bookingId = bookingId.takeIf { it.isNotBlank() },
        customerId = customerId,
        customerName = customerName,
        rating = rating,
        comment = comment.trim(),
        approvalStatus = "pending",
        isVisible = true,
        serviceId = serviceId ?: b.serviceId,
        serviceName = resolvedServiceName,
        stylistName = resolvedStylistName,
        serviceExperience = serviceExperience.trim(),
        stylistRating = stylistRating?.takeIf { it in 1..5 },
        suggestions = suggestions.trim(),
        moderationNote = null,
        createdAt = nowIso(),
        updatedAt = nowIso(),
      )
      reviews.add(0, rev)
      val bIdx = bookings.indexOfFirst { it.id == b.id }
      if (bIdx != -1) bookings[bIdx] = bookings[bIdx].copy(hasReview = true)
      notifyAdminsLocked(b.id, "New Customer Review Pending", "$customerName left a $rating-star review awaiting approval.", "review_moderation")
      persistLocked()
      rev
    }
  }

  override suspend fun moderateReview(
    reviewId: String,
    approvalStatus: String,
    isVisible: Boolean?,
    moderationNote: String?,
  ): List<SalonReview> {
    ensureLoaded()
    val cleanStatus = approvalStatus.trim().lowercase()
    if (cleanStatus !in setOf("pending", "approved", "rejected")) {
      throw SalonRuleException("Invalid moderation status.")
    }
    return mutex.withLock {
      val idx = reviews.indexOfFirst { it.id == reviewId }
      if (idx == -1) throw SalonRuleException("Review not found.")
      val old = reviews[idx]
      val nextVisible = isVisible ?: if (cleanStatus == "rejected") false else old.isVisible
      reviews[idx] = old.copy(
        approvalStatus = cleanStatus,
        isVisible = nextVisible,
        moderationNote = moderationNote?.trim()?.takeIf { it.isNotBlank() },
        updatedAt = nowIso(),
      )
      appendAuditLocked("moderate_review_$cleanStatus", "reviews", reviewId, old.customerName)
      persistLocked()
      reviews.toList()
    }
  }

  override suspend fun deleteReview(reviewId: String): List<SalonReview> {
    ensureLoaded()
    return mutex.withLock {
      reviews.removeAll { it.id == reviewId }
      persistLocked()
      reviews.toList()
    }
  }

  override suspend fun toggleReviewVisibility(reviewId: String, isVisible: Boolean): List<SalonReview> {
    ensureLoaded()
    return mutex.withLock {
      val idx = reviews.indexOfFirst { it.id == reviewId }
      if (idx != -1) reviews[idx] = reviews[idx].copy(isVisible = isVisible, updatedAt = nowIso())
      persistLocked()
      reviews.toList()
    }
  }

  override suspend fun fetchHairstylePreferences(userId: String): List<HairstylePreference> {
    ensureLoaded()
    return mutex.withLock { hairstylePreferences.filter { it.customerId == userId } }
  }

  override suspend fun saveHairstylePreference(
    customerId: String,
    faceShape: String,
    selectedHairstyle: String,
    recommendedServiceId: String?,
    notes: String,
  ): HairstylePreference {
    ensureLoaded()
    return mutex.withLock {
      val pref = HairstylePreference(
        id = "pref-${UUID.randomUUID().toString().take(8)}",
        customerId = customerId,
        faceShape = faceShape.trim(),
        selectedHairstyle = selectedHairstyle.trim(),
        recommendedServiceId = recommendedServiceId,
        hairstyleNotes = notes.trim(),
        isFavorite = true,
        createdAt = nowIso(),
      )
      hairstylePreferences.add(0, pref)
      persistLocked()
      pref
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
    serviceIds: List<String>,
    stylistId: String?,
    stylistName: String,
    selectedHairstyle: String?,
    hairstyleNotes: String?,
  ): Booking {
    ensureLoaded()
    return mutex.withLock {
      val latestUser = users.firstOrNull { it.id == customer.id } ?: customer
      if (latestUser.isBlocked) {
        throw SalonRuleException("Your account is restricted. Contact Atul Salon.")
      }
      val requestedIds = serviceIds.ifEmpty { listOf(serviceId) }.distinct()
      val selectedServices = services.filter { it.id in requestedIds && it.isActive }
      if (selectedServices.isEmpty()) {
        throw SalonRuleException("Selected service is unavailable.")
      }
      val totalPrice = selectedServices.sumOf { it.priceInr }
      val totalDuration = selectedServices.sumOf { it.durationMinutes }
      val combinedName = selectedServices.joinToString(" + ") { it.name }
      val (start24, end24) = validateSlotRulesLocked(bookingDate, startTime, totalDuration)

      val offer = if (!offerId.isNullOrBlank()) {
        offers.firstOrNull {
          it.id == offerId && it.isActive &&
            bookingDate >= it.validFrom && bookingDate <= it.validTo &&
            (it.serviceId == null || it.serviceId in requestedIds)
        }
      } else null
      val (discount, finalPrice) = SalonTimeAndValidation.computeDiscountedPrice(totalPrice, offer)

      val cleanUtr = utrReference?.trim()?.takeIf { it.isNotBlank() }
      val paymentStatus = if (paymentMethod == "upi") {
        if (cleanUtr == null || !SalonTimeAndValidation.isValidUtr(cleanUtr)) {
          throw SalonRuleException("Enter a valid UPI UTR / transaction reference (at least 6 characters).")
        }
        "verification_pending" // Never auto-mark UPI as paid
      } else "unpaid"

      val resolvedStylistName = if (!stylistId.isNullOrBlank()) {
        stylists.firstOrNull { it.id == stylistId }?.name ?: stylistName
      } else "Any Stylist"

      val booking = Booking(
        id = "bk-${UUID.randomUUID().toString().take(8)}",
        bookingCode = makeBookingCode("AT"),
        customerId = customer.id,
        walkInName = customer.fullName,
        walkInMobile = customer.mobile,
        serviceId = selectedServices.first().id,
        serviceName = combinedName,
        priceInr = totalPrice,
        durationMinutes = totalDuration,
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
        stylistId = stylistId,
        stylistName = resolvedStylistName,
        serviceIds = requestedIds,
        selectedHairstyle = selectedHairstyle?.trim()?.takeIf { it.isNotBlank() },
        hairstyleNotes = hairstyleNotes?.trim()?.takeIf { it.isNotBlank() },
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
        "${customer.firstName} requested ${booking.serviceName} for ${SalonTimeAndValidation.friendlyDate(bookingDate)} at ${SalonTimeAndValidation.formatTime12(start24)} (${SalonTimeAndValidation.formatInr(finalPrice)}).",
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
      if (b.status == "confirmed" && !SalonTimeAndValidation.isAtLeastHoursAhead(b.bookingDate, b.startTime, shopSettings.cancellationWindowHours)) {
        throw SalonRuleException("Confirmed bookings can only be cancelled up to ${shopSettings.cancellationWindowHours} hours before the slot.")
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
      if (b.status == "confirmed" && !SalonTimeAndValidation.isAtLeastHoursAhead(b.bookingDate, b.startTime, shopSettings.cancellationWindowHours)) {
        throw SalonRuleException("Confirmed bookings can only be rescheduled up to ${shopSettings.cancellationWindowHours} hours before the slot.")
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
      appendAuditLocked("booking_$newStatus", "bookings", b.id, b.bookingCode)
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
      appendAuditLocked("update_shop_settings", "shop_settings", "1", settings.address)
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
      appendAuditLocked("update_working_hours", "working_hours", hour.dayOfWeek.toString(), hour.dayName)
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
      val created = block.copy(id = "blk-${UUID.randomUUID().toString().take(8)}")
      blockedSlots.add(created)
      appendAuditLocked("insert_holidays_blocked_slots", "holidays_blocked_slots", created.id, created.blockDate)
      persistLocked()
    }
  }

  override suspend fun deleteBlockedSlot(id: String) {
    ensureLoaded()
    mutex.withLock {
      blockedSlots.removeAll { it.id == id }
      appendAuditLocked("delete_holidays_blocked_slots", "holidays_blocked_slots", id)
      persistLocked()
    }
  }

  // ---- JSON Serialization ----

  private fun encodeState(): String = JSONObject().apply {
    put("shopSettings", JSONObject().apply {
      put("shopName", shopSettings.shopName)
      put("ownerName", shopSettings.ownerName)
      put("ownerMobile", shopSettings.ownerMobile)
      put("whatsappNumber", shopSettings.whatsappNumber)
      put("contactEmail", shopSettings.contactEmail)
      put("upiId", shopSettings.upiId)
      put("upiPayeeName", shopSettings.upiPayeeName)
      put("timezone", shopSettings.timezone)
      put("slotIntervalMinutes", shopSettings.slotIntervalMinutes)
      put("cancellationWindowHours", shopSettings.cancellationWindowHours)
      put("rescheduleWindowHours", shopSettings.rescheduleWindowHours)
      put("maxAdvanceDays", shopSettings.maxAdvanceDays)
      put("address", shopSettings.address)
      put("salonDescription", shopSettings.salonDescription)
      put("salonLogoUrl", shopSettings.salonLogoUrl)
      put("mapsUrl", shopSettings.mapsUrl)
      put("directionsInfo", shopSettings.directionsInfo)
      put("lunchBreakEnabled", shopSettings.lunchBreakEnabled)
      put("lunchBreakStart", shopSettings.lunchBreakStart)
      put("lunchBreakEnd", shopSettings.lunchBreakEnd)
      put("lunchBreakLabel", shopSettings.lunchBreakLabel)
      put("weeklyHolidayNote", shopSettings.weeklyHolidayNote)
      put("cashEnabled", shopSettings.cashEnabled)
      put("upiEnabled", shopSettings.upiEnabled)
      put("paymentInstructions", shopSettings.paymentInstructions)
      put("defaultLanguage", shopSettings.defaultLanguage)
      put("registrationEnabled", shopSettings.registrationEnabled)
      put("notificationsEnabled", shopSettings.notificationsEnabled)
      put("latestAppVersion", shopSettings.latestAppVersion)
      put("minAppVersion", shopSettings.minAppVersion)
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
          put("photoUrl", s.photoUrl ?: JSONObject.NULL)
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
          put("username", u.username ?: JSONObject.NULL)
          put("role", u.role)
          put("themeMode", u.themeMode)
          put("accentColor", u.accentColor)
          put("notificationsEnabled", u.notificationsEnabled)
          put("preferredLanguage", u.preferredLanguage)
          put("phoneVerified", u.phoneVerified)
          put("isBlocked", u.isBlocked)
          put("blockedReason", u.blockedReason ?: JSONObject.NULL)
          put("createdAt", u.createdAt)
          put("avatarUrl", u.avatarUrl ?: JSONObject.NULL)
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
          put("selectedHairstyle", b.selectedHairstyle ?: JSONObject.NULL)
          put("hairstyleNotes", b.hairstyleNotes ?: JSONObject.NULL)
          put("hasReview", b.hasReview)
          put("stylistId", b.stylistId ?: JSONObject.NULL)
          put("stylistName", b.stylistName)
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
    put("reviews", JSONArray().apply {
      reviews.forEach { r ->
        put(JSONObject().apply {
          put("id", r.id)
          put("bookingId", r.bookingId ?: JSONObject.NULL)
          put("customerId", r.customerId)
          put("customerName", r.customerName)
          put("rating", r.rating)
          put("comment", r.comment)
          put("approvalStatus", r.approvalStatus)
          put("isVisible", r.isVisible)
          put("serviceId", r.serviceId ?: JSONObject.NULL)
          put("serviceName", r.serviceName)
          put("stylistName", r.stylistName)
          put("serviceExperience", r.serviceExperience)
          put("stylistRating", r.stylistRating ?: JSONObject.NULL)
          put("suggestions", r.suggestions)
          put("moderationNote", r.moderationNote ?: JSONObject.NULL)
          put("createdAt", r.createdAt)
          put("updatedAt", r.updatedAt)
        })
      }
    })
    put("hairstylePreferences", JSONArray().apply {
      hairstylePreferences.forEach { p ->
        put(JSONObject().apply {
          put("id", p.id)
          put("customerId", p.customerId)
          put("faceShape", p.faceShape)
          put("selectedHairstyle", p.selectedHairstyle)
          put("recommendedServiceId", p.recommendedServiceId ?: JSONObject.NULL)
          put("hairstyleNotes", p.hairstyleNotes)
          put("isFavorite", p.isFavorite)
          put("createdAt", p.createdAt)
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
        shopName = s.optString("shopName", "Atul Salon"),
        ownerName = s.optString("ownerName", "Atul Tathe"),
        ownerMobile = s.optString("ownerMobile", "9028502770"),
        whatsappNumber = s.optString("whatsappNumber", s.optString("ownerMobile", "9028502770")),
        contactEmail = s.optString("contactEmail", ""),
        upiId = s.optString("upiId", "shahidmulani500@oksbi"),
        upiPayeeName = s.optString("upiPayeeName", "Atul Salon"),
        timezone = s.optString("timezone", "Asia/Kolkata"),
        slotIntervalMinutes = s.optInt("slotIntervalMinutes", 30),
        cancellationWindowHours = s.optInt("cancellationWindowHours", 2),
        rescheduleWindowHours = s.optInt("rescheduleWindowHours", 2),
        maxAdvanceDays = s.optInt("maxAdvanceDays", 30),
        address = s.optString("address", "Hutatma Chowk, Daund, Pune - 413801"),
        salonDescription = s.optString("salonDescription", ""),
        salonLogoUrl = s.optString("salonLogoUrl", ""),
        mapsUrl = s.optString("mapsUrl", ""),
        directionsInfo = s.optString("directionsInfo", ""),
        lunchBreakEnabled = s.optBoolean("lunchBreakEnabled", true),
        lunchBreakStart = s.optString("lunchBreakStart", SalonTimeAndValidation.DEFAULT_LUNCH_START).ifBlank { SalonTimeAndValidation.DEFAULT_LUNCH_START },
        lunchBreakEnd = s.optString("lunchBreakEnd", SalonTimeAndValidation.DEFAULT_LUNCH_END).ifBlank { SalonTimeAndValidation.DEFAULT_LUNCH_END },
        lunchBreakLabel = s.optString("lunchBreakLabel", SalonTimeAndValidation.DEFAULT_LUNCH_BANNER).ifBlank { SalonTimeAndValidation.DEFAULT_LUNCH_BANNER },
        weeklyHolidayNote = s.optString("weeklyHolidayNote", ""),
        cashEnabled = s.optBoolean("cashEnabled", true),
        upiEnabled = s.optBoolean("upiEnabled", true),
        paymentInstructions = s.optString("paymentInstructions", ""),
        defaultLanguage = s.optString("defaultLanguage", "en").ifBlank { "en" },
        registrationEnabled = s.optBoolean("registrationEnabled", true),
        notificationsEnabled = s.optBoolean("notificationsEnabled", true),
        latestAppVersion = s.optString("latestAppVersion", "1.0"),
        minAppVersion = s.optString("minAppVersion", "1.0"),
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
            photoUrl = optNullable(o, "photoUrl"),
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
          code = o.optString("code", "ATUL"),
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
            username = optNullable(o, "username"),
            role = o.optString("role", "customer"),
            themeMode = o.optString("themeMode", "system"),
            accentColor = o.optString("accentColor", "#D49A3A"),
            notificationsEnabled = o.optBoolean("notificationsEnabled", true),
            preferredLanguage = o.optString("preferredLanguage", "en"),
            phoneVerified = o.optBoolean("phoneVerified", false),
            isBlocked = o.optBoolean("isBlocked", false),
            blockedReason = optNullable(o, "blockedReason"),
            createdAt = o.optString("createdAt"),
            avatarUrl = optNullable(o, "avatarUrl"),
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
          selectedHairstyle = optNullable(o, "selectedHairstyle"),
          hairstyleNotes = optNullable(o, "hairstyleNotes"),
          hasReview = o.optBoolean("hasReview", false),
          stylistId = optNullable(o, "stylistId"),
          stylistName = o.optString("stylistName", "Any Stylist").ifBlank { "Any Stylist" },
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
    root.optJSONArray("reviews")?.let { arr ->
      reviews = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        SalonReview(
          id = o.getString("id"),
          bookingId = optNullable(o, "bookingId"),
          customerId = o.getString("customerId"),
          customerName = o.optString("customerName", "Customer"),
          rating = o.optInt("rating", 5),
          comment = o.optString("comment", ""),
          approvalStatus = o.optString("approvalStatus", "pending").ifBlank { "pending" },
          isVisible = o.optBoolean("isVisible", true),
          serviceId = optNullable(o, "serviceId"),
          serviceName = o.optString("serviceName", ""),
          stylistName = o.optString("stylistName", ""),
          serviceExperience = o.optString("serviceExperience", ""),
          stylistRating = if (o.has("stylistRating") && !o.isNull("stylistRating")) o.optInt("stylistRating").takeIf { it in 1..5 } else null,
          suggestions = o.optString("suggestions", ""),
          moderationNote = optNullable(o, "moderationNote"),
          createdAt = o.optString("createdAt", ""),
          updatedAt = o.optString("updatedAt", ""),
        )
      }.toMutableList()
    }
    root.optJSONArray("hairstylePreferences")?.let { arr ->
      hairstylePreferences = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        HairstylePreference(
          id = o.getString("id"),
          customerId = o.getString("customerId"),
          faceShape = o.optString("faceShape", ""),
          selectedHairstyle = o.optString("selectedHairstyle", ""),
          recommendedServiceId = optNullable(o, "recommendedServiceId"),
          hairstyleNotes = o.optString("hairstyleNotes", ""),
          isFavorite = o.optBoolean("isFavorite", true),
          createdAt = o.optString("createdAt", ""),
        )
      }.toMutableList()
    }
  }
}
