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
import com.example.util.SalonTimeAndValidation
import java.util.Calendar

/**
 * Curated sample data for Atul Saloon (Daund, Pune, Maharashtra, Pin - 413801).
 * Incorporates the full reference grooming menu prices and categories uploaded by the user.
 */
object SampleCatalogData {

  const val DEMO_ADMIN_EMAIL = "admin@atulsalon.test"
  const val DEMO_ADMIN_PASS = "Admin@123"
  const val DEMO_CUSTOMER_EMAIL = "rohan@atulsalon.test"
  const val DEMO_CUSTOMER_PASS = "User@123"

  const val ADMIN_ID = "user-admin-atul"
  const val DEMO_CUSTOMER_ID = "user-cust-rohan"

  fun defaultShopSettings(): ShopSettings = ShopSettings(
    shopName = "Atul Saloon",
    ownerName = "Atul Tathe",
    ownerMobile = "9028502770",
    upiId = "shahidmulani500@oksbi",
    upiPayeeName = "Atul Saloon",
    timezone = "Asia/Kolkata",
    slotIntervalMinutes = 30,
    cancellationWindowHours = 2,
    address = "Daund, Pune, Maharashtra, Pin - 413801",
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

  fun defaultUsers(): List<UserProfile> = listOf(
    UserProfile(
      id = ADMIN_ID,
      fullName = "Atul Tathe",
      firstName = "Atul",
      mobile = "9028502770",
      email = DEMO_ADMIN_EMAIL,
      role = "admin",
      themeMode = "light",
      createdAt = "2026-12-01T09:00:00Z",
    ),
    UserProfile(
      id = DEMO_CUSTOMER_ID,
      fullName = "Rohan Deshmukh",
      firstName = "Rohan",
      mobile = "9876543210",
      email = DEMO_CUSTOMER_EMAIL,
      role = "customer",
      themeMode = "light",
      createdAt = "2026-12-10T10:00:00Z",
    ),
    UserProfile(
      id = "user-cust-vikram",
      fullName = "Vikram Pawar",
      firstName = "Vikram",
      mobile = "9822001122",
      email = "vikram@example.test",
      role = "customer",
      themeMode = "light",
      createdAt = "2026-12-12T11:30:00Z",
    ),
    UserProfile(
      id = "user-cust-aarav",
      fullName = "Aarav Kulkarni",
      firstName = "Aarav",
      mobile = "9765443322",
      email = "aarav@example.test",
      role = "customer",
      themeMode = "light",
      createdAt = "2026-12-15T12:15:00Z",
    ),
    UserProfile(
      id = "user-cust-siddharth",
      fullName = "Siddharth Joshi",
      firstName = "Siddharth",
      mobile = "9850112233",
      email = "siddharth@example.test",
      role = "customer",
      themeMode = "light",
      createdAt = "2026-12-18T14:00:00Z",
    ),
  )

  fun defaultServices(): List<SalonService> = listOf(
    // 4 Core Popular Services featured on Home
    SalonService("svc-sig-cut", "Signature Haircut", "Haircut", "Cut, wash & blow-dry finish", 30, 150, "haircut", isPopular = true, sortOrder = 1),
    SalonService("svc-beard-shave", "Beard Trim & Shave", "Beard", "Razor line-up & hot towel", 20, 100, "beard", isPopular = true, sortOrder = 2),
    SalonService("svc-combo-cb", "Haircut + Beard Combo", "Package", "Complete grooming package", 45, 220, "combo", isPopular = true, sortOrder = 3),
    SalonService("svc-detan-facial", "De-Tan Charcoal Facial", "Facial", "Deep pore cleanse & glow mask", 45, 350, "facial", isPopular = true, sortOrder = 4),

    // Hair Cut menu
    SalonService("svc-hc-basic", "Basic Hair Cut", "Haircut", "Neat classic trimmer & scissor cut", 25, 120, "haircut", sortOrder = 5),
    SalonService("svc-hc-stylish", "Stylish Hair Cut", "Haircut", "Fade or trendy textured styling", 30, 150, "haircut", sortOrder = 6),
    SalonService("svc-hc-kids", "Kids Hair Cut", "Haircut", "Gentle, neat trim for kids", 20, 120, "haircut", sortOrder = 7),
    SalonService("svc-hc-head-shave", "Head Shaving", "Haircut", "Smooth clean head shave with balm", 25, 120, "haircut", sortOrder = 8),
    SalonService("svc-hc-basic-shave", "Basic Hair Cut & Shaving", "Package", "Classic cut paired with clean shave", 40, 160, "combo", sortOrder = 9),
    SalonService("svc-hc-stylish-shave", "Stylish Hair Cut & Shaving", "Package", "Trendy fade with crisp shave", 45, 190, "combo", sortOrder = 10),

    // Beard menu
    SalonService("svc-bd-shaving", "Shaving", "Beard", "Warm lather smooth clean shave", 15, 60, "beard", sortOrder = 11),
    SalonService("svc-bd-trim", "Beard Trim", "Beard", "Even machine trim & neckline", 15, 60, "beard", sortOrder = 12),
    SalonService("svc-bd-stylish", "Stylish Beard", "Beard", "Sharp sculpted beard & cheek line", 20, 70, "beard", sortOrder = 13),

    // Massage menu
    SalonService("svc-msg-head", "Head Massage", "Massage", "Relaxing scalp pressure massage", 20, 150, "facial", sortOrder = 14),
    SalonService("svc-msg-menthol", "Menthol Oil Massage", "Massage", "Cooling menthol oil relief", 25, 150, "facial", sortOrder = 15),
    SalonService("svc-msg-almond", "Almond Oil Massage", "Massage", "Nourishing warm almond oil massage", 30, 180, "facial", sortOrder = 16),

    // Hair Spa menu
    SalonService("svc-spa-classic", "Classic Hair Spa", "Hair Spa", "Deep conditioning cream & steam", 45, 500, "facial", sortOrder = 17),
    SalonService("svc-spa-dandruff", "Anti-Dandruff Hair Spa", "Hair Spa", "Scalp detox & dandruff control", 60, 750, "facial", sortOrder = 18),
    SalonService("svc-spa-straight", "Hair Straightening", "Hair Spa", "Smooth long-lasting straightening", 90, 1500, "haircut", sortOrder = 19),

    // Face Mask menu
    SalonService("svc-mask-charcoal", "Charcoal Face Mask", "Facial", "Oil & blackhead peel-off mask", 25, 150, "facial", sortOrder = 20),
    SalonService("svc-mask-orange", "Orange Face Mask", "Facial", "Vitamin-C brightening face mask", 30, 300, "facial", sortOrder = 21),

    // Hair Colour menu
    SalonService("svc-clr-dye", "Dye Service", "Hair Colour", "Quick colour application", 20, 50, "combo", sortOrder = 22),
    SalonService("svc-clr-small", "Small Dye", "Hair Colour", "Touch-up for sides & temples", 15, 50, "combo", sortOrder = 23),
    SalonService("svc-clr-beard", "Beard Dye", "Hair Colour", "Natural even beard tint", 20, 100, "beard", sortOrder = 24),
    SalonService("svc-clr-hair", "Hair Dye", "Hair Colour", "Full head natural black/brown dye", 30, 150, "combo", sortOrder = 25),
    SalonService("svc-clr-henna", "Henna", "Hair Colour", "Natural conditioning henna pack", 40, 150, "combo", sortOrder = 26),
    SalonService("svc-clr-herbal", "Herbal Hair Dye", "Hair Colour", "Gentle herbal scalp-friendly tint", 40, 180, "combo", sortOrder = 27),
    SalonService("svc-clr-ammonia", "Ammonia Free Hair Color", "Hair Colour", "Safe rich shine colour treatment", 50, 500, "combo", sortOrder = 28),
    SalonService("svc-clr-highlight", "Hair Color Highlighter", "Hair Colour", "Modern multi-tone hair highlights", 60, 1100, "combo", sortOrder = 29),

    // Facial menu
    SalonService("svc-fac-scrub", "Scrub Massage", "Facial", "Exfoliating glow scrub massage", 25, 200, "facial", sortOrder = 30),
    SalonService("svc-fac-bleach", "OXY - Bleach", "Facial", "Oxygen instant skin brightening", 30, 250, "facial", sortOrder = 31),
    SalonService("svc-fac-dtan", "D - Tan", "Facial", "Effective sun-tan removal pack", 30, 300, "facial", sortOrder = 32),
    SalonService("svc-fac-cleanup", "Face Clean Up", "Facial", "Deep cleanse, steam & pack", 40, 400, "facial", sortOrder = 33),
    SalonService("svc-fac-white", "Face Whitening Facial", "Facial", "Radiant tone-evening facial", 50, 700, "facial", sortOrder = 34),
    SalonService("svc-fac-gold", "Gold Facial", "Facial", "Luminous gold radiance treatment", 60, 1000, "facial", sortOrder = 35),
    SalonService("svc-fac-diamond", "Diamond Facial", "Facial", "Polish & firming luxury facial", 60, 1200, "facial", sortOrder = 36),
    SalonService("svc-fac-pgold", "Premium Gold Facial", "Facial", "Deluxe 24K gold bridal/event glow", 75, 1500, "facial", sortOrder = 37),
    SalonService("svc-fac-pplat", "Premium Platinum Facial", "Facial", "Deep hydration platinum therapy", 75, 1500, "facial", sortOrder = 38),
    SalonService("svc-fac-pfruit", "Premium Fruit Facial", "Facial", "Fresh fruit enzyme luxury glow", 60, 1500, "facial", sortOrder = 39),
  )

  fun defaultOffers(): List<SalonOffer> {
    val today = SalonTimeAndValidation.todayIsoDate()
    val cal = SalonTimeAndValidation.nowCalendarIst().apply { add(Calendar.DAY_OF_YEAR, 60) }
    val validTo = SalonTimeAndValidation.formatDateIso(cal.time)
    return listOf(
      SalonOffer(
        id = "offer-atul20",
        title = "20% Off Grooming Combo",
        subtitle = "Haircut + Beard Trim · Save ₹44 today",
        discountPercent = 20,
        validFrom = today,
        validTo = validTo,
        serviceId = "svc-combo-cb",
        isActive = true,
        code = "ATUL20",
      )
    )
  }

  fun defaultBookings(): List<Booking> {
    val cal = SalonTimeAndValidation.nowCalendarIst()
    val today = SalonTimeAndValidation.formatDateIso(cal.time)
    cal.add(Calendar.DAY_OF_YEAR, 1)
    val tomorrow = SalonTimeAndValidation.formatDateIso(cal.time)

    return listOf(
      Booking(
        id = "bk-seed-1",
        bookingCode = "AT-1041",
        customerId = "user-cust-vikram",
        walkInName = "Vikram Pawar",
        walkInMobile = null,
        serviceId = "svc-sig-cut",
        serviceName = "Signature Haircut",
        priceInr = 150,
        durationMinutes = 30,
        offerId = null,
        discountInr = 0,
        finalPriceInr = 150,
        bookingDate = today,
        startTime = "10:00",
        endTime = "10:30",
        status = "confirmed",
        paymentMethod = "cash",
        paymentStatus = "paid",
        utrReference = null,
        rejectionReason = null,
        customerNote = null,
        requestedRescheduleDate = null,
        requestedRescheduleTime = null,
        isWalkIn = false,
        createdAt = "${today}T08:00:00Z",
      ),
      Booking(
        id = "bk-seed-2",
        bookingCode = "AT-1042",
        customerId = "user-cust-aarav",
        walkInName = "Aarav Kulkarni",
        walkInMobile = null,
        serviceId = "svc-sig-cut",
        serviceName = "Signature Haircut",
        priceInr = 150,
        durationMinutes = 30,
        offerId = null,
        discountInr = 0,
        finalPriceInr = 150,
        bookingDate = today,
        startTime = "10:30",
        endTime = "11:00",
        status = "pending",
        paymentMethod = "upi",
        paymentStatus = "verification_pending",
        utrReference = "435689120457",
        rejectionReason = null,
        customerNote = null,
        requestedRescheduleDate = null,
        requestedRescheduleTime = null,
        isWalkIn = false,
        createdAt = "${today}T08:30:00Z",
      ),
      Booking(
        id = "bk-seed-3",
        bookingCode = "AT-1043",
        customerId = "user-cust-siddharth",
        walkInName = "Siddharth Joshi",
        walkInMobile = null,
        serviceId = "svc-sig-cut",
        serviceName = "Signature Haircut",
        priceInr = 150,
        durationMinutes = 30,
        offerId = null,
        discountInr = 0,
        finalPriceInr = 150,
        bookingDate = today,
        startTime = "12:00",
        endTime = "12:30",
        status = "confirmed",
        paymentMethod = "cash",
        paymentStatus = "unpaid",
        utrReference = null,
        rejectionReason = null,
        customerNote = null,
        requestedRescheduleDate = null,
        requestedRescheduleTime = null,
        isWalkIn = false,
        createdAt = "${today}T09:00:00Z",
      ),
      Booking(
        id = "bk-seed-4",
        bookingCode = "AT-1044",
        customerId = DEMO_CUSTOMER_ID,
        walkInName = "Rohan Deshmukh",
        walkInMobile = null,
        serviceId = "svc-combo-cb",
        serviceName = "Haircut + Beard Combo",
        priceInr = 220,
        durationMinutes = 45,
        offerId = "offer-atul20",
        discountInr = 44,
        finalPriceInr = 176,
        bookingDate = tomorrow,
        startTime = "11:00",
        endTime = "11:45",
        status = "confirmed",
        paymentMethod = "upi",
        paymentStatus = "verification_pending",
        utrReference = "435690887123",
        rejectionReason = null,
        customerNote = "Please keep sides medium fade",
        requestedRescheduleDate = null,
        requestedRescheduleTime = null,
        isWalkIn = false,
        createdAt = "${today}T09:15:00Z",
      ),
    )
  }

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

  fun defaultNotifications(): List<AppNotification> {
    val today = SalonTimeAndValidation.todayIsoDate()
    return listOf(
      AppNotification(
        id = "notif-seed-admin-1",
        recipientId = ADMIN_ID,
        bookingId = "bk-seed-2",
        title = "New Booking Request",
        message = "Aarav requested Signature Haircut on Today at 10:30 AM (₹150 · UPI verification pending).",
        type = "new_booking",
        isRead = false,
        createdAt = "${today}T08:31:00Z",
      ),
      AppNotification(
        id = "notif-seed-cust-1",
        recipientId = DEMO_CUSTOMER_ID,
        bookingId = "bk-seed-4",
        title = "Booking Accepted",
        message = "Atul Saloon accepted your Haircut + Beard Combo for Tomorrow at 11:00 AM. UPI verification pending.",
        type = "status_update",
        isRead = false,
        createdAt = "${today}T09:18:00Z",
      ),
    )
  }

  fun defaultBlockedSlots(): List<BlockedSlot> = emptyList()
}
