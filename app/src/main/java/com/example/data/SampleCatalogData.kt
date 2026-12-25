package com.example.data

import com.example.model.AppNotification
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.PaymentRecord
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.UserProfile
import com.example.model.WorkingHour

/**
 * Editable default grooming catalog & shop configuration for Atul Salon
 * (Hutatma Chowk, Daund, Pune - 413801).
 * Contains zero hardcoded passwords, zero fake customer accounts, and zero fake seed bookings.
 */
object SampleCatalogData {

  val serviceCategories = listOf(
    "Hair cut",
    "Beard",
    "Massage",
    "Hair spa",
    "Hair Color",
    "Facial",
    "Cleanup",
  )

  fun defaultShopSettings(): ShopSettings = ShopSettings(
    shopName = "Atul Salon",
    ownerName = "Atul Tathe",
    ownerMobile = "9028502770",
    whatsappNumber = "9890717399",
    adminAlertMobile = "9890717399",
    contactEmail = "",
    upiId = "shahidmulani500@oksbi",
    upiPayeeName = "Atul Salon",
    timezone = "Asia/Kolkata",
    slotIntervalMinutes = 30,
    cancellationWindowHours = 2,
    rescheduleWindowHours = 2,
    maxAdvanceDays = 30,
    address = "Hutatma Chowk, Daund, Pune - 413801",
    lunchBreakEnabled = true,
    lunchBreakStart = "14:00",
    lunchBreakEnd = "17:00",
    lunchBreakLabel = "LUNCH & REST BREAK – 2:00 PM to 5:00 PM",
    cashEnabled = true,
    upiEnabled = true,
    defaultLanguage = "en",
    registrationEnabled = true,
    notificationsEnabled = true,
    latestAppVersion = "1.0",
    minAppVersion = "1.0",
    i18nOverrides = emptyMap(),
  )

  fun defaultStylists(): List<com.example.model.Stylist> = listOf(
    com.example.model.Stylist("stylist-atul", "Atul", "Master Stylist & Owner", isActive = true, sortOrder = 1),
    com.example.model.Stylist("stylist-nana", "Nana", "Senior Hair & Beard Stylist", isActive = true, sortOrder = 2),
  )

  fun defaultWorkingHours(): List<WorkingHour> = listOf(
    WorkingHour(0, "Sunday", true, "09:00", "21:00"),
    WorkingHour(1, "Monday", true, "09:00", "21:00"),
    WorkingHour(2, "Tuesday", true, "09:00", "21:00"),
    WorkingHour(3, "Wednesday", true, "09:00", "21:00"),
    WorkingHour(4, "Thursday", true, "09:00", "21:00"),
    WorkingHour(5, "Friday", true, "09:00", "21:00"),
    WorkingHour(6, "Saturday", true, "09:00", "21:30"),
  )

  fun defaultUsers(): List<UserProfile> = emptyList()

  /**
   * 8 editable core services requested by owner:
   * Haircut ₹150, Beard Trim ₹80, Shave ₹70, Hair Wash ₹100,
   * Head Massage ₹150, Hair Colour ₹400, Facial ₹500, Cleanup ₹300.
   */
  fun defaultServices(): List<SalonService> = listOf(
    SalonService("svc-haircut", "Haircut", "Hair cut", "Tailored scissor and clipper haircut with styling", 30, 150, "haircut", isPopular = true, sortOrder = 1),
    SalonService("svc-beard-trim", "Beard Trim", "Beard", "Precision machine trim and clean cheek line-up", 20, 80, "beard", isPopular = true, sortOrder = 2),
    SalonService("svc-shave", "Shave", "Beard", "Hot towel lather straight-razor smooth shave", 20, 70, "shave", isPopular = true, sortOrder = 3),
    SalonService("svc-hair-wash", "Hair Wash", "Hair spa", "Refreshing shampoo rinse and conditioning wash", 15, 100, "hair_wash", isPopular = false, sortOrder = 4),
    SalonService("svc-head-massage", "Head Massage", "Massage", "Relaxing scalp and neck acupressure oil massage", 25, 150, "head_massage", isPopular = true, sortOrder = 5),
    SalonService("svc-hair-colour", "Hair Colour", "Hair Color", "Full coverage natural shade hair colouring", 45, 400, "hair_colour", isPopular = false, sortOrder = 6),
    SalonService("svc-facial", "Facial", "Facial", "Deep pore glow facial and soothing skin ritual", 45, 500, "facial", isPopular = true, sortOrder = 7),
    SalonService("svc-cleanup", "Cleanup", "Cleanup", "Gentle steam pore cleanse and cooling face pack", 30, 300, "cleanup", isPopular = false, sortOrder = 8),
  )

  fun defaultOffers(): List<SalonOffer> = emptyList()

  fun defaultBookings(): List<Booking> = emptyList()

  fun defaultPayments(bookings: List<Booking>): List<PaymentRecord> = bookings.map { b ->
    PaymentRecord(
      id = "pay-${b.id}",
      bookingId = b.id,
      customerId = b.customerId,
      customerName = b.walkInName ?: "Customer",
      amountInr = b.finalPriceInr,
      method = b.paymentMethod,
      status = b.paymentStatus,
      utrReference = b.utrReference,
      verifiedAt = if (b.paymentStatus == "paid") b.createdAt else null,
      createdAt = b.createdAt,
    )
  }

  fun defaultNotifications(): List<AppNotification> = emptyList()

  fun defaultBlockedSlots(): List<BlockedSlot> = emptyList()
}
