package com.example

import com.example.i18n.SalonStrings
import com.example.model.AppLanguage
import com.example.model.BlockedSlot
import com.example.model.SalonOffer
import com.example.model.ShopSettings
import com.example.model.SlotBoardEntry
import com.example.model.SlotState
import com.example.model.WorkingHour
import com.example.security.PinAndBiometricManager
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
    assertTrue(SalonTimeAndValidation.isValidOptionalEmail(""))
    assertFalse(SalonTimeAndValidation.isValidOptionalEmail("invalid"))

    assertTrue(SalonTimeAndValidation.isValidIndianMobile("9028502770"))
    assertTrue(SalonTimeAndValidation.isValidIndianMobile("+91 9028502770"))
    assertFalse(SalonTimeAndValidation.isValidIndianMobile("1234567890"))
    assertFalse(SalonTimeAndValidation.isValidIndianMobile("90285"))

    // Minimum password length is 8 for both users and admin
    assertTrue(SalonTimeAndValidation.isValidPassword("Pass1234"))
    assertFalse(SalonTimeAndValidation.isValidPassword("Pass123"))
    assertTrue(SalonTimeAndValidation.isValidAdminPassword("Admin123"))
    assertFalse(SalonTimeAndValidation.isValidAdminPassword("Admin12"))

    assertTrue(SalonTimeAndValidation.isValidPin("1234"))
    assertTrue(SalonTimeAndValidation.isValidPin("123456"))
    assertFalse(SalonTimeAndValidation.isValidPin("123"))
    assertFalse(SalonTimeAndValidation.isValidPin("12a4"))

    assertTrue(SalonTimeAndValidation.isValidUtr("435129807612"))
    assertFalse(SalonTimeAndValidation.isValidUtr("123"))

    assertTrue(SalonTimeAndValidation.isValidUpiId("shahidmulani500@oksbi"))
    assertFalse(SalonTimeAndValidation.isValidUpiId("not-a-upi"))
  }

  @Test
  fun pinSaltedHash_verifiesCorrectPinAndRejectsWrongPin() {
    val salt = PinAndBiometricManager.generateSalt()
    val hash = PinAndBiometricManager.hashPinWithSalt("2580", salt)
    val samePinHash = PinAndBiometricManager.hashPinWithSalt("2580", salt)
    val wrongPinHash = PinAndBiometricManager.hashPinWithSalt("2581", salt)
    val otherSaltHash = PinAndBiometricManager.hashPinWithSalt("2580", PinAndBiometricManager.generateSalt())
    assertTrue(java.security.MessageDigest.isEqual(hash, samePinHash))
    assertFalse(java.security.MessageDigest.isEqual(hash, wrongPinHash))
    assertFalse(java.security.MessageDigest.isEqual(hash, otherSaltHash))
  }

  @Test
  fun timeAndVersionHelpers_workProperly() {
    assertTrue(SalonTimeAndValidation.isAtLeastHoursAhead("2099-12-25", "10:00", 2))
    assertFalse(SalonTimeAndValidation.isAtLeastHoursAhead("2020-01-01", "10:00", 2))

    assertTrue(SalonTimeAndValidation.isNewerVersion("2.0.0", "1.9.9"))
    assertTrue(SalonTimeAndValidation.isNewerVersion("1.2.0", "1.1.5"))
    assertFalse(SalonTimeAndValidation.isNewerVersion("1.0.0", "1.0.0"))
    assertFalse(SalonTimeAndValidation.isNewerVersion("1.0.0", "1.2.0"))
  }

  @Test
  fun buildUpiPaymentUri_containsExactPayeeAndAmount() {
    val uri = SalonTimeAndValidation.buildUpiPaymentUri(
      upiId = "shahidmulani500@oksbi",
      payeeName = "Atul Salon",
      amountInr = 250,
      note = "Haircut",
    )
    assertTrue(uri.startsWith("upi://pay?pa=shahidmulani500@oksbi"))
    assertTrue(uri.contains("am=250.00"))
    assertTrue(uri.contains("cu=INR"))
  }

  @Test
  fun defaultShopSettings_containsHutatmaChowkDaundAddressAndAlertMobile() {
    val settings = ShopSettings()
    assertEquals("Atul Salon", settings.shopName)
    assertEquals("Hutatma Chowk, Daund, Pune - 413801", settings.address)
    assertEquals("shahidmulani500@oksbi", settings.upiId)
    assertEquals("9890717399", settings.adminAlertMobile)
  }

  @Test
  fun salonStrings_supportsEnglishMarathiHindiAvailableAndAdminOverrides() {
    assertEquals("Atul Salon", SalonStrings.get("app_name", AppLanguage.EN))
    assertEquals("अतुल सलून", SalonStrings.get("app_name", AppLanguage.MR))
    assertEquals("अतुल सैलून", SalonStrings.get("app_name", AppLanguage.HI))
    assertEquals("Available", SalonStrings.get("free", AppLanguage.EN))
    assertEquals("उपलब्ध", SalonStrings.get("free", AppLanguage.MR))
    assertEquals("उपलब्ध", SalonStrings.get("free", AppLanguage.HI))
    assertEquals("Admin", SalonStrings.get("nav_admin", AppLanguage.EN))
    assertEquals("Saved", SalonStrings.get("saved_label", AppLanguage.EN))

    val overrides = mapOf("mr" to mapOf("app_name" to "माझे अतुल सलून"))
    assertEquals("माझे अतुल सलून", SalonStrings.get("app_name", AppLanguage.MR, overrides))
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
