package com.example.data

import com.example.model.AdminAuditLog
import com.example.model.AppErrorLog
import com.example.model.AppNotification
import com.example.model.AuthLockStatus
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
import com.example.model.UserProfile
import com.example.model.WorkingHour
import com.example.util.SalonTimeAndValidation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class SupabaseApiException(
  message: String,
  val code: Int = 0,
  val errorCode: String? = null,
) : Exception(message)

/**
 * Real Supabase Auth + PostgREST + RPC + Realtime WebSocket client using OkHttp and org.json.
 * No hardcoded passwords, no service_role key on client, zero mock fallbacks.
 */
class SupabaseClient {

  private val jsonType = "application/json; charset=utf-8".toMediaType()
  private val http = OkHttpClient.Builder()
    .retryOnConnectionFailure(true)
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .writeTimeout(20, TimeUnit.SECONDS)
    .build()

  @Volatile
  private var activeWebSocket: WebSocket? = null

  private fun requireConfigured() {
    if (!SupabaseConfig.isConfigured) {
      throw SupabaseApiException(
        "Supabase is not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets."
      )
    }
  }

  private fun baseRequestBuilder(path: String, accessToken: String? = null): Request.Builder {
    val fullUrl = "${SupabaseConfig.url}$path"
    val bearer = accessToken?.takeIf { it.isNotBlank() } ?: SupabaseConfig.anonKey
    return Request.Builder()
      .url(fullUrl)
      .addHeader("apikey", SupabaseConfig.anonKey)
      .addHeader("Authorization", "Bearer $bearer")
      .addHeader("Accept", "application/json")
  }

