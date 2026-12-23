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

class SupabaseApiException(message: String, val code: Int = 0) : Exception(message)

/**
 * Real Supabase Auth + PostgREST + RPC + Realtime WebSocket client using OkHttp and org.json.
 * No hardcoded keys, no service_role key on client, zero mock fallbacks.
 */
class SupabaseClient {

  private val jsonType = "application/json; charset=utf-8".toMediaType()
  private val http = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .writeTimeout(25, TimeUnit.SECONDS)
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

  private suspend fun executeJson(request: Request): String = withContext(Dispatchers.IO) {
    http.newCall(request).execute().use { resp ->
      val body = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw SupabaseApiException(extractErrorMessage(body, resp.code), resp.code)
      }
      body
    }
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

  // ---- AUTH ----

  suspend fun signUp(
    fullName: String,
    mobile: String,
    email: String,
    password: String,
  ): Pair<AuthSession?, Boolean> {
    requireConfigured()
    val payload = JSONObject().apply {
      put("email", email.trim())
      put("password", password)
      put("data", JSONObject().apply {
        put("full_name", fullName.trim())
        put("mobile", mobile.trim())
      })
    }
    val req = baseRequestBuilder("/auth/v1/signup")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    val body = JSONObject(executeJson(req))
    val token = body.optString("access_token")
    val refresh = body.optString("refresh_token")
    val userObj = body.optJSONObject("user")
    val userId = userObj?.optString("id").orEmpty()
    return if (token.isNotBlank() && userId.isNotBlank()) {
      AuthSession(token, refresh, userId, email.trim()) to false
    } else {
      // Email confirmation enabled in Supabase
      null to true
    }
  }

  suspend fun signIn(email: String, password: String): AuthSession {
    requireConfigured()
    val payload = JSONObject().apply {
      put("email", email.trim())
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
      email = user.optString("email", email.trim()),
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

  suspend fun sendPasswordReset(email: String) {
    requireConfigured()
    val payload = JSONObject().apply { put("email", email.trim()) }
    val req = baseRequestBuilder("/auth/v1/recover")
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    executeJson(req)
  }

  suspend fun changePassword(accessToken: String, newPassword: String) {
    requireConfigured()
    val payload = JSONObject().apply { put("password", newPassword) }
    val req = baseRequestBuilder("/auth/v1/user", accessToken)
      .put(payload.toString().toRequestBody(jsonType))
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
      shopName = o.optString("shop_name", "Atul Saloon"),
      ownerName = o.optString("owner_name", "Atul Tathe"),
      ownerMobile = o.optString("owner_mobile", "9028502770"),
      upiId = o.optString("upi_id", "shahidmulani500@oksbi"),
      upiPayeeName = o.optString("upi_payee_name", "Atul Saloon"),
      timezone = o.optString("timezone", "Asia/Kolkata"),
      slotIntervalMinutes = o.optInt("slot_interval_minutes", 30),
      cancellationWindowHours = o.optInt("cancellation_window_hours", 2),
      address = o.optString("address", "Daund, Pune, Maharashtra, Pin - 413801"),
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
  ) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("full_name", fullName.trim())
      put("mobile", mobile.trim())
      themeMode?.let { put("theme_mode", it) }
      accentColor?.let { put("accent_color", it) }
      notificationsEnabled?.let { put("notifications_enabled", it) }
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
  ): Booking {
    requireConfigured()
    val payload = JSONObject().apply {
      put("p_service_id", serviceId)
      put("p_booking_date", bookingDate)
      put("p_start_time", startTime)
      put("p_payment_method", paymentMethod)
      put("p_utr_reference", utrReference ?: JSONObject.NULL)
      put("p_customer_note", customerNote ?: JSONObject.NULL)
      put("p_offer_id", offerId ?: JSONObject.NULL)
    }
    val req = baseRequestBuilder("/rest/v1/rpc/create_booking_secure", accessToken)
      .post(payload.toString().toRequestBody(jsonType))
      .build()
    return parseBooking(JSONObject(executeJson(req)))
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
  ) {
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
    executeJson(req)
  }

  suspend fun adminFetchCustomers(accessToken: String): List<UserProfile> {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/profiles?select=*&order=created_at.desc", accessToken).get().build()
    val arr = JSONArray(executeJson(req))
    return (0 until arr.length()).map { parseProfile(arr.getJSONObject(it)) }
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
      put("is_popular", service.isPopular)
      put("is_active", service.isActive)
      put("sort_order", service.sortOrder)
    }
    val req = if (isNew) {
      baseRequestBuilder("/rest/v1/services", accessToken)
        .post(payload.toString().toRequestBody(jsonType)).build()
    } else {
      baseRequestBuilder("/rest/v1/services?id=eq.${service.id}", accessToken)
        .patch(payload.toString().toRequestBody(jsonType)).build()
    }
    executeJson(req)
  }

  suspend fun adminDeleteService(accessToken: String, serviceId: String) {
    requireConfigured()
    val req = baseRequestBuilder("/rest/v1/services?id=eq.$serviceId", accessToken).delete().build()
    executeJson(req)
  }

  suspend fun adminSaveOffer(accessToken: String, offer: SalonOffer, isNew: Boolean) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("title", offer.title.trim())
      put("subtitle", offer.subtitle.trim())
      put("discount_percent", offer.discountPercent)
      put("valid_from", offer.validFrom)
      put("valid_to", offer.validTo)
      put("is_active", offer.isActive)
    }
    val req = if (isNew) {
      baseRequestBuilder("/rest/v1/offers", accessToken)
        .post(payload.toString().toRequestBody(jsonType)).build()
    } else {
      baseRequestBuilder("/rest/v1/offers?id=eq.${offer.id}", accessToken)
        .patch(payload.toString().toRequestBody(jsonType)).build()
    }
    executeJson(req)
  }

  suspend fun adminSaveShopSettings(accessToken: String, settings: ShopSettings) {
    requireConfigured()
    val payload = JSONObject().apply {
      put("shop_name", settings.shopName.trim())
      put("owner_name", settings.ownerName.trim())
      put("owner_mobile", settings.ownerMobile.trim())
      put("upi_id", settings.upiId.trim())
      put("upi_payee_name", settings.upiPayeeName.trim())
      put("slot_interval_minutes", settings.slotIntervalMinutes)
      put("cancellation_window_hours", settings.cancellationWindowHours)
      put("address", settings.address.trim())
    }
    val req = baseRequestBuilder("/rest/v1/shop_settings?id=eq.1", accessToken)
      .patch(payload.toString().toRequestBody(jsonType)).build()
    executeJson(req)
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

  // ---- REALTIME WEBSOCKET (Supabase Phoenix Channels) ----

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
                listOf("slot_board", "bookings", "notifications", "services", "offers").forEach { tbl ->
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

  private fun parseProfile(o: JSONObject): UserProfile = UserProfile(
    id = o.getString("id"),
    fullName = o.optString("full_name", "Customer"),
    firstName = o.optString("first_name", "Guest"),
    mobile = o.optString("mobile", ""),
    email = o.optString("email", ""),
    role = o.optString("role", "customer"),
    themeMode = o.optString("theme_mode", "light"),
    accentColor = o.optString("accent_color", "#EE8E2E"),
    notificationsEnabled = o.optBoolean("notifications_enabled", true),
    createdAt = o.optString("created_at", ""),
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
  )
}
