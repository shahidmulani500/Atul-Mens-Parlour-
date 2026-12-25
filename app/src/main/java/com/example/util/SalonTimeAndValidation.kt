package com.example.util

import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.ComputedSlot
import com.example.model.DateChipData
import com.example.model.SalonOffer
import com.example.model.SlotBoardEntry
import com.example.model.SlotState
import com.example.model.WorkingHour
import java.net.URLEncoder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * High-performance IST date, slot conflict, currency, and validation utilities.
 * Uses ThreadLocal formatters and precompiled Regex to avoid UI-thread allocations during scrolling.
 */
object SalonTimeAndValidation {

  val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
  private val IN_LOCALE = Locale("en", "IN")

  private val isoFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
      timeZone = IST
      isLenient = false
    }
  }

  private val shortDayFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("EEE", Locale.US).apply {
      timeZone = IST
    }
  }

  private val dayNumFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("d", Locale.US).apply {
      timeZone = IST
    }
  }

  private val dayMonthFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("d MMM", Locale.US).apply {
      timeZone = IST
    }
  }

  private val friendlyFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("EEE, d MMM", Locale.US).apply {
      timeZone = IST
    }
  }

  private val inrFmt = object : ThreadLocal<NumberFormat>() {
    override fun initialValue(): NumberFormat = NumberFormat.getIntegerInstance(IN_LOCALE)
  }

  private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
  private val MOBILE_REGEX = Regex("^[6-9][0-9]{9}$")
  private val UTR_REGEX = Regex("^[A-Za-z0-9_-]{6,40}$")
  private val UPI_REGEX = Regex("^[A-Za-z0-9._-]{2,64}@[A-Za-z0-9.-]{2,32}$")

  fun nowCalendarIst(): Calendar = Calendar.getInstance(IST)

  fun todayIsoDate(): String = formatDateIso(nowCalendarIst().time)

  fun formatDateIso(date: Date): String = isoFmt.get()!!.format(date)

  fun parseIsoDate(isoDate: String): Date? = runCatching {
    isoFmt.get()!!.parse(isoDate)
  }.getOrNull()

  fun upcomingDates(daysCount: Int = 14): List<String> {
    val cal = nowCalendarIst()
    return List(daysCount) { offset ->
      if (offset > 0) cal.add(Calendar.DAY_OF_YEAR, 1)
      formatDateIso(cal.time)
    }
  }

  fun upcomingDateChips(daysCount: Int = 14): List<DateChipData> {
    val cal = nowCalendarIst()
    val today = formatDateIso(cal.time)
    return List(daysCount) { offset ->
      if (offset > 0) cal.add(Calendar.DAY_OF_YEAR, 1)
      val date = cal.time
      val iso = formatDateIso(date)
      DateChipData(
        isoDate = iso,
        topLabel = if (iso == today) "Today" else shortDayFmt.get()!!.format(date),
        bottomLabel = dayMonthFmt.get()!!.format(date),
      )
    }
  }

  fun dayOfWeekIndex(isoDate: String): Int {
    val date = parseIsoDate(isoDate) ?: return 1
    val cal = Calendar.getInstance(IST).apply { time = date }
    return cal.get(Calendar.DAY_OF_WEEK) - 1 // 0 = Sunday .. 6 = Saturday
  }

  fun shortDayLabel(isoDate: String): String {
    val date = parseIsoDate(isoDate) ?: return ""
    return shortDayFmt.get()!!.format(date)
  }

  fun dayNumberLabel(isoDate: String): String {
    val date = parseIsoDate(isoDate) ?: return ""
    return dayNumFmt.get()!!.format(date)
  }

  fun friendlyDate(isoDate: String): String {
    val cal = nowCalendarIst()
    val today = formatDateIso(cal.time)
    if (isoDate == today) return "Today"
    cal.add(Calendar.DAY_OF_YEAR, 1)
    if (isoDate == formatDateIso(cal.time)) return "Tomorrow"
    val date = parseIsoDate(isoDate) ?: return isoDate
    return friendlyFmt.get()!!.format(date)
  }

  fun istGreeting(): String {
    val hour = nowCalendarIst().get(Calendar.HOUR_OF_DAY)
    return when {
      hour < 12 -> "Good morning!"
      hour < 17 -> "Good afternoon!"
      else -> "Good evening!"
    }
  }

  fun normalizeTime24(raw: String): String {
    val trimmed = raw.trim()
    val colon = trimmed.indexOf(':')
    if (colon <= 0) return trimmed
    val h = trimmed.substring(0, colon).toIntOrNull() ?: 0
    val mEnd = trimmed.indexOf(':', colon + 1).let { if (it == -1) trimmed.length else it }
    val m = trimmed.substring(colon + 1, mEnd).toIntOrNull() ?: 0
    val hh = if (h < 10) "0$h" else "$h"
    val mm = if (m < 10) "0$m" else "$m"
    return "$hh:$mm"
  }

  fun timeToMinutes(time24: String): Int {
    val trimmed = time24.trim()
    val colon = trimmed.indexOf(':')
    if (colon <= 0) return 0
    val h = trimmed.substring(0, colon).toIntOrNull() ?: 0
    val mEnd = trimmed.indexOf(':', colon + 1).let { if (it == -1) trimmed.length else it }
    val m = trimmed.substring(colon + 1, mEnd).toIntOrNull() ?: 0
    return h * 60 + m
  }

  fun minutesToTime24(minutes: Int): String {
    val clamped = minutes.coerceIn(0, 23 * 60 + 59)
    val h = clamped / 60
    val m = clamped % 60
    val hh = if (h < 10) "0$h" else "$h"
    val mm = if (m < 10) "0$m" else "$m"
    return "$hh:$mm"
  }

  fun formatTime12(time24: String): String {
    val total = timeToMinutes(time24)
    val h24 = total / 60
    val min = total % 60
    val amPm = if (h24 >= 12) "PM" else "AM"
    val h12 = when {
      h24 == 0 -> 12
      h24 > 12 -> h24 - 12
      else -> h24
    }
    val mm = if (min < 10) "0$min" else "$min"
    return "$h12:$mm $amPm"
  }

  fun formatInr(amount: Int): String = "₹${inrFmt.get()!!.format(amount)}"

  fun computeDiscountedPrice(priceInr: Int, offer: SalonOffer?): Pair<Int, Int> {
    if (offer == null || !offer.isActive) return 0 to priceInr
    val discount = (priceInr * offer.discountPercent) / 100
    return discount to (priceInr - discount).coerceAtLeast(0)
  }

  fun hasOverlap(startA: Int, endA: Int, startB: Int, endB: Int): Boolean =
    startA < endB && endA > startB

  private data class MinuteBlock(val start: Int, val end: Int, val reason: String)
  private data class MinuteEntry(val start: Int, val end: Int, val status: String, val firstName: String)

  const val DEFAULT_LUNCH_START = "14:00"
  const val DEFAULT_LUNCH_END = "17:00"
  const val DEFAULT_LUNCH_BANNER = "LUNCH & REST BREAK – 2:00 PM to 5:00 PM"

  /**
   * Returns true if [startTime24, startTime24 + durationMinutes) overlaps the salon lunch & rest break.
   * For the default 14:00–17:00 break and a 30-min service:
   * - 13:30–14:00 -> false (available)
   * - 14:00–16:30 -> true (blocked)
   * - 17:00–17:30 -> false (available)
   */
  fun isInLunchBreak(
    startTime24: String,
    durationMinutes: Int,
    lunchBreakEnabled: Boolean = true,
    lunchBreakStart: String = DEFAULT_LUNCH_START,
    lunchBreakEnd: String = DEFAULT_LUNCH_END,
  ): Boolean {
    if (!lunchBreakEnabled) return false
    val startMin = timeToMinutes(startTime24)
    val endMin = startMin + durationMinutes.coerceAtLeast(10)
    val lunchStartMin = timeToMinutes(lunchBreakStart)
    val lunchEndMin = timeToMinutes(lunchBreakEnd)
    if (lunchEndMin <= lunchStartMin) return false
    return hasOverlap(startMin, endMin, lunchStartMin, lunchEndMin)
  }

  fun lunchBreakMessage(
    lunchBreakStart: String = DEFAULT_LUNCH_START,
    lunchBreakEnd: String = DEFAULT_LUNCH_END,
  ): String =
    "Atul Salon is closed for lunch and rest between ${formatTime12(lunchBreakStart)} and ${formatTime12(lunchBreakEnd)}. Please select another appointment time."

  fun lunchBreakBannerLabel(
    lunchBreakStart: String = DEFAULT_LUNCH_START,
    lunchBreakEnd: String = DEFAULT_LUNCH_END,
  ): String =
    "LUNCH & REST BREAK – ${formatTime12(lunchBreakStart)} to ${formatTime12(lunchBreakEnd)}"

  fun findLunchOverlapBookings(
    bookings: List<Booking>,
    lunchBreakEnabled: Boolean = true,
    lunchBreakStart: String = DEFAULT_LUNCH_START,
    lunchBreakEnd: String = DEFAULT_LUNCH_END,
  ): List<Booking> {
    if (!lunchBreakEnabled) return emptyList()
    val lunchStartMin = timeToMinutes(lunchBreakStart)
    val lunchEndMin = timeToMinutes(lunchBreakEnd)
    if (lunchEndMin <= lunchStartMin) return emptyList()
    return bookings
      .filter { b ->
        b.status in setOf("pending", "confirmed") &&
          hasOverlap(timeToMinutes(b.startTime), timeToMinutes(b.endTime), lunchStartMin, lunchEndMin)
      }
      .sortedWith(compareBy({ it.bookingDate }, { it.startTime }))
  }

  /**
   * Computes slots for a given date in Asia/Kolkata with pre-parsed minute intervals (O(n) fast loop):
   * - respects working hours & closing time (service must finish <= closeTime)
   * - removes all slots overlapping the salon lunch & rest break (default 2:00 PM – 5:00 PM)
   * - respects full service duration for overlap detection
   * - hides past slots by default
   */
  fun computeDaySlots(
    isoDate: String,
    serviceDurationMinutes: Int,
    intervalMinutes: Int,
    workingHours: List<WorkingHour>,
    blockedSlots: List<BlockedSlot>,
    slotBoardEntries: List<SlotBoardEntry>,
    includePastSlots: Boolean = false,
    lunchBreakEnabled: Boolean = true,
    lunchBreakStart: String = DEFAULT_LUNCH_START,
    lunchBreakEnd: String = DEFAULT_LUNCH_END,
  ): List<ComputedSlot> {
    val dow = dayOfWeekIndex(isoDate)
    val hours = workingHours.firstOrNull { it.dayOfWeek == dow }
      ?: WorkingHour(dow, "", true, "09:00", "21:00")
    if (!hours.isOpen) return emptyList()

    val dateBlocks = blockedSlots.filter { it.blockDate == isoDate }
    val fullDayBlock = dateBlocks.firstOrNull { it.isFullDay }
    if (fullDayBlock != null) {
      return listOf(
        ComputedSlot(
          time24 = normalizeTime24(hours.openTime),
          displayLabel = "Closed",
          endTime24 = normalizeTime24(hours.closeTime),
          state = SlotState.BLOCKED,
          reason = fullDayBlock.reason.ifBlank { "Holiday / Closed" },
        )
      )
    }

    val openMin = timeToMinutes(hours.openTime)
    val closeMin = timeToMinutes(hours.closeTime)
    val step = intervalMinutes.coerceAtLeast(15)
    val duration = serviceDurationMinutes.coerceAtLeast(15)

    val nowCal = nowCalendarIst()
    val today = formatDateIso(nowCal.time)
    val nowMinutes = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)

    // Pre-parse minute ranges once before iterating slots
    val parsedBlocks = dateBlocks.mapNotNull { blk ->
      if (!blk.isFullDay && blk.startTime != null && blk.endTime != null) {
        MinuteBlock(timeToMinutes(blk.startTime), timeToMinutes(blk.endTime), blk.reason)
      } else null
    }
    val parsedEntries = slotBoardEntries
      .asSequence()
      .filter { it.bookingDate == isoDate }
      .map { MinuteEntry(timeToMinutes(it.startTime), timeToMinutes(it.endTime), it.status, it.firstName) }
      .toList()

    val lunchStartMin = timeToMinutes(lunchBreakStart)
    val lunchEndMin = timeToMinutes(lunchBreakEnd)
    val applyLunchBreak = lunchBreakEnabled && lunchEndMin > lunchStartMin

    val result = ArrayList<ComputedSlot>(((closeMin - openMin) / step).coerceAtLeast(0) + 1)
    var cursor = openMin
    while (cursor + duration <= closeMin) {
      val slotStart = cursor
      val slotEnd = cursor + duration
      if (applyLunchBreak && hasOverlap(slotStart, slotEnd, lunchStartMin, lunchEndMin)) {
        cursor += step
        continue
      }
      val isPast = (isoDate < today) || (isoDate == today && slotStart <= nowMinutes)

      val partialBlock = parsedBlocks.firstOrNull { hasOverlap(slotStart, slotEnd, it.start, it.end) }
      val conflict = parsedEntries.firstOrNull { hasOverlap(slotStart, slotEnd, it.start, it.end) }

      val state = when {
        partialBlock != null -> SlotState.BLOCKED
        conflict != null && conflict.status == "booked" -> SlotState.BOOKED
        conflict != null && conflict.status == "pending" -> SlotState.PENDING
        isPast -> SlotState.PAST
        else -> SlotState.FREE
      }

      if (includePastSlots || state != SlotState.PAST) {
        val start24 = minutesToTime24(slotStart)
        result.add(
          ComputedSlot(
            time24 = start24,
            displayLabel = formatTime12(start24),
            endTime24 = minutesToTime24(slotEnd),
            state = state,
            firstName = conflict?.firstName,
            reason = partialBlock?.reason,
          )
        )
      }
      cursor += step
    }
    return result
  }

  fun buildUpiPaymentUri(
    upiId: String,
    payeeName: String,
    amountInr: Int,
    note: String,
  ): String {
    val cleanId = upiId.trim()
    val encName = URLEncoder.encode(payeeName.trim(), "UTF-8")
    val encNote = URLEncoder.encode(note.trim(), "UTF-8")
    val amountStr = String.format(Locale.US, "%d.00", amountInr.coerceAtLeast(0))
    return "upi://pay?pa=$cleanId&pn=$encName&am=$amountStr&cu=INR&tn=$encNote"
  }

  // Input Validators (precompiled regexes)
  fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())
  fun isValidOptionalEmail(email: String): Boolean = email.trim().isEmpty() || EMAIL_REGEX.matches(email.trim())
  fun isValidIndianMobile(mobile: String): Boolean = MOBILE_REGEX.matches(normalizeIndianMobile(mobile))
  fun normalizeIndianMobile(mobile: String): String {
    val digits = mobile.filter(Char::isDigit)
    return if (digits.length == 12 && digits.startsWith("91")) digits.drop(2) else digits
  }
  fun isValidName(name: String): Boolean = name.trim().length >= 2
  fun isValidPassword(password: String): Boolean = password.length >= 8
  fun isValidAdminPassword(password: String): Boolean = password.length >= 8
  fun isValidPin(pin: String): Boolean = pin.length in 4..6 && pin.all(Char::isDigit)
  fun isValidUtr(utr: String): Boolean = UTR_REGEX.matches(utr.trim())
  fun isValidUpiId(upiId: String): Boolean = UPI_REGEX.matches(upiId.trim())

  /** Returns true if a booking is at least [windowHours] in the future (Asia/Kolkata). */
  fun isAtLeastHoursAhead(isoDate: String, startTime24: String, windowHours: Int = 2): Boolean {
    val parsedDate = parseIsoDate(isoDate) ?: return false
    val mins = timeToMinutes(startTime24)
    val slotCal = Calendar.getInstance(IST).apply {
      time = parsedDate
      set(Calendar.HOUR_OF_DAY, mins / 60)
      set(Calendar.MINUTE, mins % 60)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val diffMs = slotCal.timeInMillis - nowCalendarIst().timeInMillis
    return diffMs >= windowHours * 3600_000L
  }

  /** Simple semver comparison: returns true if [latest] > [current]. */
  fun isNewerVersion(latest: String, current: String): Boolean {
    val lParts = latest.trim().split('.').map { it.toIntOrNull() ?: 0 }
    val cParts = current.trim().split('.').map { it.toIntOrNull() ?: 0 }
    val max = maxOf(lParts.size, cParts.size)
    for (i in 0 until max) {
      val l = lParts.getOrElse(i) { 0 }
      val c = cParts.getOrElse(i) { 0 }
      if (l != c) return l > c
    }
    return false
  }
}