  private suspend fun executeJson(request: Request, retries: Int = 1): String = withContext(Dispatchers.IO) {
    var lastError: Exception? = null
    for (attempt in 0..retries) {
      try {
        return@withContext http.newCall(request).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          val contentType = resp.header("Content-Type").orEmpty()
          val trimmed = body.trimStart()
          if (contentType.contains("text/html", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true) ||
            trimmed.startsWith("<!doctype", ignoreCase = true)
          ) {
            throw SupabaseApiException(
              "SUPABASE_URL returned an HTML page instead of API data. Use https://<project-ref>.supabase.co in AI Studio Secrets.",
              resp.code,
            )
          }
          if (!resp.isSuccessful) {
            throw SupabaseApiException(
              message = extractErrorMessage(body, resp.code),
              code = resp.code,
              errorCode = extractErrorCode(body),
            )
          }
          body
        }
      } catch (e: SupabaseApiException) {
        if (e.code in 500..599 && attempt < retries) {
          lastError = e
          continue
        }
        throw e
      } catch (e: Exception) {
        lastError = e
        if (attempt >= retries) throw e
      }
    }
    throw lastError ?: SupabaseApiException("Network request failed.")
  }

  private fun extractErrorCode(body: String): String? {
    if (body.isBlank()) return null
    return runCatching {
      val json = JSONObject(body)
      json.optString("code").takeIf { it.isNotBlank() && it != "null" }
        ?: json.optString("error_code").takeIf { it.isNotBlank() && it != "null" }
    }.getOrNull()
  }

  private fun extractErrorMessage(body: String, code: Int): String {
    if (body.isBlank()) return "Request failed (HTTP $code)."
    return runCatching {
      val json = JSONObject(body)
      json.optString("msg").takeIf { it.isNotBlank() }
        ?: json.optString("error_description").takeIf { it.isNotBlank() }
        ?: json.optString("message").takeIf { it.isNotBlank() }
        ?: json.optString("details").takeIf { it.isNotBlank() }
        ?: json.optString("error").takeIf { it.isNotBlank() }
        ?: "Request failed (HTTP $code)."
    }.getOrElse { "Request failed (HTTP $code)." }
  }

  private fun mapBookingError(e: SupabaseApiException): SupabaseApiException {
    val raw = e.message.orEmpty()
    val friendly = when {
      raw.contains("gen_random_bytes", ignoreCase = true) ||
        raw.contains("42883", ignoreCase = true) ||
        raw.contains("does not exist", ignoreCase = true) ||
        raw.contains("schema cache", ignoreCase = true) ||
        raw.contains("PGRST", ignoreCase = true) ||
        raw.contains("SQL", ignoreCase = true) ->
        "Unable to complete your booking right now. Please try again later."
      raw.contains("exclusion_violation", ignoreCase = true) ||
        raw.contains("no_overlapping_active_bookings", ignoreCase = true) ||
        raw.contains("already been booked", ignoreCase = true) ||
        raw.contains("just reserved", ignoreCase = true) ||
        raw.contains("overlaps", ignoreCase = true) ->
        "This appointment slot has already been booked. Please pick another available slot."
      raw.contains("duplicate key", ignoreCase = true) ||
        raw.contains("unique constraint", ignoreCase = true) ||
        raw.contains("booking_code", ignoreCase = true) ->
        "Unable to complete your booking. Please try again."
      else -> raw.ifBlank { "Unable to complete your booking. Please try again." }
    }
    android.util.Log.e("AtulSalonBooking", "Booking RPC failed (${e.code}): $raw")
    return SupabaseApiException(friendly, e.code)
  }

  // ---- AUTH & SECURITY ----

  suspend fun checkAuthLockStatus(identifier: String, action: String): AuthLockStatus {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_identifier", identifier.trim())
      put("p_action", action)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/check_auth_lock_status")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val obj = JSONObject(executeJson(req))
    return AuthLockStatus(
      isLocked = obj.optBoolean("is_locked", false),
      remainingAttempts = obj.optInt("remaining_attempts", 5),
      lockedUntil = obj.optString("locked_until").takeIf { it.isNotBlank() && it != "null" },
    )
  }

  suspend fun recordAuthAttempt(identifier: String, action: String, success: Boolean): AuthLockStatus {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_identifier", identifier.trim())
      put("p_action", action)
      put("p_success", success)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/record_auth_attempt")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val obj = JSONObject(executeJson(req))
    return AuthLockStatus(
      isLocked = obj.optBoolean("is_locked", false),
      remainingAttempts = obj.optInt("remaining_attempts", 5),
      lockedUntil = obj.optString("locked_until").takeIf { it.isNotBlank() && it != "null" },
    )
  }

  /**
   * Calls the server-side `mobile-login` Edge Function so mobile/username -> email lookup
   * never exposes customer emails to anonymous callers.
   */
  suspend fun signInViaEdgeFunction(
    identifier: String,
    password: String,
    isAdminLogin: Boolean = false,
  ): Pair<AuthSession, UserProfile> {
    requireConfigured()
    val payload = JSONObject().apply {
      put("identifier", identifier.trim())
      put("password", password)
      put("isAdminLogin", isAdminLogin)
    }
    val req = baseRequestBuilder("/functions/v1/mobile-login")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val obj = JSONObject(executeJson(req, retries = 0))
    val sessObj = obj.getJSONObject("session")
    val session = AuthSession(
      accessToken = sessObj.getString("access_token"),
      refreshToken = sessObj.optString("refresh_token"),
      userId = sessObj.getString("user_id"),
      email = sessObj.optString("email"),
    )
    val profile = parseProfile(obj.getJSONObject("profile"))
    return session to profile
  }

  suspend fun resolveLoginEmail(identifier: String): String {
    val clean = identifier.trim()
    val looksLikeEmail = clean.contains("@")
    val normalized = if (looksLikeEmail) clean.lowercase() else clean
    requireConfigured()
    val payload = JSONObject().apply { put("p_identifier", normalized) }
    val req = baseRequestBuilder("/rest/v1/rpc/resolve_login_email")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val raw = try {
      executeJson(req).trim().trim('"')
    } catch (e: SupabaseApiException) {
      val msg = e.message.orEmpty()
      if (looksLikeEmail) {
        // Direct email login should still proceed even if the RPC hasn't been deployed yet.
        return normalized
      }
      if (msg.contains("PGRST202", ignoreCase = true) ||
        msg.contains("Could not find the function", ignoreCase = true) ||
        msg.contains("schema cache", ignoreCase = true)
      ) {
        kotlinx.coroutines.delay(600L)
        try {
          executeJson(req).trim().trim('"')
        } catch (retryErr: SupabaseApiException) {
          throw SupabaseApiException(
            "Database login function is not visible yet. Run `notify pgrst, 'reload schema';` in Supabase SQL Editor and retry, or sign in with your admin email directly.",
            retryErr.code,
          )
        }
      } else {
        throw e
      }
    }
    if (raw.isBlank() || raw == "null" || !raw.contains("@")) {
      if (looksLikeEmail) return normalized
      if (clean.equals("Atul2026", ignoreCase = true)) {
        throw SupabaseApiException(
          "Admin \"Atul2026\" is not linked to a Supabase Auth user yet. Create the user in Authentication → Users, then run the UPDATE public.profiles SQL.",
          404,
          errorCode = "account_not_found",
        )
      }
      throw SupabaseApiException("No account found for \"$clean\".", 404, errorCode = "account_not_found")
    }
    return raw.trim().lowercase()
  }

  suspend fun signUp(
    fullName: String,
    mobile: String,
    email: String,
    password: String,
  ): Pair<AuthSession?, Boolean> {
    requireConfigured()
    val cleanEmail = email.trim().lowercase()
    val cleanMobile = SalonTimeAndValidation.normalizeIndianMobile(mobile)

    if (!SalonTimeAndValidation.isValidName(fullName)) {
      throw SupabaseApiException("Enter your full name.")
    }
    if (!SalonTimeAndValidation.isValidIndianMobile(cleanMobile)) {
      throw SupabaseApiException("Enter a valid 10-digit Indian mobile number.")
    }
    if (!SalonTimeAndValidation.isValidEmail(cleanEmail)) {
      throw SupabaseApiException("Enter a valid email address.")
    }
    if (!SalonTimeAndValidation.isValidPassword(password)) {
      throw SupabaseApiException("Password must be at least 8 characters.")
    }

    try {
      val rpcPayload = JSONObject().apply {
        put("p_full_name", fullName.trim())
        put("p_mobile", cleanMobile)
        put("p_email", cleanEmail)
        put("p_password", password)
      }
      val rpcReq = baseRequestBuilder("/rest/v1/rpc/register_customer")
        .post(rpcPayload.toString().toRequestBody(jsonType))
        .build()
      executeJson(rpcReq)
    } catch (e: Exception) {
      val msg = e.message.orEmpty()
      when {
        msg.contains("email address already exists", ignoreCase = true) ||
        msg.contains("profiles_email_key", ignoreCase = true) ->
          throw SupabaseApiException("An account with this email address already exists. Please log in or use another email.")
        msg.contains("mobile number is already registered", ignoreCase = true) ||
        msg.contains("profiles_mobile_key", ignoreCase = true) ->
          throw SupabaseApiException("This mobile number is already registered. Please log in or use another mobile number.")
        msg.contains("confirmed_at", ignoreCase = true) ->
          throw SupabaseApiException("Please run the updated SQL query in Supabase SQL Editor once to fix the generated column issue.")
        msg.contains("rate limit", ignoreCase = true) ->
          throw SupabaseApiException("Registration rate limit reached. Please wait a moment or sign in.")
        else ->
          throw SupabaseApiException(e.message ?: "Unable to create account.")
      }
    }

    val session = try {
      signIn(cleanEmail, password)
    } catch (_: Exception) {
      signIn(cleanMobile, password)
    }
    return session to false
  }

  suspend fun signIn(identifier: String, password: String): AuthSession {
    requireConfigured()
    val resolvedEmail = resolveLoginEmail(identifier)
    val payload = JSONObject().apply {
      put("email", resolvedEmail)
      put("password", password)
    }
    val req = baseRequestBuilder("/auth/v1/token?grant_type=password")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val body = JSONObject(executeJson(req))
    val token = body.getString("access_token")
    val refresh = body.optString("refresh_token")
    val user = body.getJSONObject("user")
    return AuthSession(
      accessToken = token,
      refreshToken = refresh,
      userId = user.getString("id"),
      email = user.optString("email", resolvedEmail),
    )
  }

  suspend fun refreshSession(refreshToken: String): AuthSession {
    requireConfigured()
    val payload = JSONObject().apply { put("refresh_token", refreshToken) }
    val req = baseRequestBuilder("/auth/v1/token?grant_type=refresh_token")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val body = JSONObject(executeJson(req))
    val user = body.getJSONObject("user")
    return AuthSession(
      accessToken = body.getString("access_token"),
      refreshToken = body.optString("refresh_token", refreshToken),
      userId = user.getString("id"),
      email = user.optString("email"),
    )
  }

  suspend fun sendPasswordReset(email: String, redirectTo: String = "atulsalon://reset-password") {
    requireConfigured()
    val payload = JSONObject().apply { put("email", email.trim()) }
    val encRedirect = URLEncoder.encode(redirectTo, "UTF-8")
    val req = baseRequestBuilder("/auth/v1/recover?redirect_to=$encRedirect")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req, retries = 0)
  }

  suspend fun verifyCurrentPassword(identifier: String, currentPassword: String) {
    requireConfigured()
    val cleanId = identifier.trim()
    val resolvedEmail = resolveLoginEmail(cleanId)
    val payload = JSONObject().apply {
      put("email", resolvedEmail)
      put("password", currentPassword)
    }
    val req = baseRequestBuilder("/auth/v1/token?grant_type=password")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    try {
      executeJson(req, retries = 0)
    } catch (e: SupabaseApiException) {
      throw SupabaseApiException("Your current password is incorrect. Please try again.", 401, e.errorCode)
    }
  }

  suspend fun changePassword(accessToken: String, newPassword: String) {
    requireConfigured()
    val payload = JSONObject().apply { put("password", newPassword) }
    val req = baseRequestBuilder("/auth/v1/user", accessToken)
      .put(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun checkEmailAvailable(accessToken: String, email: String): Boolean {
    requireConfigured()
    val payload = JSONObject().apply { put("p_email", email.trim().lowercase()) }
    val req = baseRequestBuilder("/rest/v1/rpc/check_email_available", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    return try {
      val raw = executeJson(req, retries = 0).trim()
      raw.equals("true", ignoreCase = true)
    } catch (e: SupabaseApiException) {
      if (e.code == 404 || e.errorCode == "PGRST202") true else throw e
    }
  }

  /**
   * Calls Supabase Auth PUT /auth/v1/user to update the authenticated user's email.
   * Returns the normalized email stored on auth.users (or `new_email` if confirmation is pending).
   */
  suspend fun updateUserEmail(accessToken: String, newEmail: String): Pair<String, Boolean> {
    requireConfigured()
    val cleanEmail = newEmail.trim().lowercase()
    val payload = JSONObject().apply { put("email", cleanEmail) }
    val req = baseRequestBuilder("/auth/v1/user", accessToken)
      .put(payload.toString().toRequestBody(jsonType))
      .build()
    val body = JSONObject(executeJson(req, retries = 0))
    val confirmedEmail = body.optString("email").trim().lowercase()
    val pendingNew = body.optString("new_email").trim().lowercase()
    return if (confirmedEmail == cleanEmail) {
      confirmedEmail to false
    } else if (pendingNew == cleanEmail || pendingNew.isNotBlank()) {
      cleanEmail to true
    } else {
      confirmedEmail.ifBlank { cleanEmail } to (confirmedEmail != cleanEmail)
    }
  }

  suspend fun syncMyAuthEmail(accessToken: String): UserProfile? {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/rpc/sync_my_auth_email", accessToken)
      .post("{}".toRequestBody(jsonType))
      .build()
    return try {
      val raw = executeJson(req, retries = 0)
      parseProfile(JSONObject(raw))
    } catch (_: Exception) {
      null
    }
  }

  suspend fun registerPushToken(accessToken: String, platform: String, token: String) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_platform", platform)
      put("p_token", token)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/register_push_token", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun signOut(accessToken: String) {
    if (!SupabaseConfig.isConfigured) return
    runCatching {
      val req = baseRequestBuilder("/auth/v1/logout", accessToken)
        .post("{}".toRequestBody(jsonType))
        .build()
      executeJson(req)
    }
  }

  suspend fun deleteMyAccount(accessToken: String) {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/rpc/delete_my_account", accessToken)
      .post("{}".toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  // ---- PUBLIC READS ----

  suspend fun fetchShopSettings(): ShopSettings {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/shop_settings?id=eq.1&select=*").get().build()
    val arr = JSONArray(executeJson(req))
    if (arr.length() == 0) return ShopSettings()
    val o = arr.getJSONObject(0)
    return ShopSettings(
      shopName = o.optString("shop_name", "Atul Salon"),
      ownerName = o.optString("owner_name", "Atul Tathe"),
      ownerMobile = o.optString("owner_mobile", "9028502770"),
      whatsappNumber = o.optString("whatsapp_number", "9890717399"),
      adminAlertMobile = o.optString("admin_alert_mobile", "9890717399"),
      contactEmail = o.optString("contact_email", ""),
      upiId = o.optString("upi_id", "shahidmulani500@oksbi"),
      upiPayeeName = o.optString("upi_payee_name", "Atul Salon"),
      timezone = o.optString("timezone", "Asia/Kolkata"),
      slotIntervalMinutes = o.optInt("slot_interval_minutes", 30),
      cancellationWindowHours = o.optInt("cancellation_window_hours", 2),
      rescheduleWindowHours = o.optInt("reschedule_window_hours", 2),
      maxAdvanceDays = o.optInt("max_advance_days", 30),
      address = o.optString("address", "Hutatma Chowk, Daund, Pune - 413801"),
      salonDescription = o.optString("salon_description", ""),
      salonLogoUrl = o.optString("salon_logo_url", ""),
      mapsUrl = o.optString("maps_url", ""),
      directionsInfo = o.optString("directions_info", ""),
      lunchBreakEnabled = if (o.has("lunch_break_enabled") && !o.isNull("lunch_break_enabled")) o.optBoolean("lunch_break_enabled", true) else true,
      lunchBreakStart = o.optString("lunch_break_start", SalonTimeAndValidation.DEFAULT_LUNCH_START).ifBlank { SalonTimeAndValidation.DEFAULT_LUNCH_START }.take(5),
      lunchBreakEnd = o.optString("lunch_break_end", SalonTimeAndValidation.DEFAULT_LUNCH_END).ifBlank { SalonTimeAndValidation.DEFAULT_LUNCH_END }.take(5),
      lunchBreakLabel = o.optString("lunch_break_label", SalonTimeAndValidation.DEFAULT_LUNCH_BANNER).ifBlank { SalonTimeAndValidation.DEFAULT_LUNCH_BANNER },
      weeklyHolidayNote = o.optString("weekly_holiday_note", ""),
      cashEnabled = if (o.has("cash_enabled") && !o.isNull("cash_enabled")) o.optBoolean("cash_enabled", true) else true,
      upiEnabled = if (o.has("upi_enabled") && !o.isNull("upi_enabled")) o.optBoolean("upi_enabled", true) else true,
      paymentInstructions = o.optString("payment_instructions", ""),
      defaultLanguage = o.optString("default_language", "en").ifBlank { "en" },
      registrationEnabled = if (o.has("registration_enabled") && !o.isNull("registration_enabled")) o.optBoolean("registration_enabled", true) else true,
      notificationsEnabled = if (o.has("notifications_enabled") && !o.isNull("notifications_enabled")) o.optBoolean("notifications_enabled", true) else true,
      latestAppVersion = o.optString("latest_app_version", "1.0"),
      minAppVersion = o.optString("min_app_version", "1.0"),
      i18nOverrides = parseI18nOverrides(o.optJSONObject("i18n_overrides")),
    )
  }

  suspend fun fetchWorkingHours(): List<WorkingHour> {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/working_hours?select=*&order=day_of_week.asc").get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      WorkingHour(
        dayOfWeek = o.getInt("day_of_week"),
        dayName = o.optString("day_name"),
        isOpen = o.optBoolean("is_open", true),
        openTime = o.optString("open_time", "09:00").take(5),
        closeTime = o.optString("close_time", "21:00").take(5),
      )
    }
  }

  suspend fun fetchBlockedSlots(): List<BlockedSlot> {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/holidays_blocked_slots?select=*&order=block_date.asc").get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      BlockedSlot(
        id = o.getString("id"),
        blockDate = o.getString("block_date"),
        isFullDay = o.optBoolean("is_full_day", true),
        startTime = o.optString("start_time").takeIf { it.isNotBlank() && it != "null" }?.take(5),
        endTime = o.optString("end_time").takeIf { it.isNotBlank() && it != "null" }?.take(5),
        reason = o.optString("reason", "Closed"),
      )
    }
  }

  suspend fun fetchServices(accessToken: String? = null, includeInactive: Boolean = false): List<SalonService> {
    requireConfigured()
    val filter = if (includeInactive) "" else "&is_active=eq.true"
    val req = baseRequestBuilder("/rest/v1/services?select=*$filter&order=sort_order.asc,name.asc", accessToken)
      .get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      SalonService(
        id = o.getString("id"),
        name = o.getString("name"),
        category = o.getString("category"),
        description = o.optString("description"),
        durationMinutes = o.getInt("duration_minutes"),
        priceInr = o.getInt("price_inr"),
        imageKey = o.optString("image_key", "haircut"),
        photoUrl = o.optString("photo_url").takeIf { it.isNotBlank() && it != "null" },
        isPopular = o.optBoolean("is_popular", false),
        isActive = o.optBoolean("is_active", true),
        sortOrder = o.optInt("sort_order", 0),
      )
    }
  }

  suspend fun fetchOffers(accessToken: String? = null, includeInactive: Boolean = false): List<SalonOffer> {
    requireConfigured()
    val filter = if (includeInactive) "" else "&is_active=eq.true"
    val req = baseRequestBuilder("/rest/v1/offers?select=*$filter&order=valid_to.asc", accessToken)
      .get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      SalonOffer(
        id = o.getString("id"),
        title = o.getString("title"),
        subtitle = o.optString("subtitle"),
        discountPercent = o.getInt("discount_percent"),
        validFrom = o.getString("valid_from"),
        validTo = o.getString("valid_to"),
        serviceId = o.optString("service_id").takeIf { it.isNotBlank() && it != "null" },
        isActive = o.optBoolean("is_active", true),
        code = o.optString("code", "ATUL").ifBlank { "ATUL" },
      )
    }
  }

  suspend fun fetchSlotBoard(fromDate: String): List<SlotBoardEntry> {
    requireConfigured()
    val encoded = URLEncoder.encode(fromDate, "UTF-8")
    val req = baseRequestBuilder(
      "/rest/v1/slot_board?booking_date=gte.$encoded&select=id,booking_date,start_time,end_time,status,first_name&order=booking_date.asc,start_time.asc"
    ).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      SlotBoardEntry(
        id = o.getString("id"),
        bookingDate = o.getString("booking_date"),
        startTime = o.getString("start_time").take(5),
        endTime = o.getString("end_time").take(5),
        status = o.getString("status"),
        firstName = o.getString("first_name"),
      )
    }
  }

  // ---- AUTHENTICATED PROFILE / BOOKINGS / NOTIFICATIONS ----

  suspend fun fetchMyProfile(accessToken: String, userId: String): UserProfile? {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/profiles?id=eq.$userId&select=*", accessToken).get().build()
    val arr = JSONArray(executeJson(req))
    if (arr.length() == 0) return null
    return parseProfile(arr.getJSONObject(0))
  }

  suspend fun updateMyProfile(
    accessToken: String,
    userId: String,
    fullName: String,
    mobile: String,
    themeMode: String? = null,
    accentColor: String? = null,
    notificationsEnabled: Boolean? = null,
    preferredLanguage: String? = null,
    email: String? = null,
  ) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("full_name", fullName.trim())
      put("mobile", mobile.trim())
      email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { put("email", it) }
      themeMode?.let { put("theme_mode", it) }
      accentColor?.let { put("accent_color", it) }
      notificationsEnabled?.let { put("notifications_enabled", it) }
      preferredLanguage?.let { put("preferred_language", it) }
    }
    val req = baseRequestBuilder("/rest/v1/profiles?id=eq.$userId", accessToken)
      .addHeader("Prefer", "return=minimal")
      .patch(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun fetchBookings(accessToken: String, isAdmin: Boolean, userId: String): List<Booking> {
    requireConfigured()
    val filter = if (isAdmin) "" else "&customer_id=eq.$userId"
    val req = baseRequestBuilder(
      "/rest/v1/bookings?select=*$filter&order=booking_date.desc,start_time.desc",
      accessToken,
    ).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { parseBooking(arr.getJSONObject(it)) }
  }

  suspend fun createBookingSecure(
    accessToken: String,
    serviceId: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    customerNote: String?,
    offerId: String?,
    selectedHairstyle: String? = null,
    hairstyleNotes: String? = null,
  ): Booking {
    requireConfigured()
    val cleanStyle = selectedHairstyle?.trim()?.takeIf { it.isNotBlank() }
    val cleanStyleNotes = hairstyleNotes?.trim()?.takeIf { it.isNotBlank() }
    val payload = JSONObject().apply {
      put("p_service_id", serviceId)
      put("p_booking_date", bookingDate)
      put("p_start_time", startTime)
      put("p_payment_method", paymentMethod)
      put("p_utr_reference", utrReference ?: JSONObject.NULL)
      put("p_customer_note", customerNote ?: JSONObject.NULL)
      put("p_offer_id", offerId ?: JSONObject.NULL)
      put("p_selected_hairstyle", cleanStyle ?: JSONObject.NULL)
      put("p_hairstyle_notes", cleanStyleNotes ?: JSONObject.NULL)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/create_booking_secure", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val raw = try {
      executeJson(req, retries = 0)
    } catch (e: SupabaseApiException) {
      val msg = e.message.orEmpty()
      if (e.code == 404 || msg.contains("PGRST202", ignoreCase = true) || msg.contains("Could not find the function", ignoreCase = true)) {
        val legacyPayload = JSONObject().apply {
          put("p_service_id", serviceId)
          put("p_booking_date", bookingDate)
          put("p_start_time", startTime)
          put("p_payment_method", paymentMethod)
          put("p_utr_reference", utrReference ?: JSONObject.NULL)
          put("p_customer_note", customerNote ?: JSONObject.NULL)
          put("p_offer_id", offerId ?: JSONObject.NULL)
        }
        val fallbackReq = baseRequestBuilder("/rest/v1/rpc/create_booking_secure", accessToken)
          .post(legacyPayload.toString().toRequestBody(jsonType))
          .build()
        try {
          executeJson(fallbackReq, retries = 0)
        } catch (fallbackErr: SupabaseApiException) {
          throw mapBookingError(fallbackErr)
        }
      } else {
        throw mapBookingError(e)
      }
    }
    return parseBooking(JSONObject(raw))
  }

  suspend fun customerCancelBooking(accessToken: String, bookingId: String) {
    requireConfigured()
    val payload = JSONObject().apply { put("p_booking_id", bookingId) }
    val req = baseRequestBuilder("/rest/v1/rpc/customer_cancel_booking", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun customerRequestReschedule(
    accessToken: String,
    bookingId: String,
    newDate: String,
    newTime: String,
  ) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_booking_id", bookingId)
      put("p_new_date", newDate)
      put("p_new_time", newTime)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/customer_request_reschedule", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun fetchNotifications(accessToken: String, userId: String): List<AppNotification> {
    requireConfigured()
    val req = baseRequestBuilder(
      "/rest/v1/notifications?recipient_id=eq.$userId&select=*&order=created_at.desc&limit=50",
      accessToken,
    ).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      AppNotification(
        id = o.getString("id"),
        recipientId = o.getString("recipient_id"),
        bookingId = o.optString("booking_id").takeIf { it.isNotBlank() && it != "null" },
        title = o.getString("title"),
        message = o.getString("message"),
        type = o.optString("type", "booking"),
        isRead = o.optBoolean("is_read", false),
        createdAt = o.optString("created_at"),
      )
    }
  }

  suspend fun markNotificationRead(accessToken: String, notificationId: String) {
    requireConfigured()
    val payload = JSONObject().apply { put("is_read", true) }
    val req = baseRequestBuilder("/rest/v1/notifications?id=eq.$notificationId", accessToken)
      .patch(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun markAllNotificationsRead(accessToken: String, userId: String) {
    requireConfigured()
    val payload = JSONObject().apply { put("is_read", true) }
    val req = baseRequestBuilder("/rest/v1/notifications?recipient_id=eq.$userId&is_read=eq.false", accessToken)
      .patch(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  // ---- ADMIN ACTIONS ----

  suspend fun adminUpdateBookingStatus(
    accessToken: String,
    bookingId: String,
    newStatus: String,
    reason: String? = null,
    newDate: String? = null,
    newTime: String? = null,
  ) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_booking_id", bookingId)
      put("p_new_status", newStatus)
      put("p_reason", reason ?: JSONObject.NULL)
      put("p_new_date", newDate ?: JSONObject.NULL)
      put("p_new_start_time", newTime ?: JSONObject.NULL)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/admin_update_booking_status", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun adminVerifyPayment(accessToken: String, bookingId: String, status: String) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_booking_id", bookingId)
      put("p_status", status)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/admin_verify_payment", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun adminCreateWalkIn(
    accessToken: String,
    customerName: String,
    customerMobile: String,
    serviceId: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    markPaid: Boolean,
  ): Booking {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_customer_name", customerName.trim())
      put("p_customer_mobile", customerMobile.trim())
      put("p_service_id", serviceId)
      put("p_booking_date", bookingDate)
      put("p_start_time", startTime)
      put("p_payment_method", paymentMethod)
      put("p_mark_paid", markPaid)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/create_walk_in_booking", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val raw = try {
      executeJson(req, retries = 0)
    } catch (e: SupabaseApiException) {
      throw mapBookingError(e)
    }
    return parseBooking(JSONObject(raw))
  }

  suspend fun adminFetchCustomers(accessToken: String): List<UserProfile> {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/profiles?select=*&order=created_at.desc", accessToken).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { parseProfile(arr.getJSONObject(it)) }
  }

  suspend fun adminToggleUserBlock(
    accessToken: String,
    userId: String,
    blocked: Boolean,
    reason: String?,
  ): UserProfile {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_user_id", userId)
      put("p_blocked", blocked)
      put("p_reason", reason?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/admin_toggle_user_block", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    return parseProfile(JSONObject(executeJson(req)))
  }

  suspend fun adminSetUserRole(
    accessToken: String,
    userId: String,
    role: String,
  ): UserProfile {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_user_id", userId)
      put("p_role", role.trim().lowercase())
    }
    val req = baseRequestBuilder("/rest/v1/rpc/admin_set_user_role", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    return try {
      parseProfile(JSONObject(executeJson(req, retries = 0)))
    } catch (e: SupabaseApiException) {
      if (e.code == 404 || e.message.orEmpty().contains("PGRST202", ignoreCase = true) || e.message.orEmpty().contains("Could not find the function", ignoreCase = true)) {
        throw SupabaseApiException("Please run the latest supabase/schema.sql in Supabase SQL Editor to enable admin role management.", 400)
      }
      throw e
    }
  }

  suspend fun adminCreateAdmin(
    accessToken: String,
    fullName: String,
    mobile: String,
    email: String,
    password: String,
  ): UserProfile {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_full_name", fullName.trim())
      put("p_mobile", SalonTimeAndValidation.normalizeIndianMobile(mobile))
      put("p_email", email.trim().lowercase())
      put("p_password", password)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/admin_create_admin", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    return try {
      parseProfile(JSONObject(executeJson(req, retries = 0)))
    } catch (e: SupabaseApiException) {
      if (e.code == 404 || e.message.orEmpty().contains("PGRST202", ignoreCase = true) || e.message.orEmpty().contains("Could not find the function", ignoreCase = true)) {
        throw SupabaseApiException("Please run the latest supabase/schema.sql in Supabase SQL Editor to enable creating admin accounts.", 400)
      }
      throw e
    }
  }

  suspend fun adminFetchAuditLogs(accessToken: String): List<AdminAuditLog> {
    requireConfigured()
    val req = baseRequestBuilder(
      "/rest/v1/admin_audit_logs?select=*&order=created_at.desc&limit=100",
      accessToken,
    ).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      val detailsObj = o.optJSONObject("details")
      val summary = if (detailsObj != null && detailsObj.length() > 0) {
        detailsObj.keys().asSequence().joinToString(", ") { k -> "$k: ${detailsObj.opt(k)}" }
      } else ""
      AdminAuditLog(
        id = o.getString("id"),
        adminName = o.optString("admin_name", "Admin"),
        action = o.optString("action", ""),
        targetTable = o.optString("target_table", ""),
        targetId = o.optString("target_id").takeIf { it.isNotBlank() && it != "null" },
        detailsSummary = summary,
        createdAt = o.optString("created_at", ""),
      )
    }
  }

  suspend fun adminFetchPayments(accessToken: String): List<PaymentRecord> {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/payments?select=*&order=created_at.desc", accessToken).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      PaymentRecord(
        id = o.getString("id"),
        bookingId = o.getString("booking_id"),
        customerId = o.optString("customer_id").takeIf { it.isNotBlank() && it != "null" },
        customerName = o.optString("customer_name", "Customer"),
        amountInr = o.getInt("amount_inr"),
        method = o.getString("method"),
        status = o.getString("status"),
        utrReference = o.optString("utr_reference").takeIf { it.isNotBlank() && it != "null" },
        verifiedAt = o.optString("verified_at").takeIf { it.isNotBlank() && it != "null" },
        createdAt = o.optString("created_at"),
      )
    }
  }

  suspend fun adminUpsertService(accessToken: String, service: SalonService, isNew: Boolean) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("name", service.name.trim())
      put("category", service.category)
      put("description", service.description.trim())
      put("duration_minutes", service.durationMinutes)
      put("price_inr", service.priceInr)
      put("image_key", service.imageKey)
      put("photo_url", service.photoUrl?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
      put("is_popular", service.isPopular)
      put("is_active", service.isActive)
      put("sort_order", service.sortOrder)
    }
    val req = if (isNew) {
      baseRequestBuilder("/rest/v1/services", accessToken)
        .post(payload.toString().toRequestBody(jsonType)).build()
    } else {
      val encId = URLEncoder.encode(service.id, "UTF-8")
      baseRequestBuilder("/rest/v1/services?id=eq.$encId", accessToken)
        .patch(payload.toString().toRequestBody(jsonType)).build()
    }
    executeJson(req)
  }

  suspend fun adminDeleteService(accessToken: String, serviceId: String) {
    requireConfigured()
    val encId = URLEncoder.encode(serviceId, "UTF-8")
    val req = baseRequestBuilder("/rest/v1/services?id=eq.$encId", accessToken).delete().build()
    executeJson(req)
  }

  suspend fun adminSaveOffer(accessToken: String, offer: SalonOffer, isNew: Boolean) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("code", offer.code.trim().ifBlank { "ATUL" }.uppercase())
      put("title", offer.title.trim())
      put("subtitle", offer.subtitle.trim())
      put("discount_percent", offer.discountPercent)
      put("valid_from", offer.validFrom)
      put("valid_to", offer.validTo)
      put("service_id", offer.serviceId?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
      put("is_active", offer.isActive)
    }
    val req = if (isNew) {
      baseRequestBuilder("/rest/v1/offers", accessToken)
        .post(payload.toString().toRequestBody(jsonType)).build()
    } else {
      val encId = URLEncoder.encode(offer.id, "UTF-8")
      baseRequestBuilder("/rest/v1/offers?id=eq.$encId", accessToken)
        .patch(payload.toString().toRequestBody(jsonType)).build()
    }
    executeJson(req)
  }

  suspend fun adminDeleteOffer(accessToken: String, offerId: String) {
    requireConfigured()
    val encId = URLEncoder.encode(offerId, "UTF-8")
    val req = baseRequestBuilder("/rest/v1/offers?id=eq.$encId", accessToken).delete().build()
    executeJson(req)
  }

  suspend fun adminSaveShopSettings(accessToken: String, settings: ShopSettings) {
    requireConfigured()
    val i18nObj = JSONObject().apply {
      settings.i18nOverrides.forEach { (lang, entries) ->
        put(lang, JSONObject().apply {
          entries.forEach { (k, v) -> put(k, v) }
        })
      }
    }
    val corePayload = JSONObject().apply {
      put("shop_name", settings.shopName.trim())
      put("owner_name", settings.ownerName.trim())
      put("owner_mobile", settings.ownerMobile.trim())
      put("whatsapp_number", settings.whatsappNumber.trim())
      put("contact_email", settings.contactEmail.trim())
      put("upi_id", settings.upiId.trim())
      put("upi_payee_name", settings.upiPayeeName.trim())
      put("slot_interval_minutes", settings.slotIntervalMinutes)
      put("cancellation_window_hours", settings.cancellationWindowHours)
      put("address", settings.address.trim())
      put("latest_app_version", settings.latestAppVersion.trim().ifBlank { "1.0" })
      put("min_app_version", settings.minAppVersion.trim().ifBlank { "1.0" })
      put("i18n_overrides", i18nObj)
    }
    val fullPayload = JSONObject(corePayload.toString()).apply {
      put("salon_description", settings.salonDescription.trim())
      put("salon_logo_url", settings.salonLogoUrl.trim())
      put("maps_url", settings.mapsUrl.trim())
      put("directions_info", settings.directionsInfo.trim())
      put("max_advance_days", settings.maxAdvanceDays.coerceIn(1, 365))
      put("reschedule_window_hours", settings.rescheduleWindowHours.coerceIn(0, 168))
      put("lunch_break_enabled", settings.lunchBreakEnabled)
      put("lunch_break_start", SalonTimeAndValidation.normalizeTime24(settings.lunchBreakStart))
      put("lunch_break_end", SalonTimeAndValidation.normalizeTime24(settings.lunchBreakEnd))
      put("lunch_break_label", settings.lunchBreakLabel.trim().ifBlank { SalonTimeAndValidation.lunchBreakBannerLabel(settings.lunchBreakStart, settings.lunchBreakEnd) })
      put("weekly_holiday_note", settings.weeklyHolidayNote.trim())
      put("cash_enabled", settings.cashEnabled)
      put("upi_enabled", settings.upiEnabled)
      put("payment_instructions", settings.paymentInstructions.trim())
      put("default_language", settings.defaultLanguage.ifBlank { "en" })
      put("registration_enabled", settings.registrationEnabled)
      put("notifications_enabled", settings.notificationsEnabled)
    }
    try {
      val req = baseRequestBuilder("/rest/v1/shop_settings?id=eq.1", accessToken)
        .patch(fullPayload.toString().toRequestBody(jsonType)).build()
      executeJson(req)
    } catch (e: SupabaseApiException) {
      val msg = e.message.orEmpty()
      if (e.errorCode == "PGRST204" ||
        msg.contains("PGRST204", ignoreCase = true) ||
        msg.contains("Could not find the", ignoreCase = true) ||
        msg.contains("column", ignoreCase = true)
      ) {
        val fallbackReq = baseRequestBuilder("/rest/v1/shop_settings?id=eq.1", accessToken)
          .patch(corePayload.toString().toRequestBody(jsonType)).build()
        executeJson(fallbackReq)
        throw SupabaseApiException(
          "Core settings saved. Run the latest supabase/schema.sql in Supabase SQL Editor to persist lunch break & extended settings.",
          e.code,
          errorCode = "migration_required",
        )
      }
      throw e
    }
  }

  suspend fun adminSaveWorkingHour(accessToken: String, hour: WorkingHour) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("is_open", hour.isOpen)
      put("open_time", hour.openTime)
      put("close_time", hour.closeTime)
    }
    val req = baseRequestBuilder("/rest/v1/working_hours?day_of_week=eq.${hour.dayOfWeek}", accessToken)
      .patch(payload.toString().toRequestBody(jsonType)).build()
    executeJson(req)
  }

  suspend fun adminAddBlockedSlot(accessToken: String, block: BlockedSlot) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("block_date", block.blockDate)
      put("is_full_day", block.isFullDay)
      put("start_time", if (block.isFullDay) JSONObject.NULL else block.startTime)
      put("end_time", if (block.isFullDay) JSONObject.NULL else block.endTime)
      put("reason", block.reason.trim().ifBlank { "Shop Closed" })
    }
    val req = baseRequestBuilder("/rest/v1/holidays_blocked_slots", accessToken)
      .post(payload.toString().toRequestBody(jsonType)).build()
    executeJson(req)
  }

  suspend fun adminDeleteBlockedSlot(accessToken: String, id: String) {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/holidays_blocked_slots?id=eq.$id", accessToken).delete().build()
    executeJson(req)
  }

  // ---- REALTIME WEBSOCKET ----

  fun connectRealtime(accessToken: String?, onChange: (table: String, record: JSONObject?) -> Unit) {
    disconnectRealtime()
    if (!SupabaseConfig.isConfigured) return

    val req = Request.Builder().url(SupabaseConfig.realtimeWebSocketUrl).build()
    activeWebSocket = http.newWebSocket(req, object : WebSocketListener() {
      override fun onOpen(webSocket: WebSocket, response: Response) {
        val join = JSONObject().apply {
          put("topic", "realtime:public:atul_salon")
          put("event", "phx_join")
          put("payload", JSONObject().apply {
            put("config", JSONObject().apply {
              put("postgres_changes", JSONArray().apply {
                listOf("slot_board", "bookings", "notifications", "services", "offers", "shop_settings", "stylists", "gallery_photos", "reviews").forEach { tbl ->
                  put(JSONObject().apply {
                    put("event", "*")
                    put("schema", "public")
                    put("table", tbl)
                  })
                }
              })
            })
            if (!accessToken.isNullOrBlank()) {
              put("access_token", accessToken)
            }
          })
          put("ref", "1")
        }
        webSocket.send(join.toString())
      }

      override fun onMessage(webSocket: WebSocket, text: String) {
        runCatching {
          val msg = JSONObject(text)
          val event = msg.optString("event")
          if (event == "postgres_changes") {
            val data = msg.optJSONObject("payload")?.optJSONObject("data")
            val table = data?.optString("table").orEmpty()
            val record = data?.optJSONObject("record")
            if (table.isNotBlank()) onChange(table, record)
          }
        }
      }
    })
  }

  fun disconnectRealtime() {
    runCatching { activeWebSocket?.close(1000, "closed") }
    activeWebSocket = null
  }

  // ---- PARSERS ----

  private fun parseI18nOverrides(obj: JSONObject?): Map<String, Map<String, String>> {
    if (obj == null) return emptyMap()
    val result = mutableMapOf<String, Map<String, String>>()
    val langs = obj.keys()
    while (langs.hasNext()) {
      val lang = langs.next()
      val inner = obj.optJSONObject(lang) ?: continue
      val map = mutableMapOf<String, String>()
      val keys = inner.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val v = inner.optString(k)
        if (v.isNotBlank()) map[k] = v
      }
      if (map.isNotEmpty()) result[lang] = map
    }
    return result
  }

  private fun parseProfile(o: JSONObject): UserProfile = UserProfile(
    id = o.getString("id"),
    fullName = o.optString("full_name", "Customer"),
    firstName = o.optString("first_name", "Guest"),
    mobile = o.optString("mobile", ""),
    email = o.optString("email", ""),
    username = o.optString("username").takeIf { it.isNotBlank() && it != "null" },
    role = o.optString("role", "customer"),
    themeMode = o.optString("theme_mode", "system"),
    accentColor = o.optString("accent_color", "#D49A3A"),
    notificationsEnabled = o.optBoolean("notifications_enabled", true),
    preferredLanguage = o.optString("preferred_language", "en"),
    phoneVerified = o.optBoolean("phone_verified", false),
    isBlocked = o.optBoolean("is_blocked", false),
    blockedReason = o.optString("blocked_reason").takeIf { it.isNotBlank() && it != "null" },
    createdAt = o.optString("created_at", ""),
    avatarUrl = o.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" },
  )

  private fun parseBooking(o: JSONObject): Booking = Booking(
    id = o.getString("id"),
    bookingCode = o.optString("booking_code", ""),
    customerId = o.optString("customer_id").takeIf { it.isNotBlank() && it != "null" },
    walkInName = o.optString("walk_in_name").takeIf { it.isNotBlank() && it != "null" },
    walkInMobile = o.optString("walk_in_mobile").takeIf { it.isNotBlank() && it != "null" },
    serviceId = o.optString("service_id").takeIf { it.isNotBlank() && it != "null" },
    serviceName = o.optString("service_name_snapshot", "Salon Service"),
    priceInr = o.optInt("price_inr_snapshot", 0),
    durationMinutes = o.optInt("duration_minutes_snapshot", 30),
    offerId = o.optString("offer_id").takeIf { it.isNotBlank() && it != "null" },
    discountInr = o.optInt("discount_inr_snapshot", 0),
    finalPriceInr = o.optInt("final_price_inr", o.optInt("price_inr_snapshot", 0)),
    bookingDate = o.optString("booking_date", ""),
    startTime = o.optString("start_time", "09:00").take(5),
    endTime = o.optString("end_time", "09:30").take(5),
    status = o.optString("status", "pending"),
    paymentMethod = o.optString("payment_method", "cash"),
    paymentStatus = o.optString("payment_status", "unpaid"),
    utrReference = o.optString("utr_reference").takeIf { it.isNotBlank() && it != "null" },
    rejectionReason = o.optString("rejection_reason").takeIf { it.isNotBlank() && it != "null" },
    customerNote = o.optString("customer_note").takeIf { it.isNotBlank() && it != "null" },
    requestedRescheduleDate = o.optString("requested_reschedule_date").takeIf { it.isNotBlank() && it != "null" },
    requestedRescheduleTime = o.optString("requested_reschedule_time").takeIf { it.isNotBlank() && it != "null" }?.take(5),
    isWalkIn = o.optBoolean("is_walk_in", false),
    createdAt = o.optString("created_at", ""),
    stylistId = o.optString("stylist_id").takeIf { it.isNotBlank() && it != "null" },
    stylistName = o.optString("stylist_name", "Any Stylist").ifBlank { "Any Stylist" },
    serviceIds = parseStringArray(o.optJSONArray("service_ids")),
    selectedHairstyle = o.optString("selected_hairstyle").takeIf { it.isNotBlank() && it != "null" },
    hairstyleNotes = o.optString("hairstyle_notes").takeIf { it.isNotBlank() && it != "null" },
  )

  private fun parseStringArray(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
  }

  // ---- STYLISTS, GALLERY, REVIEWS, MULTI-SERVICE BOOKING & ERROR LOGS ----

  suspend fun fetchStylists(includeInactive: Boolean = false): List<Stylist> {
    requireConfigured()
    val filter = if (includeInactive) "" else "&is_active=eq.true"
    val req = baseRequestBuilder("/rest/v1/stylists?select=*$filter&order=sort_order.asc,name.asc").get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      Stylist(
        id = o.getString("id"),
        name = o.getString("name"),
        specialty = o.optString("specialty", "Hair & Grooming"),
        isActive = o.optBoolean("is_active", true),
        sortOrder = o.optInt("sort_order", 0),
      )
    }
  }

  suspend fun adminUpsertStylist(accessToken: String, stylist: Stylist, isNew: Boolean) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("name", stylist.name.trim())
      put("specialty", stylist.specialty.trim())
      put("is_active", stylist.isActive)
      put("sort_order", stylist.sortOrder)
    }
    val req = if (isNew) {
      baseRequestBuilder("/rest/v1/stylists", accessToken).post(payload.toString().toRequestBody(jsonType)).build()
    } else {
      val enc = URLEncoder.encode(stylist.id, "UTF-8")
      baseRequestBuilder("/rest/v1/stylists?id=eq.$enc", accessToken).patch(payload.toString().toRequestBody(jsonType)).build()
    }
    executeJson(req)
  }

  suspend fun adminDeleteStylist(accessToken: String, id: String) {
    requireConfigured()
    val enc = URLEncoder.encode(id, "UTF-8")
    executeJson(baseRequestBuilder("/rest/v1/stylists?id=eq.$enc", accessToken).delete().build())
  }

  suspend fun fetchGalleryPhotos(includeInactive: Boolean = false, accessToken: String? = null): List<GalleryPhoto> {
    requireConfigured()
    val filter = if (includeInactive) "" else "&is_active=eq.true"
    val req = baseRequestBuilder("/rest/v1/gallery_photos?select=*$filter&order=sort_order.asc,created_at.desc", accessToken).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      GalleryPhoto(
        id = o.getString("id"),
        title = o.optString("title", "Atul Salon"),
        caption = o.optString("caption", ""),
        imageUrl = o.getString("image_url"),
        sortOrder = o.optInt("sort_order", 0),
        isActive = o.optBoolean("is_active", true),
        createdAt = o.optString("created_at", ""),
      )
    }
  }

  suspend fun adminUpsertGalleryPhoto(accessToken: String, photo: GalleryPhoto, isNew: Boolean) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("title", photo.title.trim())
      put("caption", photo.caption.trim())
      put("image_url", photo.imageUrl.trim())
      put("sort_order", photo.sortOrder)
      put("is_active", photo.isActive)
    }
    val req = if (isNew) {
      baseRequestBuilder("/rest/v1/gallery_photos", accessToken).post(payload.toString().toRequestBody(jsonType)).build()
    } else {
      val enc = URLEncoder.encode(photo.id, "UTF-8")
      baseRequestBuilder("/rest/v1/gallery_photos?id=eq.$enc", accessToken).patch(payload.toString().toRequestBody(jsonType)).build()
    }
    executeJson(req)
  }

  suspend fun adminDeleteGalleryPhoto(accessToken: String, id: String) {
    requireConfigured()
    val enc = URLEncoder.encode(id, "UTF-8")
    executeJson(baseRequestBuilder("/rest/v1/gallery_photos?id=eq.$enc", accessToken).delete().build())
  }

  private fun parseReview(o: JSONObject): SalonReview = SalonReview(
    id = o.getString("id"),
    bookingId = o.optString("booking_id").takeIf { it.isNotBlank() && it != "null" },
    customerId = o.getString("customer_id"),
    customerName = o.optString("customer_name", "Customer"),
    rating = o.optInt("rating", 5),
    comment = o.optString("comment", ""),
    approvalStatus = o.optString("approval_status", "approved").ifBlank { "approved" },
    isVisible = o.optBoolean("is_visible", true),
    serviceId = o.optString("service_id").takeIf { it.isNotBlank() && it != "null" },
    serviceName = o.optString("service_name", ""),
    stylistName = o.optString("stylist_name", ""),
    serviceExperience = o.optString("service_experience", ""),
    stylistRating = if (o.has("stylist_rating") && !o.isNull("stylist_rating")) o.optInt("stylist_rating").takeIf { it in 1..5 } else null,
    suggestions = o.optString("suggestions", ""),
    moderationNote = o.optString("moderation_note").takeIf { it.isNotBlank() && it != "null" },
    createdAt = o.optString("created_at", ""),
    updatedAt = o.optString("updated_at", ""),
  )

  suspend fun fetchReviews(includeHidden: Boolean = false, accessToken: String? = null): List<SalonReview> {
    requireConfigured()
    val filter = if (includeHidden) "" else "&is_visible=eq.true"
    val req = baseRequestBuilder("/rest/v1/reviews?select=*$filter&order=created_at.desc", accessToken).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { parseReview(arr.getJSONObject(it)) }
  }

  suspend fun submitBookingReview(
    accessToken: String,
    bookingId: String,
    rating: Int,
    comment: String,
    serviceId: String? = null,
    serviceName: String = "",
    stylistName: String = "",
    serviceExperience: String = "",
    stylistRating: Int? = null,
    suggestions: String = "",
  ): SalonReview {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_booking_id", bookingId.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
      put("p_rating", rating)
      put("p_comment", comment.trim())
      put("p_service_id", serviceId?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
      put("p_service_name", serviceName.trim())
      put("p_stylist_name", stylistName.trim())
      put("p_service_experience", serviceExperience.trim())
      put("p_stylist_rating", stylistRating?.takeIf { it in 1..5 } ?: JSONObject.NULL)
      put("p_suggestions", suggestions.trim())
    }
    val req = baseRequestBuilder("/rest/v1/rpc/submit_booking_review", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val raw = try {
      executeJson(req, retries = 0)
    } catch (e: SupabaseApiException) {
      val msg = e.message.orEmpty()
      if (e.code == 404 || msg.contains("PGRST202", ignoreCase = true) || msg.contains("Could not find the function", ignoreCase = true)) {
        val legacyPayload = JSONObject().apply {
          put("p_booking_id", bookingId)
          put("p_rating", rating)
          put("p_comment", comment.trim())
        }
        val legacyReq = baseRequestBuilder("/rest/v1/rpc/submit_booking_review", accessToken)
          .post(legacyPayload.toString().toRequestBody(jsonType))
          .build()
        executeJson(legacyReq, retries = 0)
      } else {
        throw e
      }
    }
    return parseReview(JSONObject(raw))
  }

  suspend fun adminModerateReview(
    accessToken: String,
    id: String,
    approvalStatus: String,
    isVisible: Boolean? = null,
    moderationNote: String? = null,
  ) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_review_id", id)
      put("p_approval_status", approvalStatus.trim().lowercase())
      put("p_is_visible", isVisible ?: JSONObject.NULL)
      put("p_moderation_note", moderationNote?.trim()?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/admin_moderate_review", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    try {
      executeJson(req, retries = 0)
    } catch (e: SupabaseApiException) {
      val msg = e.message.orEmpty()
      if (e.code == 404 || msg.contains("PGRST202", ignoreCase = true) || msg.contains("Could not find the function", ignoreCase = true)) {
        val enc = URLEncoder.encode(id, "UTF-8")
        val patchPayload = JSONObject().apply {
          put("approval_status", approvalStatus.trim().lowercase())
          if (isVisible != null) put("is_visible", isVisible)
          if (!moderationNote.isNullOrBlank()) put("moderation_note", moderationNote.trim())
        }
        executeJson(baseRequestBuilder("/rest/v1/reviews?id=eq.$enc", accessToken).patch(patchPayload.toString().toRequestBody(jsonType)).build())
      } else {
        throw e
      }
    }
  }

  suspend fun adminDeleteReview(accessToken: String, id: String) {
    requireConfigured()
    val enc = URLEncoder.encode(id, "UTF-8")
    executeJson(baseRequestBuilder("/rest/v1/reviews?id=eq.$enc", accessToken).delete().build())
  }

  suspend fun adminToggleReviewVisibility(accessToken: String, id: String, isVisible: Boolean) {
    requireConfigured()
    val enc = URLEncoder.encode(id, "UTF-8")
    val payload = JSONObject().apply { put("is_visible", isVisible) }
    executeJson(baseRequestBuilder("/rest/v1/reviews?id=eq.$enc", accessToken).patch(payload.toString().toRequestBody(jsonType)).build())
  }

  suspend fun fetchHairstylePreferences(accessToken: String, userId: String): List<HairstylePreference> {
    requireConfigured()
    val req = baseRequestBuilder(
      "/rest/v1/hairstyle_preferences?customer_id=eq.$userId&select=*&order=created_at.desc&limit=20",
      accessToken,
    ).get().build()
    return try {
      val arr = JSONArray(executeJson(req))
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        HairstylePreference(
          id = o.getString("id"),
          customerId = o.getString("customer_id"),
          faceShape = o.optString("face_shape", ""),
          selectedHairstyle = o.optString("selected_hairstyle", ""),
          recommendedServiceId = o.optString("recommended_service_id").takeIf { it.isNotBlank() && it != "null" },
          hairstyleNotes = o.optString("hairstyle_notes", ""),
          isFavorite = o.optBoolean("is_favorite", true),
          createdAt = o.optString("created_at", ""),
        )
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  suspend fun saveHairstylePreference(
    accessToken: String,
    customerId: String,
    faceShape: String,
    selectedHairstyle: String,
    recommendedServiceId: String?,
    notes: String,
  ): HairstylePreference {
    requireConfigured()
    val payload = JSONObject().apply {
      put("customer_id", customerId)
      put("face_shape", faceShape.trim())
      put("selected_hairstyle", selectedHairstyle.trim())
      put("recommended_service_id", recommendedServiceId?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
      put("hairstyle_notes", notes.trim())
      put("is_favorite", true)
    }
    val req = baseRequestBuilder("/rest/v1/hairstyle_preferences", accessToken)
      .addHeader("Prefer", "return=representation")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val arr = JSONArray(executeJson(req, retries = 0))
    val o = arr.getJSONObject(0)
    return HairstylePreference(
      id = o.getString("id"),
      customerId = o.getString("customer_id"),
      faceShape = o.optString("face_shape", faceShape),
      selectedHairstyle = o.optString("selected_hairstyle", selectedHairstyle),
      recommendedServiceId = o.optString("recommended_service_id").takeIf { it.isNotBlank() && it != "null" },
      hairstyleNotes = o.optString("hairstyle_notes", notes),
      isFavorite = o.optBoolean("is_favorite", true),
      createdAt = o.optString("created_at", ""),
    )
  }

  suspend fun createMultiBookingSecure(
    accessToken: String,
    serviceIds: List<String>,
    stylistId: String?,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    customerNote: String?,
    offerId: String?,
    selectedHairstyle: String? = null,
    hairstyleNotes: String? = null,
  ): Booking {
    requireConfigured()
    val cleanStyle = selectedHairstyle?.trim()?.takeIf { it.isNotBlank() }
    val cleanStyleNotes = hairstyleNotes?.trim()?.takeIf { it.isNotBlank() }
    val payload = JSONObject().apply {
      put("p_service_ids", JSONArray(serviceIds))
      put("p_stylist_id", stylistId ?: JSONObject.NULL)
      put("p_booking_date", bookingDate)
      put("p_start_time", startTime)
      put("p_payment_method", paymentMethod)
      put("p_utr_reference", utrReference ?: JSONObject.NULL)
      put("p_customer_note", customerNote ?: JSONObject.NULL)
      put("p_offer_id", offerId ?: JSONObject.NULL)
      put("p_selected_hairstyle", cleanStyle ?: JSONObject.NULL)
      put("p_hairstyle_notes", cleanStyleNotes ?: JSONObject.NULL)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/create_multi_booking_secure", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val raw = try {
      executeJson(req, retries = 0)
    } catch (e: SupabaseApiException) {
      val msg = e.message.orEmpty()
      if (e.code == 404 || msg.contains("PGRST202", ignoreCase = true) || msg.contains("Could not find the function", ignoreCase = true)) {
        val legacyPayload = JSONObject().apply {
          put("p_service_ids", JSONArray(serviceIds))
          put("p_stylist_id", stylistId ?: JSONObject.NULL)
          put("p_booking_date", bookingDate)
          put("p_start_time", startTime)
          put("p_payment_method", paymentMethod)
          put("p_utr_reference", utrReference ?: JSONObject.NULL)
          put("p_customer_note", customerNote ?: JSONObject.NULL)
          put("p_offer_id", offerId ?: JSONObject.NULL)
        }
        val legacyReq = baseRequestBuilder("/rest/v1/rpc/create_multi_booking_secure", accessToken)
          .post(legacyPayload.toString().toRequestBody(jsonType))
          .build()
        try {
          executeJson(legacyReq, retries = 0)
        } catch (fallbackErr: SupabaseApiException) {
          throw mapBookingError(fallbackErr)
        }
      } else {
        throw mapBookingError(e)
      }
    }
    return parseBooking(JSONObject(raw))
  }

  suspend fun fetchErrorLogs(accessToken: String): List<AppErrorLog> {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/app_error_logs?select=*&order=created_at.desc&limit=50", accessToken).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      AppErrorLog(
        id = o.getString("id"),
        platform = o.optString("platform", "android"),
        screen = o.optString("screen", ""),
        errorMessage = o.optString("error_message", ""),
        stackTrace = o.optString("stack_trace", ""),
        appVersion = o.optString("app_version", "1.0"),
        createdAt = o.optString("created_at", ""),
      )
    }
  }

  suspend fun insertErrorLog(platform: String, screen: String, message: String, stackTrace: String, appVersion: String, accessToken: String?) {
    if (!SupabaseConfig.isConfigured) return
    val payload = JSONObject().apply {
      put("platform", platform)
      put("screen", screen)
      put("error_message", message.take(400))
      put("stack_trace", stackTrace.take(1500))
      put("app_version", appVersion)
    }
    runCatching {
      executeJson(baseRequestBuilder("/rest/v1/app_error_logs", accessToken).post(payload.toString().toRequestBody(jsonType)).build(), retries = 0)
    }
  }
}
