package com.example.model

enum class AppLanguage(val code: String, val label: String, val nativeLabel: String) {
  EN("en", "English", "English"),
  MR("mr", "Marathi", "मराठी"),
  HI("hi", "Hindi", "हिन्दी");

  companion object {
    fun fromCode(value: String?): AppLanguage =
      entries.firstOrNull { it.code.equals(value?.trim(), ignoreCase = true) } ?: EN
  }
}

enum class ThemeMode(val key: String, val label: String) {
  LIGHT("light", "Light"),
  DARK("dark", "Dark"),
  SYSTEM("system", "System");

  companion object {
    fun fromKey(value: String?): ThemeMode = entries.firstOrNull { it.key == value } ?: SYSTEM
  }
}

data class AccentPreset(val name: String, val hex: String, val colorLong: Long) {
  companion object {
    val presets = listOf(
      AccentPreset("Gold", "#D49A3A", 0xFFD49A3A),
      AccentPreset("Amber", "#EE8E2E", 0xFFEE8E2E),
      AccentPreset("Terracotta", "#D96B43", 0xFFD96B43),
      AccentPreset("Sage", "#3D8B68", 0xFF3D8B68),
      AccentPreset("Ocean", "#2E7CEE", 0xFF2E7CEE),
    )
    const val DEFAULT_HEX = "#D49A3A"
  }
}

data class AuthSession(
  val accessToken: String,
  val refreshToken: String,
  val userId: String,
  val email: String,
)

data class UserProfile(
  val id: String,
  val fullName: String,
  val firstName: String,
  val mobile: String,
  val email: String,
  val username: String? = null,
  val role: String = "customer",
  val themeMode: String = "system",
  val accentColor: String = AccentPreset.DEFAULT_HEX,
  val notificationsEnabled: Boolean = true,
  val preferredLanguage: String = "en",
  val phoneVerified: Boolean = false,
  val isBlocked: Boolean = false,
  val blockedReason: String? = null,
  val createdAt: String = "",
  val avatarUrl: String? = null,
) {
  val isAdmin: Boolean get() = role.equals("admin", ignoreCase = true)
}

data class AuthLockStatus(
  val isLocked: Boolean = false,
  val remainingAttempts: Int = 5,
  val lockedUntil: String? = null,
)

data class AdminAuditLog(
  val id: String,
  val adminName: String,
  val action: String,
  val targetTable: String,
  val targetId: String? = null,
  val detailsSummary: String = "",
  val createdAt: String = "",
)

data class ShopSettings(
  val shopName: String = "Atul Salon",
  val ownerName: String = "Atul Tathe",
  val ownerMobile: String = "9028502770",
  val whatsappNumber: String = "9890717399",
  val adminAlertMobile: String = "9890717399",
  val contactEmail: String = "",
  val upiId: String = "shahidmulani500@oksbi",
  val upiPayeeName: String = "Atul Salon",
  val timezone: String = "Asia/Kolkata",
  val slotIntervalMinutes: Int = 30,
  val cancellationWindowHours: Int = 2,
  val rescheduleWindowHours: Int = 2,
  val maxAdvanceDays: Int = 30,
  val address: String = "Hutatma Chowk, Daund, Pune - 413801",
  val salonDescription: String = "",
  val salonLogoUrl: String = "",
  val mapsUrl: String = "",
  val directionsInfo: String = "",
  val lunchBreakEnabled: Boolean = true,
  val lunchBreakStart: String = "14:00",
  val lunchBreakEnd: String = "17:00",
  val lunchBreakLabel: String = "LUNCH & REST BREAK – 2:00 PM to 5:00 PM",
  val weeklyHolidayNote: String = "",
  val cashEnabled: Boolean = true,
  val upiEnabled: Boolean = true,
  val paymentInstructions: String = "",
  val defaultLanguage: String = "en",
  val registrationEnabled: Boolean = true,
  val notificationsEnabled: Boolean = true,
  val latestAppVersion: String = "1.0",
  val minAppVersion: String = "1.0",
  val i18nOverrides: Map<String, Map<String, String>> = emptyMap(),
)

data class Stylist(
  val id: String,
  val name: String,
  val specialty: String = "Hair & Grooming",
  val isActive: Boolean = true,
  val sortOrder: Int = 0,
)

data class GalleryPhoto(
  val id: String,
  val title: String,
  val caption: String = "",
  val imageUrl: String,
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  val createdAt: String = "",
)

data class SalonReview(
  val id: String,
  val bookingId: String? = null,
  val customerId: String,
  val customerName: String,
  val rating: Int,
  val comment: String = "",
  val approvalStatus: String = "pending", // pending, approved, rejected
  val isVisible: Boolean = true,
  val serviceId: String? = null,
  val serviceName: String = "",
  val stylistName: String = "",
  val serviceExperience: String = "",
  val stylistRating: Int? = null,
  val suggestions: String = "",
  val moderationNote: String? = null,
  val createdAt: String = "",
  val updatedAt: String = "",
)

data class HairstylePreference(
  val id: String,
  val customerId: String,
  val faceShape: String = "",
  val selectedHairstyle: String,
  val recommendedServiceId: String? = null,
  val hairstyleNotes: String = "",
  val isFavorite: Boolean = true,
  val createdAt: String = "",
)

