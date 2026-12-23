package com.example.model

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
      AccentPreset("Amber", "#EE8E2E", 0xFFEE8E2E),
      AccentPreset("Terracotta", "#D96B43", 0xFFD96B43),
      AccentPreset("Sage", "#3D8B68", 0xFF3D8B68),
      AccentPreset("Ocean", "#2E7CEE", 0xFF2E7CEE),
      AccentPreset("Plum", "#8E52B8", 0xFF8E52B8),
    )
    const val DEFAULT_HEX = "#EE8E2E"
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
  val role: String = "customer",
  val themeMode: String = "system",
  val accentColor: String = AccentPreset.DEFAULT_HEX,
  val notificationsEnabled: Boolean = true,
  val createdAt: String = "",
) {
  val isAdmin: Boolean get() = role.equals("admin", ignoreCase = true)
}

data class ShopSettings(
  val shopName: String = "Atul Saloon",
  val ownerName: String = "Atul Tathe",
  val ownerMobile: String = "9028502770",
  val upiId: String = "shahidmulani500@oksbi",
  val upiPayeeName: String = "Atul Saloon",
  val timezone: String = "Asia/Kolkata",
  val slotIntervalMinutes: Int = 30,
  val cancellationWindowHours: Int = 2,
  val address: String = "Daund, Pune, Maharashtra, Pin - 413801",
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
  val code: String = "ATUL20",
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
