package com.example

import com.example.model.BlockedSlot
import com.example.model.SalonOffer
import com.example.model.ShopSettings
import com.example.model.SlotBoardEntry
import com.example.model.SlotState
import com.example.model.WorkingHour
import com.example.util.SalonTimeAndValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SalonLogicTest {

  @Test
  fun validators_acceptValidAndRejectInvalidInputs() {
    assertTrue(SalonTimeAndValidation.isValidEmail("atul@example.com"))
    assertFalse(SalonTimeAndValidation.isValidEmail("bad-email"))

    assertTrue(SalonTimeAndValidation.isValidIndianMobile("9028502770"))
    assertFalse(SalonTimeAndValidation.isValidIndianMobile("1234567890"))
    assertFalse(SalonTimeAndValidation.isValidIndianMobile("90285"))

    assertTrue(SalonTimeAndValidation.isValidUtr("435129807612"))
    assertFalse(SalonTimeAndValidation.isValidUtr("123"))

    assertTrue(SalonTimeAndValidation.isValidUpiId("shahidmulani500@oksbi"))
    assertFalse(SalonTimeAndValidation.isValidUpiId("not-a-upi"))
  }

  @Test
  fun buildUpiPaymentUri_containsExactPayeeAndAmount() {
    val uri = SalonTimeAndValidation.buildUpiPaymentUri(
      upiId = "shahidmulani500@oksbi",
      payeeName = "Atul Saloon",
      amountInr = 250,
      note = "Haircut",
    )
    assertTrue(uri.startsWith("upi://pay?pa=shahidmulani500@oksbi"))
    assertTrue(uri.contains("am=250.00"))
    assertTrue(uri.contains("cu=INR"))
  }

  @Test
  fun defaultShopSettings_containsDaundLocationAndBranding() {
    val settings = ShopSettings()
    assertEquals("Atul Saloon", settings.shopName)
    assertTrue(settings.address.contains("Daund, Pune, Maharashtra"))
    assertTrue(settings.address.contains("413801"))
    assertEquals("shahidmulani500@oksbi", settings.upiId)
  }

  @Test
  fun computeDiscountedPrice_appliesOfferPercentCorrectly() {
    val offer = SalonOffer("1", "Offer", "", 20, "2026-01-01", "2099-12-31", null, true)
    val (discount, finalPrice) = SalonTimeAndValidation.computeDiscountedPrice(250, offer)
    assertEquals(50, discount)
    assertEquals(200, finalPrice)
  }

  @Test
  fun computeDaySlots_respectsPendingBookedAndBlockedSlots() {
    val futureDate = "2099-12-25"
    val hours = (0..6).map { WorkingHour(it, "Day", true, "10:00", "12:00") }
    val blocks = listOf(BlockedSlot("b1", futureDate, false, "11:00", "11:30", "Break"))
    val entries = listOf(
      SlotBoardEntry("s1", futureDate, "10:00", "10:30", "pending", "Rohan"),
      SlotBoardEntry("s2", futureDate, "10:30", "11:00", "booked", "Amit"),
    )
    val slots = SalonTimeAndValidation.computeDaySlots(
      isoDate = futureDate,
      serviceDurationMinutes = 30,
      intervalMinutes = 30,
      workingHours = hours,
      blockedSlots = blocks,
      slotBoardEntries = entries,
      includePastSlots = false,
    )
    assertEquals(4, slots.size)
    assertEquals(SlotState.PENDING, slots[0].state)
    assertEquals("Rohan", slots[0].firstName)
    assertEquals(SlotState.BOOKED, slots[1].state)
    assertEquals("Amit", slots[1].firstName)
    assertEquals(SlotState.BLOCKED, slots[2].state)
    assertEquals(SlotState.FREE, slots[3].state)
  }
}
