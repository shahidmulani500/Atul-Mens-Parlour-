package com.example.data

import com.example.model.AppNotification
import com.example.model.AuthSession
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.PaymentRecord
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.SlotBoardEntry
import com.example.model.UserProfile
import com.example.model.WorkingHour

/**
 * Repository interfaces decoupling every UI screen from the storage backend.
 * Currently backed by fast local storage ([LocalSalonStore]); swap in Supabase later with zero screen changes.
 */
interface AuthRepository {
  suspend fun restoreSession(): Pair<AuthSession, UserProfile>?
  suspend fun signIn(email: String, password: String): Pair<AuthSession, UserProfile>
  suspend fun signUp(fullName: String, mobile: String, email: String, password: String): Pair<AuthSession, UserProfile>
  suspend fun sendPasswordReset(email: String)
  suspend fun changePassword(userId: String, newPassword: String)
  suspend fun updateProfile(
    userId: String,
    fullName: String,
    mobile: String,
    themeMode: String? = null,
    accentColor: String? = null,
    notificationsEnabled: Boolean? = null,
  ): UserProfile
  suspend fun deleteAccount(userId: String)
  suspend fun signOut()
  suspend fun fetchAllCustomers(): List<UserProfile>
}

interface ServiceRepository {
  suspend fun fetchServices(includeInactive: Boolean = false): List<SalonService>
  suspend fun upsertService(service: SalonService, isNew: Boolean): List<SalonService>
  suspend fun deleteService(serviceId: String): List<SalonService>
  suspend fun fetchOffers(includeInactive: Boolean = false): List<SalonOffer>
  suspend fun upsertOffer(offer: SalonOffer, isNew: Boolean): List<SalonOffer>
}

interface BookingRepository {
  suspend fun fetchSlotBoard(fromDate: String): List<SlotBoardEntry>
  suspend fun fetchBookings(userId: String?, isAdmin: Boolean): List<Booking>
  suspend fun fetchPayments(): List<PaymentRecord>
  suspend fun createBooking(
    customer: UserProfile,
    serviceId: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    customerNote: String?,
    offerId: String?,
  ): Booking
  suspend fun createWalkIn(
    customerName: String,
    customerMobile: String,
    serviceId: String,
    bookingDate: String,
    startTime: String,
    paymentMethod: String,
    markPaid: Boolean,
  ): Booking
  suspend fun cancelBooking(userId: String, bookingId: String)
  suspend fun requestReschedule(userId: String, bookingId: String, newDate: String, newTime: String)
  suspend fun adminUpdateBooking(
    bookingId: String,
    newStatus: String,
    reason: String? = null,
    newDate: String? = null,
    newTime: String? = null,
  )
  suspend fun adminVerifyPayment(bookingId: String, status: String)
}

interface NotificationRepository {
  suspend fun fetchNotifications(userId: String): List<AppNotification>
  suspend fun markRead(notificationId: String)
  suspend fun markAllRead(userId: String)
}

interface SettingsRepository {
  suspend fun fetchShopSettings(): ShopSettings
  suspend fun saveShopSettings(settings: ShopSettings)
  suspend fun fetchWorkingHours(): List<WorkingHour>
  suspend fun saveWorkingHour(hour: WorkingHour)
  suspend fun fetchBlockedSlots(): List<BlockedSlot>
  suspend fun addBlockedSlot(block: BlockedSlot)
  suspend fun deleteBlockedSlot(id: String)
}