data class EmailUpdateResult(
  val profile: UserProfile,
  val pendingConfirmationEmail: String? = null,
)

data class BookingReceiptData(
  val receiptNumber: String,
  val bookingReference: String,
  val salonName: String,
  val salonAddress: String,
  val salonContact: String,
  val customerName: String,
  val customerMobile: String,
  val customerEmail: String,
  val serviceName: String,
  val selectedHairstyle: String?,
  val bookingDate: String,
  val startTime: String,
  val endTime: String,
  val durationMinutes: Int,
  val bookingStatus: String,
  val basePriceInr: Int,
  val discountInr: Int,
  val finalAmountInr: Int,
  val paymentMethod: String,
  val paymentStatus: String,
  val amountPaidInr: Int,
  val balanceDueInr: Int,
  val utrReference: String?,
  val verificationPayload: String,
  val generatedAt: String,
  val stylistName: String = "Unassigned",
)

data class AppErrorLog(
  val id: String,
  val platform: String = "android",
  val screen: String = "",
  val errorMessage: String,
  val stackTrace: String = "",
  val appVersion: String = "1.0",
  val createdAt: String = "",
)

data class AdminAnalytics(
  val todayBookingsCount: Int = 0,
  val dailyEarningsInr: Int = 0,
  val monthlyEarningsInr: Int = 0,
  val popularServices: List<Pair<String, Int>> = emptyList(),
  val repeatCustomersCount: Int = 0,
  val noShowsCount: Int = 0,
)

data class WorkingHour(
  val dayOfWeek: Int, // 0 = Sun ... 6 = Sat
  val dayName: String,
  val isOpen: Boolean,
  val openTime: String,  // "09:00"
  val closeTime: String, // "21:00"
)

data class BlockedSlot(
  val id: String,
  val blockDate: String, // "YYYY-MM-DD"
  val isFullDay: Boolean,
  val startTime: String?, // "HH:mm"
  val endTime: String?,   // "HH:mm"
  val reason: String,
)

data class SalonService(
  val id: String,
  val name: String,
  val category: String,
  val description: String,
  val durationMinutes: Int,
  val priceInr: Int,
  val imageKey: String = "haircut",
  val photoUrl: String? = null,
  val isPopular: Boolean = false,
  val isActive: Boolean = true,
  val sortOrder: Int = 0,
)

data class SalonOffer(
  val id: String,
  val title: String,
  val subtitle: String,
  val discountPercent: Int,
  val validFrom: String,
  val validTo: String,
  val serviceId: String? = null,
  val isActive: Boolean = true,
  val code: String = "ATUL",
)

data class DateChipData(
  val isoDate: String,
  val topLabel: String,
  val bottomLabel: String,
)

data class Booking(
  val id: String,
  val bookingCode: String,
  val customerId: String?,
  val walkInName: String?,
  val walkInMobile: String?,
  val serviceId: String?,
  val serviceName: String,
  val priceInr: Int,
  val durationMinutes: Int,
  val offerId: String?,
  val discountInr: Int,
  val finalPriceInr: Int,
  val bookingDate: String, // "YYYY-MM-DD"
  val startTime: String,   // "HH:mm"
  val endTime: String,     // "HH:mm"
  val status: String,      // pending, confirmed, completed, rejected, cancelled, no_show
  val paymentMethod: String, // cash, upi
  val paymentStatus: String, // unpaid, verification_pending, paid, refunded
  val utrReference: String?,
  val rejectionReason: String?,
  val customerNote: String?,
  val requestedRescheduleDate: String?,
  val requestedRescheduleTime: String?,
  val isWalkIn: Boolean,
  val createdAt: String = "",
  val stylistId: String? = null,
  val stylistName: String = "Unassigned",
  val serviceIds: List<String> = emptyList(),
  val hasReview: Boolean = false,
  val selectedHairstyle: String? = null,
  val hairstyleNotes: String? = null,
)

/**
 * Safe public projection matching public.slot_board.
 * Contains ONLY date, time, status, and first name — never mobile, email, or payment.
 */
data class SlotBoardEntry(
  val id: String,
  val bookingDate: String,
  val startTime: String,
  val endTime: String,
  val status: String, // "pending" or "booked"
  val firstName: String,
)

enum class SlotState { FREE, PENDING, BOOKED, BLOCKED, PAST }

data class ComputedSlot(
  val time24: String,       // "10:30"
  val displayLabel: String, // "10:30 AM"
  val endTime24: String,
  val state: SlotState,
  val firstName: String? = null,
  val reason: String? = null,
)

data class PaymentRecord(
  val id: String,
  val bookingId: String,
  val customerId: String?,
  val customerName: String,
  val amountInr: Int,
  val method: String,
  val status: String,
  val utrReference: String?,
  val verifiedAt: String?,
  val createdAt: String,
)

data class AppNotification(
  val id: String,
  val recipientId: String,
  val bookingId: String?,
  val title: String,
  val message: String,
  val type: String,
  val isRead: Boolean,
  val createdAt: String,
)
