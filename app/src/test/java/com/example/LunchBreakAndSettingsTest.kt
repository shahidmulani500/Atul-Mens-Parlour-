package com.example

import com.example.data.LocalSalonStore
import com.example.data.SalonRuleException
import com.example.model.Booking
import com.example.model.UserProfile
import com.example.model.WorkingHour
import com.example.util.SalonTimeAndValidation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Calendar

class LunchBreakAndSettingsTest {

  private fun futureDate(daysAhead: Int = 7): String {
    val cal = SalonTimeAndValidation.nowCalendarIst()
    cal.add(Calendar.DAY_OF_YEAR, daysAhead)
    return SalonTimeAndValidation.formatDateIso(cal.time)
  }

  private fun createStore(): Pair<LocalSalonStore, Pair<UserProfile, UserProfile>> {
    val admin = UserProfile(
      id = "admin-lb-1",
      fullName = "Atul Tathe",
      firstName = "Atul",
      mobile = "9028502770",
      email = "admin@atulsalon.local",
      username = "Atul2026",
      role = "admin",
      phoneVerified = true,
    )
    val customer = UserProfile(
      id = "cust-lb-1",
      fullName = "Aarav Kulkarni",
      firstName = "Aarav",
      mobile = "9876543210",
      email = "aarav@atulsalon.local",
      role = "customer",
      phoneVerified = true,
    )
    val store = LocalSalonStore(
      seedUsers = listOf(admin, customer),
      seedPasswordPlaintext = mapOf(
        admin.id to "AdminPass1",
        customer.id to "CustPass1",
      ),
    )
    return store to (admin to customer)
  }

  @Test
  fun computeDaySlots_excludesAllSlotsOverlappingDefaultLunchBreak() {
    val date = futureDate(5)
    val hours = (0..6).map { WorkingHour(it, "Day $it", true, "09:00", "21:00") }
    val slots30 = SalonTimeAndValidation.computeDaySlots(
      isoDate = date,
      serviceDurationMinutes = 30,
      intervalMinutes = 30,
      workingHours = hours,
      blockedSlots = emptyList(),
      slotBoardEntries = emptyList(),
      includePastSlots = false,
      lunchBreakEnabled = true,
      lunchBreakStart = "14:00",
      lunchBreakEnd = "17:00",
    ).map { it.time24 }

    // 1:30 PM (13:30–14:00) and 5:00 PM (17:00–17:30) MUST remain available.
    assertTrue("Expected 13:30 to be available for 30-min service", slots30.contains("13:30"))
    assertTrue("Expected 17:00 to be available", slots30.contains("17:00"))

    // Every slot from 2:00 PM through 4:30 PM MUST be removed.
    listOf("14:00", "14:30", "15:00", "15:30", "16:00", "16:30").forEach { blocked ->
      assertFalse("Expected $blocked to be excluded during lunch break", slots30.contains(blocked))
    }

    // 45-min service starting at 13:30 overlaps 14:00–14:15, so it MUST be excluded.
    val slots45 = SalonTimeAndValidation.computeDaySlots(
      isoDate = date,
      serviceDurationMinutes = 45,
      intervalMinutes = 30,
      workingHours = hours,
      blockedSlots = emptyList(),
      slotBoardEntries = emptyList(),
      includePastSlots = false,
      lunchBreakEnabled = true,
      lunchBreakStart = "14:00",
      lunchBreakEnd = "17:00",
    ).map { it.time24 }
    assertTrue(slots45.contains("13:00"))
    assertFalse("Expected 13:30 to be excluded for 45-min service", slots45.contains("13:30"))
    assertTrue(slots45.contains("17:00"))
  }

