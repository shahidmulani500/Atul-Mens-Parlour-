package com.example

import com.example.data.LocalSalonStore
import com.example.data.SalonRuleException
import com.example.model.SalonOffer
import com.example.model.UserProfile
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

  private fun createTestStore(): Pair<LocalSalonStore, Pair<UserProfile, UserProfile>> {
    val admin = UserProfile(
      id = "test-admin-1",
      fullName = "Atul Tathe",
      firstName = "Atul",
      mobile = "9028502770",
      email = "admin@test.local",
      username = "Atul2026",
      role = "admin",
      phoneVerified = true,
    )
    val customer = UserProfile(
      id = "test-cust-1",
      fullName = "Rohan Deshmukh",
      firstName = "Rohan",
      mobile = "9876543210",
      email = "rohan@test.local",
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
  fun signUpUniqueMobile_passwordMin8_andAdminSignInLockout() = runBlocking {
    val (store, users) = createTestStore()
    val (adminSeed, customerSeed) = users

    // Admin can sign in via username "Atul2026" with 8-char password
    val (_, admin) = store.signIn("Atul2026", "AdminPass1")
    assertTrue(admin.isAdmin)
    assertEquals(adminSeed.id, admin.id)

    // Customer can sign in via 10-digit mobile + password only (no OTP)
    val (_, customer) = store.signIn(customerSeed.mobile, "CustPass1")
    assertEquals("customer", customer.role)

    // Wrong password rejected
    try {
      store.signIn(customerSeed.mobile, "WrongPass1")
      fail("Expected SalonRuleException for incorrect password")
    } catch (_: SalonRuleException) {
      // Expected
    }

    // Registration works without OTP (name, mobile, email, password >= 8)
    val (_, newUser) = store.signUp(
      fullName = "Kiran Patil",
      mobile = "9890123456",
      email = "kiran@test.local",
      password = "UserPass1",
    )
    assertEquals("customer", newUser.role)
    assertEquals("Kiran", newUser.firstName)
    assertEquals("kiran@test.local", newUser.email)

    // Duplicate mobile rejected (TC02)
    try {
      store.signUp(
        fullName = "Duplicate Mobile",
        mobile = "9890123456",
        email = "dup@test.local",
        password = "UserPass1",
      )
      fail("Expected duplicate mobile rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("already", ignoreCase = true))
    }

    // Duplicate email rejected (TC03)
    try {
      store.signUp(
        fullName = "Duplicate Email",
        mobile = "9890999999",
        email = "kiran@test.local",
        password = "UserPass1",
      )
      fail("Expected duplicate email rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("already", ignoreCase = true))
    }

    // Invalid mobile number rejected (TC04)
    try {
      store.signUp(
        fullName = "Invalid Mobile",
        mobile = "12345",
        email = "valid@test.local",
        password = "UserPass1",
      )
      fail("Expected invalid mobile rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("valid", ignoreCase = true))
    }

    // Alphabetic mobile rejected (TC08)
    try {
      store.signUp(
        fullName = "Alpha Mobile",
        mobile = "ABCDEFGHIJ",
        email = "alpha@test.local",
        password = "UserPass1",
      )
      fail("Expected alphabetic mobile rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("valid", ignoreCase = true))
    }

    // Invalid email rejected (TC05)
    try {
      store.signUp(
        fullName = "Invalid Email",
        mobile = "9890111222",
        email = "not-an-email",
        password = "UserPass1",
      )
      fail("Expected invalid email rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("valid", ignoreCase = true))
    }

    // Empty full name rejected (TC07)
    try {
      store.signUp(
        fullName = "   ",
        mobile = "9890111222",
        email = "emptyname@test.local",
        password = "UserPass1",
      )
      fail("Expected empty name rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("name", ignoreCase = true))
    }

    // Short (<8 char) password rejected (TC06)
    try {
      store.signUp(
        fullName = "Short Pass",
        mobile = "9890989098",
        email = "short@test.local",
        password = "short77",
      )
      fail("Expected min 8-char password rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("8", ignoreCase = true))
    }

    // Password reset call succeeds for known email
    store.sendPasswordReset("kiran@test.local", "atulsalon://reset-password")

    // 5 failed admin attempts lock Atul2026 login
    repeat(5) {
      try {
        store.signIn("Atul2026", "WrongPass99")
        fail("Expected rejection on wrong admin password")
      } catch (_: SalonRuleException) {
        // Expected
      }
    }
    try {
      store.signIn("Atul2026", "AdminPass1")
      fail("Expected lockout after 5 wrong attempts")
    } catch (e: SalonRuleException) {
      val msg = e.message.orEmpty()
      assertTrue(msg.contains("locked", ignoreCase = true) || msg.contains("too many", ignoreCase = true))
    }
  }

  @Test
  fun bookingRules_multiService_overlap_closingTime_pastSlot_andMax2Pending() = runBlocking {
    val (store, users) = createTestStore()
    val (_, customer) = users
    val date = futureIsoDate(7)

    val offers = store.upsertOffer(
      SalonOffer(
        id = "",
        title = "Haircut Special",
        subtitle = "10% off",
        discountPercent = 10,
        validFrom = "2020-01-01",
        validTo = "2099-12-31",
        serviceId = "svc-haircut",
        isActive = true,
        code = "ATUL10",
      ),
      isNew = true,
    )
    val createdOffer = offers.first()

    // Multi-service booking: Haircut (₹150) + Beard Trim (₹80) = ₹230 -> 10% off = ₹207
    val booking = store.createBooking(
      customer = customer,
      serviceId = "svc-haircut",
      bookingDate = date,
      startTime = "11:00",
      paymentMethod = "upi",
      utrReference = "435699112233",
      customerNote = "Medium fade",
      offerId = createdOffer.id,
      serviceIds = listOf("svc-haircut", "svc-beard-trim"),
      stylistId = null,
      stylistName = "Any Stylist",
    )
    assertEquals("pending", booking.status)
    assertEquals("verification_pending", booking.paymentStatus)
    assertEquals(230, booking.priceInr)
    assertEquals(23, booking.discountInr)
    assertEquals(207, booking.finalPriceInr)

    // Overlapping Hair Wash at 11:15 must fail
    try {
      store.createBooking(customer, "svc-hair-wash", date, "11:15", "cash", null, null, null)
      fail("Expected overlap rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("overlaps", ignoreCase = true))
    }

    // Slot ending after closing time must fail
    try {
      store.createBooking(customer, "svc-hair-colour", date, "21:15", "cash", null, null, null)
      fail("Expected closing time rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("closing", ignoreCase = true))
    }

    // Past date must fail
    try {
      store.createBooking(customer, "svc-haircut", "2020-01-01", "10:00", "cash", null, null, null)
      fail("Expected past slot rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("past", ignoreCase = true))
    }

    // Second pending booking succeeds
    val second = store.createBooking(customer, "svc-beard-trim", date, "13:00", "cash", null, null, null)
    assertEquals("unpaid", second.paymentStatus)

    // Third pending booking blocked by max-2 fake booking cap
    try {
      store.createBooking(customer, "svc-shave", date, "17:30", "cash", null, null, null)
      fail("Expected max 2 pending bookings rejection")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("2 pending", ignoreCase = true))
    }
  }

  @Test
  fun fullFlow_adminActions_completedOnlyReview_blockUser_andAuditLogs() = runBlocking {
    val (store, users) = createTestStore()
    val (admin, customer) = users
    val date = futureIsoDate(8)

    val b1 = store.createBooking(customer, "svc-haircut", date, "17:30", "upi", "123456789012", null, null)

    // Review rejected before completion
    try {
      store.submitReview(b1.id, customer.id, customer.fullName, 5, "Great!")
      fail("Expected review rejection for non-completed booking")
    } catch (e: SalonRuleException) {
      assertTrue(e.message.orEmpty().contains("completed", ignoreCase = true))
    }

    // Privacy check: SlotBoardEntry only holds date/time/status/firstName
    val board = store.fetchSlotBoard(date)
    val entry = board.firstOrNull { it.bookingDate == date && it.startTime == "17:30" }
    assertNotNull(entry)
    assertEquals("pending", entry?.status)
    assertEquals("Rohan", entry?.firstName)

    // Admin received new booking alert
    val adminNotifs = store.fetchNotifications(admin.id)
    assertTrue(adminNotifs.any { it.bookingId == b1.id && it.title == "New Booking Request" })

    // Admin accepts, verifies UPI payment, and marks completed
    store.adminUpdateBooking(b1.id, "confirmed")
    store.adminVerifyPayment(b1.id, "paid")
    val afterConfirm = store.fetchSlotBoard(date).first { it.startTime == "17:30" }
    assertEquals("booked", afterConfirm.status)

    store.adminUpdateBooking(b1.id, "completed")
    val rev = store.submitReview(b1.id, customer.id, customer.fullName, 5, "Clean cut")
    assertEquals(5, rev.rating)
    assertEquals("Clean cut", rev.comment)

    // Admin rejects a second booking — reason required
    val b2 = store.createBooking(customer, "svc-shave", date, "18:30", "cash", null, null, null)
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

    // Admin blocks customer & audit log records it
    val blocked = store.toggleUserBlock(customer.id, true, "Repeated no-shows")
    assertTrue(blocked.isBlocked)
    try {
      store.createBooking(blocked, "svc-cleanup", date, "19:30", "cash", null, null, null)
      fail("Blocked customer should not be able to book")
    } catch (_: SalonRuleException) {
      // Expected
    }
    val logs = store.fetchAuditLogs()
    assertTrue(logs.any { it.action == "block_user" && it.targetId == customer.id })
  }

  @Test
  fun catalog_containsExact8EditableServicesAndNoInventedReviewsOrBookings() = runBlocking {
    val (store, _) = createTestStore()
    val services = store.fetchServices()
    assertEquals(8, services.size)
    val expectedPrices = mapOf(
      "Haircut" to 150,
      "Beard Trim" to 80,
      "Shave" to 70,
      "Hair Wash" to 100,
      "Head Massage" to 150,
      "Hair Colour" to 400,
      "Facial" to 500,
      "Cleanup" to 300,
    )
    assertEquals(expectedPrices, services.associate { it.name to it.priceInr })
    assertTrue(store.fetchOffers().isEmpty())
    assertTrue(store.fetchBookings(null, isAdmin = true).isEmpty())
    assertTrue(store.fetchReviews(includeHidden = true).isEmpty())
  }
}
