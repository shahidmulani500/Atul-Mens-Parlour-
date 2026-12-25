package com.example.data

import com.example.model.AdminAuditLog
import com.example.model.AppErrorLog
import com.example.model.AppNotification
import com.example.model.AuthLockStatus
import com.example.model.AuthSession
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.EmailUpdateResult
import com.example.model.GalleryPhoto
import com.example.model.HairstylePreference
import com.example.model.PaymentRecord
import com.example.model.SalonOffer
import com.example.model.SalonReview
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.SlotBoardEntry
import com.example.model.Stylist
import com.example.model.UserProfile
import com.example.model.WorkingHour

/**
 * Repository interfaces decoupling every UI screen from the storage backend.
 */
interface AuthRepository {
  suspend fun restoreSession(): Pair<AuthSession, UserProfile>?
  suspend fun checkAuthLock(identifier: String, action: String): AuthLockStatus
  suspend fun recordAuthAttempt(identifier: String, action: String, success: Boolean): AuthLockStatus
  suspend fun signIn(identifier: String, password: String, isAdminLogin: Boolean = false): Pair<AuthSession, UserProfile>
  suspend fun signUp(fullName: String, mobile: String, email: String, password: String): Pair<AuthSession, UserProfile>
  suspend fun sendPasswordReset(email: String, redirectTo: String = "atulsalon://reset-password")
  suspend fun changePassword(userId: String, currentPassword: String, newPassword: String)
  suspend fun updateEmail(userId: String, newEmail: String): EmailUpdateResult
  suspend fun updateProfile(
    userId: String,
    fullName: String,
    mobile: String,
    themeMode: String? = null,
    accentColor: String? = null,
    notificationsEnabled: Boolean? = null,
    preferredLanguage: String? = null,
    email: String? = null,
  ): UserProfile
  suspend fun registerPushToken(platform: String, token: String)
  suspend fun deleteAccount(userId: String)
  suspend fun signOut()
  suspend fun fetchAllCustomers(): List<UserProfile>
  suspend fun toggleUserBlock(userId: String, blocked: Boolean, reason: String?): UserProfile
  suspend fun setUserRole(userId: String, role: String): UserProfile
  suspend fun createAdminAccount(fullName: String, mobile: String, email: String, password: String): UserProfile
  suspend fun fetchAuditLogs(): List<AdminAuditLog>
  suspend fun fetchErrorLogs(): List<AppErrorLog>
  suspend fun logError(screen: String, message: String, stackTrace: String)
}

interface ServiceRepository {
  suspend fun fetchServices(includeInactive: Boolean = false): List<SalonService>
  suspend fun upsertService(service: SalonService, isNew: Boolean): List<SalonService>
  suspend fun deleteService(serviceId: String): List<SalonService>
  suspend fun fetchOffers(includeInactive: Boolean = false): List<SalonOffer>
  suspend fun upsertOffer(offer: SalonOffer, isNew: Boolean): List<SalonOffer>
  suspend fun deleteOffer(offerId: String): List<SalonOffer>
  suspend fun fetchStylists(includeInactive: Boolean = false): List<Stylist>
  suspend fun upsertStylist(stylist: Stylist, isNew: Boolean): List<Stylist>
  suspend fun deleteStylist(stylistId: String): List<Stylist>
  suspend fun fetchGalleryPhotos(includeInactive: Boolean = false): List<GalleryPhoto>
  suspend fun upsertGalleryPhoto(photo: GalleryPhoto, isNew: Boolean): List<GalleryPhoto>
  suspend fun deleteGalleryPhoto(photoId: String): List<GalleryPhoto>
  suspend fun fetchReviews(includeHidden: Boolean = false): List<SalonReview>
  suspend fun submitReview(
    bookingId: String,
    customerId: String,
    customerName: String,
    rating: Int,
    comment: String,
    serviceId: String? = null,
    serviceName: String = "",
    stylistName: String = "",
    serviceExperience: String = "",
    stylistRating: Int? = null,
    suggestions: String = "",
  ): SalonReview
  suspend fun moderateReview(
    reviewId: String,
    approvalStatus: String,
    isVisible: Boolean? = null,
    moderationNote: String? = null,
  ): List<SalonReview>
  suspend fun deleteReview(reviewId: String): List<SalonReview>
  suspend fun toggleReviewVisibility(reviewId: String, isVisible: Boolean): List<SalonReview>
  suspend fun fetchHairstylePreferences(userId: String): List<HairstylePreference>
  suspend fun saveHairstylePreference(
    customerId: String,
    faceShape: String,
    selectedHairstyle: String,
    recommendedServiceId: String?,
    notes: String,
  ): HairstylePreference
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
    serviceIds: List<String> = listOf(serviceId),
    stylistId: String? = null,
    stylistName: String = "Any Stylist",
    selectedHairstyle: String? = null,
    hairstyleNotes: String? = null,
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