  @Test
  fun findLunchOverlapBookings_flagsExistingActiveOverlapsWithoutDeleting() {
    val existingOverlap = Booking(
      id = "b-overlap",
      bookingCode = "AT-101",
      customerId = "c1",
      walkInName = null,
      walkInMobile = null,
      serviceId = "s1",
      serviceName = "Haircut",
      priceInr = 150,
      durationMinutes = 30,
      offerId = null,
      discountInr = 0,
      finalPriceInr = 150,
      bookingDate = futureDate(3),
      startTime = "14:30",
      endTime = "15:00",
      status = "confirmed",
      paymentMethod = "cash",
      paymentStatus = "unpaid",
      utrReference = null,
      rejectionReason = null,
      customerNote = null,
      requestedRescheduleDate = null,
      requestedRescheduleTime = null,
      isWalkIn = false,
    )
    val validMorning = existingOverlap.copy(id = "b-ok", startTime = "11:00", endTime = "11:30")
    val cancelledOverlap = existingOverlap.copy(id = "b-cancel", status = "cancelled")

    val flagged = SalonTimeAndValidation.findLunchOverlapBookings(
      bookings = listOf(existingOverlap, validMorning, cancelledOverlap),
      lunchBreakEnabled = true,
      lunchBreakStart = "14:00",
      lunchBreakEnd = "17:00",
    )
    assertEquals(listOf("b-overlap"), flagged.map { it.id })
  }

  @Test
  fun localStore_rejectsBookingWalkInAndRescheduleDuringLunchBreak() = runBlocking {
    val (store, users) = createStore()
    val (_, customer) = users
    val date = futureDate(6)
    val serviceId = store.fetchServices().first { it.durationMinutes == 30 }.id

    // Booking at 14:00 must fail with exact break message.
    try {
      store.createBooking(
        customer = customer,
        serviceId = serviceId,
        bookingDate = date,
        startTime = "14:00",
        paymentMethod = "cash",
        utrReference = null,
        customerNote = null,
        offerId = null,
      )
      fail("Expected booking during lunch break to fail")
    } catch (e: SalonRuleException) {
      assertEquals(
        "Atul Salon is closed for lunch and rest between 2:00 PM and 5:00 PM. Please select another appointment time.",
        e.message,
      )
    }

    // Walk-in at 15:30 must also fail.
    try {
      store.createWalkIn("Walk In", "9876543211", serviceId, date, "15:30", "cash", true)
      fail("Expected walk-in during lunch break to fail")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("2:00 PM and 5:00 PM"))
    }

    // Booking at 13:30 (ends at 14:00) and 17:00 must succeed.
    val b1330 = store.createBooking(customer, serviceId, date, "13:30", "cash", null, null, null)
    val b1700 = store.createBooking(customer, serviceId, date, "17:00", "cash", null, null, null)
    assertEquals("13:30", b1330.startTime)
    assertEquals("17:00", b1700.startTime)

    // Reschedule into lunch break must fail.
    try {
      store.requestReschedule(customer.id, b1330.id, date, "16:00")
      fail("Expected customer reschedule into lunch break to fail")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("2:00 PM and 5:00 PM"))
    }
    try {
      store.adminUpdateBooking(b1330.id, "reschedule", null, date, "14:30")
      fail("Expected admin reschedule into lunch break to fail")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("2:00 PM and 5:00 PM"))
    }
  }

  @Test
  fun localStore_customerProfileUpdatePreservesRoleAndRegistrationToggleWorks() = runBlocking {
    val (store, users) = createStore()
    val (_, customer) = users

    // Customer can update personal details, and role stays strictly 'customer'.
    val updated = store.updateProfile(
      userId = customer.id,
      fullName = "Aarav S. Kulkarni",
      mobile = "9876543210",
      themeMode = "dark",
      accentColor = "#EE8E2E",
      notificationsEnabled = false,
      preferredLanguage = "mr",
      email = "aarav.new@atulsalon.local",
    )
    assertEquals("customer", updated.role)
    assertEquals("Aarav S. Kulkarni", updated.fullName)
    assertEquals("aarav.new@atulsalon.local", updated.email)
    assertEquals("mr", updated.preferredLanguage)

    // Admin disables customer registration -> signup blocked.
    val settings = store.fetchShopSettings()
    store.saveShopSettings(settings.copy(registrationEnabled = false, paymentInstructions = "Pay at desk"))
    assertEquals("Pay at desk", store.fetchShopSettings().paymentInstructions)
    assertFalse(store.fetchShopSettings().registrationEnabled)

    try {
      store.signUp("New User", "9890001122", "new@atulsalon.local", "ValidPass1")
      fail("Expected signup to be blocked when registrationEnabled is false")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("paused", ignoreCase = true))
    }
  }
}
