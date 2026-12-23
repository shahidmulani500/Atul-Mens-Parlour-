package com.example

import com.example.data.LocalSalonStore
import com.example.data.SalonRuleException
import com.example.data.SampleCatalogData
import com.example.util.SalonTimeAndValidation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Calendar

class LocalRepositoryTest {

  private fun futureIsoDate(daysAhead: Int = 5): String {
    val cal = SalonTimeAndValidation.nowCalendarIst()
    cal.add(Calendar.DAY_OF_YEAR, daysAhead)
    return SalonTimeAndValidation.formatDateIso(cal.time)
  }

  @Test
  fun demoSignIn_andSignUpRoleEnforcement() = runBlocking {
    val store = LocalSalonStore()

    val (_, admin) = store.signIn(SampleCatalogData.DEMO_ADMIN_EMAIL, SampleCatalogData.DEMO_ADMIN_PASS)
    assertTrue(admin.isAdmin)

    val (_, customer) = store.signIn(SampleCatalogData.DEMO_CUSTOMER_EMAIL, SampleCatalogData.DEMO_CUSTOMER_PASS)
    assertEquals("customer", customer.role)

    try {
      store.signIn(SampleCatalogData.DEMO_CUSTOMER_EMAIL, "WrongPass")
      fail("Expected SalonRuleException for incorrect password")
    } catch (_: SalonRuleException) {
      // Expected
    }

    val (_, newUser) = store.signUp("Kiran Patil", "9890123456", "kiran@test.com", "Pass@123")
    assertEquals("customer", newUser.role)
    assertEquals("Kiran", newUser.firstName)
  }

  @Test
  fun bookingRules_preventOverlap_closingTime_pastSlot_andHoldPending() = runBlocking {
    val store = LocalSalonStore()
    val (_, customer) = store.signIn(SampleCatalogData.DEMO_CUSTOMER_EMAIL, SampleCatalogData.DEMO_CUSTOMER_PASS)
    val date = futureIsoDate(7)

    // Book 45-min Haircut + Beard Combo at 11:00 -> occupies 11:00 to 11:45
    val booking = store.createBooking(
      customer = customer,
      serviceId = "svc-combo-cb",
      bookingDate = date,
      startTime = "11:00",
      paymentMethod = "upi",
      utrReference = "435699112233",
      customerNote = "Medium fade",
      offerId = "offer-atul20",
    )
    assertEquals("pending", booking.status)
    assertEquals("verification_pending", booking.paymentStatus) // UPI never auto-paid
    assertEquals(44, booking.discountInr) // 20% off 220
    assertEquals(176, booking.finalPriceInr)

    // Overlap into the 11:30 slot must be rejected (pending holds full duration)
    try {
      store.createBooking(
        customer = customer,
        serviceId = "svc-sig-cut",
        bookingDate = date,
        startTime = "11:30",
        paymentMethod = "cash",
        utrReference = null,
        customerNote = null,
        offerId = null,
      )
      fail("Expected overlap rejection for 11:30 slot")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("overlaps", ignoreCase = true))
    }

    // Slot ending after closing time must be rejected
    try {
      store.createBooking(
        customer = customer,
        serviceId = "svc-combo-cb",
        bookingDate = date,
        startTime = "21:15",
        paymentMethod = "cash",
        utrReference = null,
        customerNote = null,
        offerId = null,
      )
      fail("Expected closing time rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("closing", ignoreCase = true))
    }

    // Past date must be rejected
    try {
      store.createBooking(
        customer = customer,
        serviceId = "svc-sig-cut",
        bookingDate = "2020-01-01",
        startTime = "10:00",
        paymentMethod = "cash",
        utrReference = null,
        customerNote = null,
        offerId = null,
      )
      fail("Expected past slot rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("past", ignoreCase = true))
    }

    // Adjacent free slot at 11:45 must succeed
    val next = store.createBooking(
      customer = customer,
      serviceId = "svc-sig-cut",
      bookingDate = date,
      startTime = "11:45",
      paymentMethod = "cash",
      utrReference = null,
      customerNote = null,
      offerId = null,
    )
    assertEquals("unpaid", next.paymentStatus)
  }

  @Test
  fun fullFlow_customerRequest_adminActions_notifications_andPrivacy() = runBlocking {
    val store = LocalSalonStore()
    val (_, customer) = store.signIn(SampleCatalogData.DEMO_CUSTOMER_EMAIL, SampleCatalogData.DEMO_CUSTOMER_PASS)
    val date = futureIsoDate(8)

    val b1 = store.createBooking(
      customer = customer,
      serviceId = "svc-sig-cut",
      bookingDate = date,
      startTime = "14:00",
      paymentMethod = "upi",
      utrReference = "123456789012",
      customerNote = null,
      offerId = null,
    )

    // Privacy check: SlotBoardEntry only holds date/time/status/firstName
    val board = store.fetchSlotBoard(date)
    val entry = board.firstOrNull { it.bookingDate == date && it.startTime == "14:00" }
    assertNotNull(entry)
    assertEquals("pending", entry?.status)
    assertEquals("Rohan", entry?.firstName)

    // Admin received new booking alert
    val adminNotifs = store.fetchNotifications(SampleCatalogData.ADMIN_ID)
    assertTrue(adminNotifs.any { it.bookingId == b1.id && it.title == "New Booking Request" })

    // Admin accepts and verifies UPI payment
    store.adminUpdateBooking(b1.id, "confirmed")
    store.adminVerifyPayment(b1.id, "paid")
    val afterConfirm = store.fetchSlotBoard(date).first { it.startTime == "14:00" }
    assertEquals("booked", afterConfirm.status)

    // Customer received acceptance and payment confirmation alerts
    val custNotifs = store.fetchNotifications(customer.id)
    assertTrue(custNotifs.any { it.bookingId == b1.id && it.title == "Booking Accepted" })
    assertTrue(custNotifs.any { it.bookingId == b1.id && it.title == "Payment Confirmed" })

    // Admin rejects a second booking — reason required
    val b2 = store.createBooking(
      customer = customer,
      serviceId = "svc-beard-shave",
      bookingDate = date,
      startTime = "15:00",
      paymentMethod = "cash",
      utrReference = null,
      customerNote = null,
      offerId = null,
    )
    try {
      store.adminUpdateBooking(b2.id, "rejected", reason = "")
      fail("Expected rejection reason error")
    } catch (_: SalonRuleException) {
      // Expected
    }
    store.adminUpdateBooking(b2.id, "rejected", reason = "Shop closed for lunch")
    val rejected = store.fetchBookings(customer.id, isAdmin = false).first { it.id == b2.id }
    assertEquals("rejected", rejected.status)
    assertEquals("Shop closed for lunch", rejected.rejectionReason)
  }

  @Test
  fun catalog_containsFullMenuAndZeroReferenceBrandName() = runBlocking {
    val store = LocalSalonStore()
    val services = store.fetchServices()
    assertTrue("Expected full menu (>= 35 services), got ${services.size}", services.size >= 35)
    assertTrue(services.none { it.name.contains("hameedhiya", ignoreCase = true) })
    assertTrue(services.none { it.description.contains("hameedhiya", ignoreCase = true) })
    assertTrue(services.any { it.name == "Gold Facial" && it.priceInr == 1000 })
    assertTrue(services.any { it.name == "Stylish Beard" && it.priceInr == 70 })
  }
}
