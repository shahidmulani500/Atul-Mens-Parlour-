package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.SampleCatalogData
import com.example.i18n.salonStrings
import com.example.model.AppLanguage
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.UserProfile
import com.example.model.WorkingHour
import android.content.Intent
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.example.model.GalleryPhoto
import com.example.model.SalonReview
import com.example.model.Stylist
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.ReceiptDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.openSmsMessage
import com.example.ui.components.openWhatsAppMessage
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedText
import com.example.util.ReceiptGenerator
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

private enum class AdminTab(val label: String) {
  DASHBOARD("Dashboard"),
  BOOKINGS("Bookings"),
  SERVICES("Services"),
  SHOP("Settings"),
  STUDIO("Stylists & Gallery"),
  REVIEWS("Reviews"),
  PEOPLE("Customers"),
  AUDIT("Logs"),
}

private enum class AdminSettingsSection(val label: String) {
  SALON_INFO("Salon Info"),
  HOURS_BREAK("Hours & Break"),
  BOOKING_RULES("Booking Rules"),
  PAYMENTS("Payments"),
  APP_CONFIG("App Config"),
  ADMIN_ACCOUNT("Admin Account"),
}

private val presetServiceImageKeys = listOf(
  "haircut" to "Haircut",
  "beard" to "Beard Trim",
  "shave" to "Shave",
  "hair_wash" to "Hair Wash",
  "head_massage" to "Head Massage",
  "hair_colour" to "Hair Colour",
  "facial" to "Facial",
  "cleanup" to "Cleanup",
)

@Composable
fun AdminPanelScreen(
  state: SalonUiState,
  onRefresh: () -> Unit,
  onUpdateBooking: (id: String, status: String, reason: String?, newDate: String?, newTime: String?) -> Unit,
  onVerifyPayment: (bookingId: String, status: String) -> Unit,
  onAddWalkIn: (name: String, mobile: String, serviceId: String, date: String, time: String, method: String, paid: Boolean) -> Unit,
  onSaveService: (SalonService, isNew: Boolean) -> Unit,
  onDeleteService: (String) -> Unit,
  onSaveStylist: (Stylist, isNew: Boolean) -> Unit,
  onDeleteStylist: (String) -> Unit,
  onSaveGalleryPhoto: (GalleryPhoto, isNew: Boolean) -> Unit,
  onDeleteGalleryPhoto: (String) -> Unit,
  onToggleReviewVisibility: (id: String, visible: Boolean) -> Unit,
  onModerateReview: (id: String, approvalStatus: String, isVisible: Boolean?, moderationNote: String?) -> Unit = { _, _, _, _ -> },
  onDeleteReview: (String) -> Unit,
  onSaveOffer: (SalonOffer, isNew: Boolean) -> Unit,
  onDeleteOffer: (String) -> Unit,
  onSaveShopSettings: (ShopSettings) -> Unit,
  onSaveWorkingHour: (WorkingHour) -> Unit,
  onAddBlock: (BlockedSlot) -> Unit,
  onDeleteBlock: (String) -> Unit,
  onToggleUserBlock: (userId: String, blocked: Boolean, reason: String?) -> Unit,
  onSetUserRole: (userId: String, role: String) -> Unit,
  onCreateAdmin: (fullName: String, mobile: String, email: String, password: String, onSuccess: () -> Unit) -> Unit,
  onChangePassword: (currentPassword: String, newPassword: String) -> Unit = { _, _ -> },
  onNotify: (String) -> Unit = {},
  onLogout: () -> Unit,
  onExportCsv: () -> String,
  onTouchActivity: () -> Unit,
  onClearAdminError: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  val t = salonStrings()
  val context = LocalContext.current
  var tab by remember { mutableStateOf(AdminTab.DASHBOARD) }
  var settingsSection by remember { mutableStateOf(AdminSettingsSection.SALON_INFO) }
  var reviewFilter by remember { mutableStateOf("all") }
  var showWalkInDialog by remember { mutableStateOf(false) }
  var rejectTarget by remember { mutableStateOf<Booking?>(null) }
  var rejectReviewTarget by remember { mutableStateOf<SalonReview?>(null) }
  var receiptTarget by remember { mutableStateOf<Booking?>(null) }
  var rescheduleTarget by remember { mutableStateOf<Booking?>(null) }
  var deleteServiceTarget by remember { mutableStateOf<SalonService?>(null) }
  var serviceEditor by remember { mutableStateOf<SalonService?>(null) }
  var isNewService by remember { mutableStateOf(false) }
  var offerEditor by remember { mutableStateOf<SalonOffer?>(null) }
  var isNewOffer by remember { mutableStateOf(true) }
  var stylistEditor by remember { mutableStateOf<Stylist?>(null) }
  var isNewStylist by remember { mutableStateOf(true) }
  var galleryEditor by remember { mutableStateOf<GalleryPhoto?>(null) }
  var blockUserTarget by remember { mutableStateOf<UserProfile?>(null) }
  var showLogoutDialog by remember { mutableStateOf(false) }
  var showCreateAdminDialog by remember { mutableStateOf(false) }

  val today = remember { SalonTimeAndValidation.todayIsoDate() }
  val nowMin = remember {
    val cal = SalonTimeAndValidation.nowCalendarIst()
    cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
  }
  val upcomingActive = remember(state.bookings, today, nowMin) {
    state.bookings
      .filter { it.status in setOf("pending", "confirmed") }
      .sortedWith(compareBy({ it.bookingDate }, { it.startTime }))
  }
  val pinnedBooking = remember(upcomingActive, today, nowMin) {
    upcomingActive.firstOrNull {
      it.bookingDate == today &&
        SalonTimeAndValidation.timeToMinutes(it.startTime) <= nowMin &&
        SalonTimeAndValidation.timeToMinutes(it.endTime) >= nowMin
    } ?: upcomingActive.firstOrNull { it.status == "confirmed" } ?: upcomingActive.firstOrNull()
  }
  val otherUpcoming = remember(upcomingActive, pinnedBooking?.id) {
    upcomingActive.filter { it.id != pinnedBooking?.id }
  }
  val pendingBookings = state.bookings.filter { it.status == "pending" }
  val analytics = state.adminAnalytics
  val customerMobileById = remember(state.adminCustomers) {
    state.adminCustomers.associate { it.id to it.mobile }
  }
  val customerNameById = remember(state.adminCustomers) {
    state.adminCustomers.associate { it.id to it.fullName }
  }
  val customerEmailById = remember(state.adminCustomers) {
    state.adminCustomers.associate { it.id to it.email }
  }

  if (state.profile?.isAdmin != true) {
    Column(
      modifier = modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      EmptyStateCard(
        title = "Admin Access Only",
        subtitle = "Please sign in with the admin account from the Admin tab.",
        actionLabel = t["close"],
        onAction = onBack,
      )
    }
    return
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t["close"])
        }
        Column {
          Text(t["admin_panel"], style = MaterialTheme.typography.headlineSmall)
          Text(
            "${state.shopSettings.shopName} • ${state.shopSettings.ownerName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
          onTouchActivity()
          onRefresh()
        }) {
          Icon(Icons.Filled.Refresh, contentDescription = "Refresh admin data")
        }
        IconButton(
          onClick = {
            onTouchActivity()
            showLogoutDialog = true
          },
          modifier = Modifier.testTag("admin_logout_button"),
        ) {
          Icon(
            Icons.AutoMirrored.Filled.Logout,
            contentDescription = t["admin_logout"],
            tint = StatusBookedText,
          )
        }
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(AdminTab.entries) { item ->
        val tabLabel = when (item) {
          AdminTab.AUDIT -> t["audit_logs"]
          AdminTab.REVIEWS -> t["admin_reviews_tab"]
          AdminTab.BOOKINGS -> t["nav_bookings"]
          AdminTab.SHOP -> t["settings"]
          else -> item.label
        }
        FilterChip(
          selected = tab == item,
          onClick = {
            onTouchActivity()
            tab = item
          },
          label = { Text(tabLabel) },
          modifier = Modifier.testTag("admin_tab_${item.name.lowercase()}"),
        )
      }
    }

    if (state.adminError != null) {
      Spacer(modifier = Modifier.height(6.dp))
      InlineErrorBanner(
        message = state.adminError,
        onDismiss = onClearAdminError,
        modifier = Modifier.padding(horizontal = 16.dp),
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      when (tab) {
        AdminTab.DASHBOARD -> {
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              MetricCard("Today", "${analytics.todayBookingsCount}", Modifier.weight(1f))
              MetricCard("Daily ₹", SalonTimeAndValidation.formatInr(analytics.dailyEarningsInr), Modifier.weight(1f))
              MetricCard("Monthly ₹", SalonTimeAndValidation.formatInr(analytics.monthlyEarningsInr), Modifier.weight(1f))
            }
          }
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              MetricCard("Pending", "${pendingBookings.size}", Modifier.weight(1f))
              MetricCard("Repeat", "${analytics.repeatCustomersCount}", Modifier.weight(1f))
              MetricCard("No-Shows", "${analytics.noShowsCount}", Modifier.weight(1f))
            }
          }
          if (analytics.popularServices.isNotEmpty()) {
            item {
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = SalonTheme.colors.cardSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text("Popular Services", style = MaterialTheme.typography.titleSmall)
                  analytics.popularServices.forEach { (name, count) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text(name, style = MaterialTheme.typography.bodySmall)
                      Text("$count bookings", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                  }
                }
              }
            }
          }
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = {
                  onTouchActivity()
                  showWalkInDialog = true
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                  containerColor = SalonTheme.colors.actionDark,
                  contentColor = SalonTheme.colors.onActionDark,
                ),
                modifier = Modifier.weight(1f).height(48.dp).testTag("add_walkin_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Walk-In")
              }
              OutlinedButton(
                onClick = {
                  onTouchActivity()
                  val csv = onExportCsv()
                  runCatching {
                    val share = Intent(Intent.ACTION_SEND).apply {
                      type = "text/csv"
                      putExtra(Intent.EXTRA_SUBJECT, "Atul Salon Bookings Export")
                      putExtra(Intent.EXTRA_TEXT, csv)
                    }
                    context.startActivity(Intent.createChooser(share, "Export Bookings CSV"))
                  }
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_export_csv_button"),
              ) {
                Icon(Icons.Filled.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Export CSV")
              }
            }
          }
          if (pinnedBooking != null) {
            item {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.PushPin, contentDescription = null, tint = SalonTheme.colors.accent)
                Text("Current / Next Pinned Booking", style = MaterialTheme.typography.titleMedium)
              }
            }
            item(key = "pinned_${pinnedBooking.id}") {
              AdminBookingCard(
                booking = pinnedBooking,
                customerMobile = pinnedBooking.walkInMobile ?: pinnedBooking.customerId?.let { customerMobileById[it] },
                customerName = pinnedBooking.walkInName ?: pinnedBooking.customerId?.let { customerNameById[it] } ?: "Customer",
                shopName = state.shopSettings.shopName,
                alertMobile = state.shopSettings.adminAlertMobile,
                isPinned = true,
                onAccept = { onUpdateBooking(pinnedBooking.id, "confirmed", null, null, null) },
                onReject = { rejectTarget = pinnedBooking },
                onReschedule = { rescheduleTarget = pinnedBooking },
                onComplete = { onUpdateBooking(pinnedBooking.id, "completed", null, null, null) },
                onNoShow = { onUpdateBooking(pinnedBooking.id, "no_show", null, null, null) },
                onMarkPaid = { onVerifyPayment(pinnedBooking.id, "paid") },
                onMarkRefunded = { onVerifyPayment(pinnedBooking.id, "refunded") },
                onViewReceipt = { receiptTarget = pinnedBooking },
              )
            }
          }
          item {
            Text("Upcoming Bookings (${otherUpcoming.size})", style = MaterialTheme.typography.titleMedium)
          }
          if (otherUpcoming.isEmpty()) {
            item {
              EmptyStateCard(
                title = "All caught up",
                subtitle = if (pinnedBooking == null) "No upcoming booking requests right now." else "No other upcoming bookings.",
              )
            }
          } else {
            items(otherUpcoming, key = { it.id }) { b ->
              AdminBookingCard(
                booking = b,
                customerMobile = b.walkInMobile ?: b.customerId?.let { customerMobileById[it] },
                customerName = b.walkInName ?: b.customerId?.let { customerNameById[it] } ?: "Customer",
                shopName = state.shopSettings.shopName,
                alertMobile = state.shopSettings.adminAlertMobile,
                isPinned = false,
                onAccept = { onUpdateBooking(b.id, "confirmed", null, null, null) },
                onReject = { rejectTarget = b },
                onReschedule = { rescheduleTarget = b },
                onComplete = { onUpdateBooking(b.id, "completed", null, null, null) },
                onNoShow = { onUpdateBooking(b.id, "no_show", null, null, null) },
                onMarkPaid = { onVerifyPayment(b.id, "paid") },
                onMarkRefunded = { onVerifyPayment(b.id, "refunded") },
                onViewReceipt = { receiptTarget = b },
              )
            }
          }
        }

        AdminTab.BOOKINGS -> {
          if (state.bookings.isEmpty()) {
            item { EmptyStateCard("No bookings yet", "Customer and walk-in bookings will appear here.") }
          } else {
            items(state.bookings, key = { it.id }) { b ->
              AdminBookingCard(
                booking = b,
                customerMobile = b.walkInMobile ?: b.customerId?.let { customerMobileById[it] },
                customerName = b.walkInName ?: b.customerId?.let { customerNameById[it] } ?: "Customer",
                shopName = state.shopSettings.shopName,
                alertMobile = state.shopSettings.adminAlertMobile,
                isPinned = b.id == pinnedBooking?.id,
                onAccept = { onUpdateBooking(b.id, "confirmed", null, null, null) },
                onReject = { rejectTarget = b },
                onReschedule = { rescheduleTarget = b },
                onComplete = { onUpdateBooking(b.id, "completed", null, null, null) },
                onNoShow = { onUpdateBooking(b.id, "no_show", null, null, null) },
                onMarkPaid = { onVerifyPayment(b.id, "paid") },
                onMarkRefunded = { onVerifyPayment(b.id, "refunded") },
                onViewReceipt = { receiptTarget = b },
              )
            }
          }
        }

        AdminTab.SERVICES -> {
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = {
                  onTouchActivity()
                  isNewService = true
                  serviceEditor = SalonService(
                    id = "",
                    name = "",
                    category = SampleCatalogData.serviceCategories.first(),
                    description = "",
                    durationMinutes = 30,
                    priceInr = 150,
                    imageKey = "haircut",
                    photoUrl = null,
                    isPopular = false,
                    isActive = true,
                    sortOrder = state.services.size + 1,
                  )
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                  containerColor = SalonTheme.colors.actionDark,
                  contentColor = SalonTheme.colors.onActionDark,
                ),
                modifier = Modifier.weight(1f).height(48.dp),
              ) { Text("+ Add Service") }
              OutlinedButton(
                onClick = {
                  onTouchActivity()
                  isNewOffer = true
                  val todayStr = SalonTimeAndValidation.todayIsoDate()
                  val endStr = SalonTimeAndValidation.upcomingDates(14).last()
                  offerEditor = SalonOffer("", "Festival Offer", "Special discount", 15, todayStr, endStr, null, true, "ATUL")
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f).height(48.dp),
              ) { Text("+ Add Banner / Offer") }
            }
          }
          items(state.services, key = { it.id }) { svc ->
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = SalonTheme.colors.cardSurface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(svc.name, style = MaterialTheme.typography.titleSmall)
                  Text(
                    "${svc.category} • ${SalonTimeAndValidation.formatInr(svc.priceInr)} • ${svc.durationMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = svc.isActive,
                  onCheckedChange = { onSaveService(svc.copy(isActive = it), false) },
                )
                TextButton(onClick = {
                  isNewService = false
                  serviceEditor = svc
                }) { Text("Edit") }
                IconButton(onClick = { deleteServiceTarget = svc }) {
                  Icon(Icons.Filled.Delete, contentDescription = "Delete ${svc.name}")
                }
              }
            }
          }
          if (state.offers.isNotEmpty()) {
            item { Text("Banners & Offers", style = MaterialTheme.typography.titleMedium) }
            items(state.offers, key = { it.id }) { offer ->
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${offer.title} (${offer.discountPercent}% • ${offer.code})", style = MaterialTheme.typography.titleSmall)
                    Text("${offer.subtitle} • ${offer.validFrom} to ${offer.validTo}", style = MaterialTheme.typography.bodySmall)
                  }
                  Switch(
                    checked = offer.isActive,
                    onCheckedChange = { onSaveOffer(offer.copy(isActive = it), false) },
                  )
                  TextButton(onClick = {
                    isNewOffer = false
                    offerEditor = offer
                  }) { Text("Edit") }
                  IconButton(onClick = { onDeleteOffer(offer.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete ${offer.title}")
                  }
                }
              }
            }
          }
        }

        AdminTab.SHOP -> {
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(AdminSettingsSection.entries) { sec ->
                FilterChip(
                  selected = settingsSection == sec,
                  onClick = { settingsSection = sec },
                  label = { Text(sec.label) },
                  modifier = Modifier.testTag("admin_settings_sec_${sec.name.lowercase()}"),
                )
              }
            }
          }
          when (settingsSection) {
            AdminSettingsSection.SALON_INFO -> {
              item {
                AdminSalonInfoSettingsCard(
                  initial = state.shopSettings,
                  onSave = onSaveShopSettings,
                )
              }
            }
            AdminSettingsSection.HOURS_BREAK -> {
              if (state.lunchOverlapBookings.isNotEmpty()) {
                item {
                  AdminLunchOverlapAlertCard(
                    overlaps = state.lunchOverlapBookings,
                    onReschedule = { b -> rescheduleTarget = b },
                  )
                }
              }
              item {
                AdminLunchBreakSettingsCard(
                  initial = state.shopSettings,
                  onSave = onSaveShopSettings,
                )
              }
              item { Text("Working Hours", style = MaterialTheme.typography.titleMedium) }
              items(state.workingHours, key = { it.dayOfWeek }) { hr ->
                AdminWorkingHourRow(hr = hr, closedLabel = t["closed_today"], onSave = onSaveWorkingHour)
              }
              item {
                AdminBlockedDatesCard(
                  blocks = state.blockedSlots,
                  onAdd = onAddBlock,
                  onDelete = onDeleteBlock,
                )
              }
            }
            AdminSettingsSection.BOOKING_RULES -> {
              item {
                AdminBookingRulesSettingsCard(
                  initial = state.shopSettings,
                  onSave = onSaveShopSettings,
                )
              }
            }
            AdminSettingsSection.PAYMENTS -> {
              item {
                AdminPaymentSettingsCard(
                  initial = state.shopSettings,
                  onSave = onSaveShopSettings,
                )
              }
            }
            AdminSettingsSection.APP_CONFIG -> {
              item {
                AdminAppConfigSettingsCard(
                  initial = state.shopSettings,
                  onSave = onSaveShopSettings,
                )
              }
              item {
                AdminI18nEditorCard(
                  initial = state.shopSettings,
                  onSave = onSaveShopSettings,
                )
              }
            }
            AdminSettingsSection.ADMIN_ACCOUNT -> {
              item {
                AdminAccountSettingsCard(
                  profile = state.profile,
                  isBusy = state.isBusy,
                  snackbarMessage = state.snackbarMessage,
                  onChangePassword = onChangePassword,
                  onOpenCreateAdmin = { showCreateAdminDialog = true },
                  onRequestLogout = { showLogoutDialog = true },
                )
              }
            }
          }
        }

        AdminTab.STUDIO -> {
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Stylists (${state.stylists.size})", style = MaterialTheme.typography.titleMedium)
              TextButton(onClick = {
                isNewStylist = true
                stylistEditor = Stylist("", "", "", true, state.stylists.size + 1)
              }) { Text("+ Add Stylist") }
            }
          }
          items(state.stylists, key = { it.id }) { st ->
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = SalonTheme.colors.cardSurface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(st.name, style = MaterialTheme.typography.titleSmall)
                  Text(st.specialty, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = st.isActive, onCheckedChange = { onSaveStylist(st.copy(isActive = it), false) })
                TextButton(onClick = { isNewStylist = false; stylistEditor = st }) { Text("Edit") }
                IconButton(onClick = { onDeleteStylist(st.id) }) {
                  Icon(Icons.Filled.Delete, contentDescription = "Delete ${st.name}")
                }
              }
            }
          }
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Gallery Photos (${state.galleryPhotos.size})", style = MaterialTheme.typography.titleMedium)
              TextButton(onClick = {
                galleryEditor = GalleryPhoto("", "", "", "", state.galleryPhotos.size + 1, true, "")
              }) { Text("+ Add Photo") }
            }
          }
          if (state.galleryPhotos.isEmpty()) {
            item {
              EmptyStateCard("No gallery photos", "Add salon work photos to display inside About Atul Salon.")
            }
          } else {
            items(state.galleryPhotos, key = { it.id }) { photo ->
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = SalonTheme.colors.cardSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(photo.title, style = MaterialTheme.typography.titleSmall)
                    Text(photo.imageUrl, style = MonoTextStyle, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  IconButton(onClick = { onDeleteGalleryPhoto(photo.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete ${photo.title}")
                  }
                }
              }
            }
          }
        }

        AdminTab.REVIEWS -> {
          adminReviewsModerationSection(
            reviews = state.reviews,
            selectedFilter = reviewFilter,
            onSelectFilter = { reviewFilter = it },
            t = t,
            onModerateReview = onModerateReview,
            onRequestReject = { rev -> rejectReviewTarget = rev },
            onToggleVisibility = onToggleReviewVisibility,
            onDeleteReview = onDeleteReview,
          )
        }

        AdminTab.PEOPLE -> {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Customers (${state.adminCustomers.size})", style = MaterialTheme.typography.titleMedium)
              Button(
                onClick = {
                  onTouchActivity()
                  showCreateAdminDialog = true
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.height(48.dp).testTag("create_admin_button"),
              ) {
                Icon(Icons.Filled.AdminPanelSettings, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(t["create_admin"])
              }
            }
          }
          items(state.adminCustomers, key = { it.id }) { c ->
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = SalonTheme.colors.cardSurface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(c.fullName, style = MaterialTheme.typography.titleSmall)
                    Text(
                      "${c.mobile}${if (c.email.isNotBlank()) " • ${c.email}" else ""}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (c.phoneVerified) {
                      StatusPill(text = t["verified_badge"], tone = "confirmed")
                    }
                    if (c.isBlocked) {
                      StatusPill(text = t["blocked_badge"], tone = "rejected")
                    } else {
                      StatusPill(text = c.role.uppercase(), tone = if (c.isAdmin) "info" else "neutral")
                    }
                  }
                }
                val isSelf = c.id == state.profile?.id
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (c.isBlocked && !c.blockedReason.isNullOrBlank()) {
                    Text(
                      c.blockedReason,
                      style = MaterialTheme.typography.bodySmall,
                      color = StatusBookedText,
                      modifier = Modifier.weight(1f),
                    )
                  } else {
                    Spacer(modifier = Modifier.weight(1f))
                  }
                  if (!isSelf) {
                    OutlinedButton(
                      onClick = {
                        onTouchActivity()
                        onSetUserRole(c.id, if (c.isAdmin) "customer" else "admin")
                      },
                      shape = RoundedCornerShape(50),
                      modifier = Modifier
                        .height(48.dp)
                        .testTag(if (c.isAdmin) "demote_admin_${c.id}" else "promote_admin_${c.id}"),
                    ) {
                      Text(if (c.isAdmin) t["remove_admin"] else t["make_admin"])
                    }
                  }
                  if (!c.isAdmin) {
                    if (c.isBlocked) {
                      OutlinedButton(
                        onClick = { onToggleUserBlock(c.id, false, null) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.height(48.dp).testTag("unblock_user_${c.id}"),
                      ) { Text(t["unblock_user"]) }
                    } else {
                      OutlinedButton(
                        onClick = { blockUserTarget = c },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, StatusBookedText.copy(alpha = 0.7f)),
                        modifier = Modifier.height(48.dp).testTag("block_user_${c.id}"),
                      ) {
                        Icon(Icons.Filled.Block, contentDescription = null, tint = StatusBookedText)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t["block_user"], color = StatusBookedText)
                      }
                    }
                  }
                }
              }
            }
          }
          item { Text("Payments Ledger (${state.adminPayments.size})", style = MaterialTheme.typography.titleMedium) }
          items(state.adminPayments, key = { it.id }) { p ->
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = SalonTheme.colors.cardSurface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${p.customerName} • ${SalonTimeAndValidation.formatInr(p.amountInr)}", style = MaterialTheme.typography.titleSmall)
                  Text(
                    "${p.method.uppercase()}${if (!p.utrReference.isNullOrBlank()) " • UTR: ${p.utrReference}" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (p.status != "paid") {
                  TextButton(onClick = { onVerifyPayment(p.bookingId, "paid") }) {
                    Text("Confirm")
                  }
                } else {
                  StatusPill(text = t["pay_status_paid"], tone = "paid")
                }
              }
            }
          }
        }

        AdminTab.AUDIT -> {
          item { Text("${t["audit_logs"]} (${state.adminAuditLogs.size})", style = MaterialTheme.typography.titleMedium) }
          if (state.adminAuditLogs.isEmpty()) {
            item {
              EmptyStateCard(
                title = t["audit_logs"],
                subtitle = "Admin changes to services, bookings, hours, settings, and customer blocks will be logged here.",
              )
            }
          } else {
            items(state.adminAuditLogs, key = { it.id }) { log ->
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = SalonTheme.colors.cardSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(log.action.replace('_', ' '), style = MaterialTheme.typography.titleSmall)
                    StatusPill(text = log.targetTable, tone = "info")
                  }
                  if (log.detailsSummary.isNotBlank()) {
                    Text(log.detailsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                  }
                  Text(
                    "${log.adminName} • ${log.targetId?.ifBlank { null } ?: "-"} • ${log.createdAt.take(19).replace('T', ' ')}",
                    style = MonoTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
          item { Text("Error Logs (${state.adminErrorLogs.size})", style = MaterialTheme.typography.titleMedium) }
          if (state.adminErrorLogs.isEmpty()) {
            item { EmptyStateCard("No error logs", "Runtime and sync errors are recorded here safely without passwords or secrets.") }
          } else {
            items(state.adminErrorLogs, key = { it.id }) { err ->
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = SalonTheme.colors.cardSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text("${err.platform.uppercase()} · ${err.screen} · v${err.appVersion}", style = MaterialTheme.typography.labelMedium, color = StatusBookedText)
                  Text(err.errorMessage, style = MaterialTheme.typography.bodySmall)
                  Text(err.createdAt.take(19).replace('T', ' '), style = MonoTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showWalkInDialog && state.services.isNotEmpty()) {
    WalkInDialog(
      services = state.services,
      shopSettings = state.shopSettings,
      onDismiss = { showWalkInDialog = false },
      onSubmit = { name, mobile, svcId, date, time, method, paid ->
        onAddWalkIn(name, mobile, svcId, date, time, method, paid)
        showWalkInDialog = false
      },
    )
  }

  deleteServiceTarget?.let { svc ->
    AlertDialog(
      onDismissRequest = { deleteServiceTarget = null },
      title = { Text("Delete Service?") },
      text = { Text("Remove \"${svc.name}\" from the salon menu? Existing bookings keep their saved service snapshot.") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteService(svc.id)
            deleteServiceTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusBookedText),
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { deleteServiceTarget = null }) { Text(t["cancel"]) }
      },
    )
  }

  blockUserTarget?.let { target ->
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { blockUserTarget = null },
      title = { Text("${t["block_user"]} ${target.fullName}") },
      text = {
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("Reason (optional)") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onToggleUserBlock(target.id, true, reason.trim().ifBlank { "Blocked by admin" })
            blockUserTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusBookedText),
        ) { Text(t["block_user"]) }
      },
      dismissButton = {
        TextButton(onClick = { blockUserTarget = null }) { Text(t["cancel"]) }
      },
    )
  }

  rejectTarget?.let { target ->
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { rejectTarget = null },
      title = { Text("Reject Booking") },
      text = {
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("Reason (required)") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (reason.trim().length >= 3) {
              onUpdateBooking(target.id, "rejected", reason.trim(), null, null)
              rejectTarget = null
            }
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = SalonTheme.colors.actionDark,
            contentColor = SalonTheme.colors.onActionDark,
          ),
        ) { Text("Reject") }
      },
      dismissButton = { TextButton(onClick = { rejectTarget = null }) { Text(t["cancel"]) } },
    )
  }

  rescheduleTarget?.let { target ->
    var date by remember { mutableStateOf(target.requestedRescheduleDate ?: target.bookingDate) }
    var time by remember { mutableStateOf(target.requestedRescheduleTime ?: target.startTime) }
    var timeError by remember { mutableStateOf<String?>(null) }
    val s = state.shopSettings
    AlertDialog(
      onDismissRequest = { rescheduleTarget = null },
      title = { Text("Reschedule Booking") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (s.lunchBreakEnabled) {
            Text(
              s.lunchBreakLabel.ifBlank { SalonTimeAndValidation.lunchBreakBannerLabel(s.lunchBreakStart, s.lunchBreakEnd) },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
          OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") })
          OutlinedTextField(
            value = time,
            onValueChange = {
              time = it
              timeError = null
            },
            label = { Text("Time (HH:mm, e.g. 17:30)") },
            isError = timeError != null,
            supportingText = timeError?.let { msg -> { Text(msg) } },
          )
        }
      },
      confirmButton = {
        Button(onClick = {
          val normalized = SalonTimeAndValidation.normalizeTime24(time)
          if (SalonTimeAndValidation.isInLunchBreak(normalized, target.durationMinutes, s.lunchBreakEnabled, s.lunchBreakStart, s.lunchBreakEnd)) {
            timeError = SalonTimeAndValidation.lunchBreakMessage(s.lunchBreakStart, s.lunchBreakEnd)
          } else {
            onUpdateBooking(target.id, "reschedule", null, date.trim(), normalized)
            rescheduleTarget = null
          }
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { rescheduleTarget = null }) { Text(t["cancel"]) } },
    )
  }

  serviceEditor?.let { svc ->
    var name by remember { mutableStateOf(svc.name) }
    var category by remember { mutableStateOf(svc.category) }
    var price by remember { mutableStateOf(svc.priceInr.toString()) }
    var duration by remember { mutableStateOf(svc.durationMinutes.toString()) }
    var imageKey by remember { mutableStateOf(svc.imageKey) }
    var photoUrl by remember { mutableStateOf(svc.photoUrl.orEmpty()) }
    var desc by remember { mutableStateOf(svc.description) }
    var isPopular by remember { mutableStateOf(svc.isPopular) }
    var isActive by remember { mutableStateOf(svc.isActive) }

    val photoPicker = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
      if (uri != null) {
        photoUrl = uri.toString()
      }
    }

    AlertDialog(
      onDismissRequest = { serviceEditor = null },
      title = { Text(if (isNewService) "Add Service" else "Edit Service") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service Name") })
          Text("Category", style = MaterialTheme.typography.labelSmall)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SampleCatalogData.serviceCategories) { cat ->
              FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
            }
          }
          OutlinedTextField(value = price, onValueChange = { price = it.filter(Char::isDigit) }, label = { Text("Price (₹)") })
          OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit) }, label = { Text("Duration (mins)") })
          Text("Built-in Service Artwork", style = MaterialTheme.typography.labelSmall)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(presetServiceImageKeys) { (key, label) ->
              FilterChip(selected = imageKey == key, onClick = { imageKey = key }, label = { Text(label) })
            }
          }
          OutlinedButton(
            onClick = {
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Choose Photo from Device")
          }
          OutlinedTextField(value = photoUrl, onValueChange = { photoUrl = it }, label = { Text("Photo URL (optional)") })
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isPopular, onCheckedChange = { isPopular = it })
            Text("Popular service")
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isActive, onCheckedChange = { isActive = it })
            Text("Service active")
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          onSaveService(
            svc.copy(
              name = name.trim(),
              category = category,
              priceInr = price.toIntOrNull() ?: svc.priceInr,
              durationMinutes = (duration.toIntOrNull() ?: svc.durationMinutes).coerceAtLeast(10),
              imageKey = imageKey,
              photoUrl = photoUrl.trim().ifBlank { null },
              description = desc.trim(),
              isPopular = isPopular,
              isActive = isActive,
            ),
            isNewService,
          )
          serviceEditor = null
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { serviceEditor = null }) { Text(t["cancel"]) } },
    )
  }

  offerEditor?.let { offer ->
    var title by remember { mutableStateOf(offer.title) }
    var subtitle by remember { mutableStateOf(offer.subtitle) }
    var code by remember { mutableStateOf(offer.code) }
    var percent by remember { mutableStateOf(offer.discountPercent.toString()) }
    var validTo by remember { mutableStateOf(offer.validTo) }
    AlertDialog(
      onDismissRequest = { offerEditor = null },
      title = { Text(if (isNewOffer) "Add Banner / Offer" else "Edit Banner / Offer") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Offer Title") })
          OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtitle") })
          OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Promo Code") })
          OutlinedTextField(value = percent, onValueChange = { percent = it.filter(Char::isDigit) }, label = { Text("Discount %") })
          OutlinedTextField(value = validTo, onValueChange = { validTo = it }, label = { Text("Valid To (YYYY-MM-DD)") })
        }
      },
      confirmButton = {
        Button(onClick = {
          onSaveOffer(
            offer.copy(
              title = title.trim(),
              subtitle = subtitle.trim(),
              code = code.trim().ifBlank { "ATUL" },
              discountPercent = (percent.toIntOrNull() ?: 10).coerceIn(1, 80),
              validTo = validTo.trim(),
            ),
            isNewOffer,
          )
          offerEditor = null
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { offerEditor = null }) { Text(t["cancel"]) } },
    )
  }

  stylistEditor?.let { st ->
    var sName by remember { mutableStateOf(st.name) }
    var sSpec by remember { mutableStateOf(st.specialty) }
    AlertDialog(
      onDismissRequest = { stylistEditor = null },
      title = { Text(if (isNewStylist) "Add Stylist" else "Edit Stylist") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = sName, onValueChange = { sName = it }, label = { Text("Stylist Name") })
          OutlinedTextField(value = sSpec, onValueChange = { sSpec = it }, label = { Text("Specialty") })
        }
      },
      confirmButton = {
        Button(onClick = {
          if (sName.isNotBlank()) {
            onSaveStylist(st.copy(name = sName.trim(), specialty = sSpec.trim().ifBlank { "Hair & Grooming" }), isNewStylist)
            stylistEditor = null
          }
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { stylistEditor = null }) { Text(t["cancel"]) } },
    )
  }

  galleryEditor?.let { ph ->
    var title by remember { mutableStateOf(ph.title) }
    var url by remember { mutableStateOf(ph.imageUrl) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) url = uri.toString()
    }
    AlertDialog(
      onDismissRequest = { galleryEditor = null },
      title = { Text("Add Gallery Photo") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") })
          OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Choose Photo")
          }
          OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Image URL") })
        }
      },
      confirmButton = {
        Button(onClick = {
          if (title.isNotBlank() && url.isNotBlank()) {
            onSaveGalleryPhoto(ph.copy(title = title.trim(), imageUrl = url.trim()), true)
            galleryEditor = null
          }
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { galleryEditor = null }) { Text(t["cancel"]) } },
    )
  }

  if (showLogoutDialog) {
    AlertDialog(
      onDismissRequest = { showLogoutDialog = false },
      title = { Text(t["admin_logout_confirm_title"]) },
      text = { Text(t["admin_logout_confirm_body"]) },
      confirmButton = {
        Button(
          onClick = {
            showLogoutDialog = false
            onLogout()
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusBookedText),
          modifier = Modifier.testTag("confirm_admin_logout_button"),
        ) { Text(t["admin_logout"]) }
      },
      dismissButton = {
        TextButton(onClick = { showLogoutDialog = false }) { Text(t["cancel"]) }
      },
    )
  }

  if (showCreateAdminDialog) {
    var adminName by remember { mutableStateOf("") }
    var adminMobile by remember { mutableStateOf("") }
    var adminEmail by remember { mutableStateOf("") }
    var adminPassword by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
      onDismissRequest = { showCreateAdminDialog = false },
      title = { Text(t["create_admin"]) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = adminName,
            onValueChange = { adminName = it; formError = null },
            label = { Text("Full Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("create_admin_name_input"),
          )
          OutlinedTextField(
            value = adminMobile,
            onValueChange = { adminMobile = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13); formError = null },
            label = { Text("10-digit Mobile") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("create_admin_mobile_input"),
          )
          OutlinedTextField(
            value = adminEmail,
            onValueChange = { adminEmail = it; formError = null },
            label = { Text("Email Address") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("create_admin_email_input"),
          )
          OutlinedTextField(
            value = adminPassword,
            onValueChange = { adminPassword = it; formError = null },
            label = { Text("Password (min 8 chars)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().testTag("create_admin_password_input"),
          )
          if (formError != null) {
            Text(formError!!, color = StatusBookedText, style = MaterialTheme.typography.bodySmall)
          }
        }
      },
      confirmButton = {
        Button(
          enabled = !state.isBusy,
          onClick = {
            val cleanMobile = SalonTimeAndValidation.normalizeIndianMobile(adminMobile)
            when {
              !SalonTimeAndValidation.isValidName(adminName) -> formError = "Enter a valid full name."
              !SalonTimeAndValidation.isValidIndianMobile(cleanMobile) -> formError = "Enter a valid 10-digit Indian mobile number."
              !SalonTimeAndValidation.isValidEmail(adminEmail.trim()) -> formError = "Enter a valid email address."
              !SalonTimeAndValidation.isValidPassword(adminPassword) -> formError = "Password must be at least 8 characters."
              else -> {
                onCreateAdmin(adminName.trim(), cleanMobile, adminEmail.trim(), adminPassword) {
                  showCreateAdminDialog = false
                }
              }
            }
          },
          modifier = Modifier.testTag("submit_create_admin_button"),
        ) { Text(t["create_admin"]) }
      },
      dismissButton = {
        TextButton(onClick = { showCreateAdminDialog = false }) { Text(t["cancel"]) }
      },
    )
  }

  rejectReviewTarget?.let { rev ->
    AdminReviewRejectDialog(
      review = rev,
      onDismiss = { rejectReviewTarget = null },
      onConfirmReject = { note ->
        onModerateReview(rev.id, "rejected", false, note)
        rejectReviewTarget = null
      },
    )
  }

  receiptTarget?.let { b ->
    val cName = b.walkInName ?: b.customerId?.let { customerNameById[it] } ?: "Customer"
    val cMobile = b.walkInMobile ?: b.customerId?.let { customerMobileById[it] } ?: "-"
    val cEmail = b.customerId?.let { customerEmailById[it] } ?: "-"
    val receipt = ReceiptGenerator.buildReceiptData(
      booking = b,
      profile = null,
      settings = state.shopSettings,
      customerNameOverride = cName,
      customerMobileOverride = cMobile,
      customerEmailOverride = cEmail,
    )
    ReceiptDialog(
      receipt = receipt,
      onNotify = onNotify,
      onDismiss = { receiptTarget = null },
    )
  }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
private fun AdminBookingCard(
  booking: Booking,
  customerMobile: String?,
  customerName: String,
  shopName: String,
  alertMobile: String,
  isPinned: Boolean,
  onAccept: () -> Unit,
  onReject: () -> Unit,
  onReschedule: () -> Unit,
  onComplete: () -> Unit,
  onNoShow: () -> Unit,
  onMarkPaid: () -> Unit,
  onMarkRefunded: () -> Unit,
  onViewReceipt: () -> Unit = {},
) {
  val t = salonStrings()
  val context = LocalContext.current
  val targetPhone = customerMobile?.takeIf { it.isNotBlank() } ?: alertMobile
  val alertMsg = "Hello $customerName, your appointment at $shopName for ${booking.serviceName} (${booking.stylistName}) on " +
    "${SalonTimeAndValidation.friendlyDate(booking.bookingDate)} at ${SalonTimeAndValidation.formatTime12(booking.startTime)} " +
    "is ${t.bookingStatus(booking.status)}."

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(
      width = if (isPinned) 1.5.dp else 1.dp,
      color = if (isPinned) SalonTheme.colors.accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            "${if (isPinned) "PINNED · " else ""}${booking.serviceName}${if (booking.isWalkIn) " (Walk-In)" else ""}",
            style = MaterialTheme.typography.titleSmall,
          )
          Text(
            "${SalonTimeAndValidation.friendlyDate(booking.bookingDate)} • ${SalonTimeAndValidation.formatTime12(booking.startTime)} • ${SalonTimeAndValidation.formatInr(booking.finalPriceInr)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text("$customerName ${customerMobile.orEmpty()} · ${booking.stylistName}".trim(), style = MaterialTheme.typography.bodySmall)
          if (!booking.selectedHairstyle.isNullOrBlank()) {
            Text(
              "${t["selected_hairstyle_label"]}: ${booking.selectedHairstyle}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          if (!booking.utrReference.isNullOrBlank()) {
            Text("UPI UTR: ${booking.utrReference}", style = MonoTextStyle, color = MaterialTheme.colorScheme.primary)
          }
        }
        StatusPill(text = t.bookingStatus(booking.status), tone = booking.status)
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        if (booking.status == "pending") {
          Button(onClick = onAccept, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) { Text("Accept") }
          OutlinedButton(onClick = onReject, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) { Text("Reject") }
        }
        if (booking.status == "confirmed") {
          Button(onClick = onComplete, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) { Text("Complete") }
          OutlinedButton(onClick = onNoShow, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(48.dp)) { Text("No-Show") }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (booking.status in setOf("pending", "confirmed")) {
          TextButton(onClick = onReschedule) { Text("Reschedule") }
        }
        if (booking.paymentStatus != "paid") {
          TextButton(onClick = onMarkPaid) {
            Text(if (booking.paymentMethod == "upi") "Verify UPI" else "Mark Cash")
          }
        } else {
          StatusPill(text = t["pay_status_paid"], tone = "paid")
          TextButton(onClick = onMarkRefunded) { Text("Refund") }
        }
        IconButton(
          onClick = onViewReceipt,
          modifier = Modifier.testTag("admin_receipt_${booking.id}"),
        ) {
          Icon(Icons.Filled.ReceiptLong, contentDescription = t["view_receipt_btn"], tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = { openWhatsAppMessage(context, targetPhone, alertMsg) }) {
          Icon(Icons.Filled.Chat, contentDescription = t["whatsapp_alert"], tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = { openSmsMessage(context, targetPhone, alertMsg) }) {
          Icon(Icons.Filled.Sms, contentDescription = t["sms_alert"], tint = MaterialTheme.colorScheme.onSurface)
        }
      }
    }
  }
}

@Composable
private fun WalkInDialog(
  services: List<SalonService>,
  shopSettings: ShopSettings,
  onDismiss: () -> Unit,
  onSubmit: (String, String, String, String, String, String, Boolean) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var mobile by remember { mutableStateOf("") }
  var serviceId by remember { mutableStateOf(services.first().id) }
  var date by remember { mutableStateOf(SalonTimeAndValidation.todayIsoDate()) }
  var time by remember { mutableStateOf("11:00") }
  var timeError by remember { mutableStateOf<String?>(null) }
  var method by remember { mutableStateOf("cash") }
  var markPaid by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Walk-In Booking") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (shopSettings.lunchBreakEnabled) {
          Text(
            shopSettings.lunchBreakLabel.ifBlank {
              SalonTimeAndValidation.lunchBreakBannerLabel(shopSettings.lunchBreakStart, shopSettings.lunchBreakEnd)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name") })
        OutlinedTextField(value = mobile, onValueChange = { mobile = it.filter(Char::isDigit).take(10) }, label = { Text("Mobile (optional)") })
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(services) { s ->
            FilterChip(selected = s.id == serviceId, onClick = { serviceId = s.id }, label = { Text(s.name) })
          }
        }
        OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") })
        OutlinedTextField(
          value = time,
          onValueChange = {
            time = it
            timeError = null
          },
          label = { Text("Time (HH:mm)") },
          isError = timeError != null,
          supportingText = timeError?.let { msg -> { Text(msg) } },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = markPaid, onCheckedChange = { markPaid = it })
          Text("Mark paid now")
        }
      }
    },
    confirmButton = {
      Button(onClick = {
        val normalized = SalonTimeAndValidation.normalizeTime24(time)
        val duration = services.firstOrNull { it.id == serviceId }?.durationMinutes ?: 30
        if (SalonTimeAndValidation.isInLunchBreak(normalized, duration, shopSettings.lunchBreakEnabled, shopSettings.lunchBreakStart, shopSettings.lunchBreakEnd)) {
          timeError = SalonTimeAndValidation.lunchBreakMessage(shopSettings.lunchBreakStart, shopSettings.lunchBreakEnd)
        } else {
          onSubmit(name, mobile, serviceId, date.trim(), normalized, method, markPaid)
        }
      }) { Text("Add Walk-In") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun AdminSalonInfoSettingsCard(initial: ShopSettings, onSave: (ShopSettings) -> Unit) {
  var shopName by remember(initial) { mutableStateOf(initial.shopName) }
  var description by remember(initial) { mutableStateOf(initial.salonDescription) }
  var logoUrl by remember(initial) { mutableStateOf(initial.salonLogoUrl) }
  var ownerName by remember(initial) { mutableStateOf(initial.ownerName) }
  var ownerMobile by remember(initial) { mutableStateOf(initial.ownerMobile) }
  var whatsappNumber by remember(initial) { mutableStateOf(initial.whatsappNumber) }
  var adminAlertMobile by remember(initial) { mutableStateOf(initial.adminAlertMobile) }
  var contactEmail by remember(initial) { mutableStateOf(initial.contactEmail) }
  var address by remember(initial) { mutableStateOf(initial.address) }
  var mapsUrl by remember(initial) { mutableStateOf(initial.mapsUrl) }
  var directionsInfo by remember(initial) { mutableStateOf(initial.directionsInfo) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Salon Information", style = MaterialTheme.typography.titleMedium)
      OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Salon Name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Salon Description") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = logoUrl, onValueChange = { logoUrl = it }, label = { Text("Logo URL (optional)") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = ownerMobile, onValueChange = { ownerMobile = it }, label = { Text("Owner Mobile") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = whatsappNumber, onValueChange = { whatsappNumber = it }, label = { Text("WhatsApp Number") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = adminAlertMobile, onValueChange = { adminAlertMobile = it }, label = { Text("Admin Alert Mobile (WhatsApp/SMS)") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = contactEmail, onValueChange = { contactEmail = it }, label = { Text("Contact Email") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Shop Location / Address") },
        modifier = Modifier.fillMaxWidth().testTag("admin_shop_address_input"),
      )
      OutlinedTextField(value = mapsUrl, onValueChange = { mapsUrl = it }, label = { Text("Google Maps URL") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = directionsInfo, onValueChange = { directionsInfo = it }, label = { Text("Landmark / Directions") }, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = {
          onSave(
            initial.copy(
              shopName = shopName.trim(),
              salonDescription = description.trim(),
              salonLogoUrl = logoUrl.trim(),
              ownerName = ownerName.trim(),
              ownerMobile = ownerMobile.trim(),
              whatsappNumber = whatsappNumber.trim(),
              adminAlertMobile = adminAlertMobile.trim(),
              contactEmail = contactEmail.trim(),
              address = address.trim(),
              mapsUrl = mapsUrl.trim(),
              directionsInfo = directionsInfo.trim(),
            )
          )
        },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_shop_settings_button"),
      ) { Text("Save Salon Info") }
    }
  }
}

@Composable
private fun AdminLunchOverlapAlertCard(
  overlaps: List<Booking>,
  onReschedule: (Booking) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth().testTag("admin_lunch_overlap_alert"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        "Existing Bookings Overlapping Lunch Break (${overlaps.size})",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
      Text(
        "These appointments are preserved and were NOT cancelled. Reschedule them manually if needed.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
      overlaps.take(6).forEach { b ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            "${b.bookingCode} · ${b.bookingDate} ${SalonTimeAndValidation.formatTime12(b.startTime)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = { onReschedule(b) }) { Text("Reschedule") }
        }
      }
    }
  }
}

@Composable
private fun AdminLunchBreakSettingsCard(initial: ShopSettings, onSave: (ShopSettings) -> Unit) {
  var enabled by remember(initial) { mutableStateOf(initial.lunchBreakEnabled) }
  var start by remember(initial) { mutableStateOf(initial.lunchBreakStart) }
  var end by remember(initial) { mutableStateOf(initial.lunchBreakEnd) }
  var label by remember(initial) { mutableStateOf(initial.lunchBreakLabel) }
  var weeklyHoliday by remember(initial) { mutableStateOf(initial.weeklyHolidayNote) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Daily Lunch & Rest Break", style = MaterialTheme.typography.titleMedium)
          Text(
            "Blocks booking, walk-in, and reschedule slots during rest hours.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(checked = enabled, onCheckedChange = { enabled = it }, modifier = Modifier.testTag("admin_lunch_enabled_switch"))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = start,
          onValueChange = { start = it },
          label = { Text("Start (HH:mm)") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("admin_lunch_start_input"),
        )
        OutlinedTextField(
          value = end,
          onValueChange = { end = it },
          label = { Text("End (HH:mm)") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("admin_lunch_end_input"),
        )
      }
      OutlinedTextField(
        value = label,
        onValueChange = { label = it },
        label = { Text("Notice Banner Text") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_lunch_label_input"),
      )
      OutlinedTextField(
        value = weeklyHoliday,
        onValueChange = { weeklyHoliday = it },
        label = { Text("Weekly Holiday Note (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Button(
        onClick = {
          val normStart = SalonTimeAndValidation.normalizeTime24(start)
          val normEnd = SalonTimeAndValidation.normalizeTime24(end)
          onSave(
            initial.copy(
              lunchBreakEnabled = enabled,
              lunchBreakStart = normStart,
              lunchBreakEnd = normEnd,
              lunchBreakLabel = label.trim().ifBlank { SalonTimeAndValidation.lunchBreakBannerLabel(normStart, normEnd) },
              weeklyHolidayNote = weeklyHoliday.trim(),
            )
          )
        },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_lunch_settings_button"),
      ) { Text("Save Break Settings") }
    }
  }
}

@Composable
private fun AdminWorkingHourRow(
  hr: WorkingHour,
  closedLabel: String,
  onSave: (WorkingHour) -> Unit,
) {
  var editing by remember { mutableStateOf(false) }
  var openTime by remember(hr) { mutableStateOf(hr.openTime) }
  var closeTime by remember(hr) { mutableStateOf(hr.closeTime) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(hr.dayName, style = MaterialTheme.typography.titleSmall)
          Text(
            if (hr.isOpen) "${hr.openTime} – ${hr.closeTime}" else closedLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(onClick = { editing = !editing }) { Text(if (editing) "Done" else "Edit") }
        Switch(
          checked = hr.isOpen,
          onCheckedChange = { onSave(hr.copy(isOpen = it)) },
        )
      }
      if (editing) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(value = openTime, onValueChange = { openTime = it }, label = { Text("Open") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = closeTime, onValueChange = { closeTime = it }, label = { Text("Close") }, singleLine = true, modifier = Modifier.weight(1f))
          Button(onClick = {
            onSave(hr.copy(openTime = SalonTimeAndValidation.normalizeTime24(openTime), closeTime = SalonTimeAndValidation.normalizeTime24(closeTime)))
            editing = false
          }) { Text("Save") }
        }
      }
    }
  }
}

@Composable
private fun AdminBookingRulesSettingsCard(initial: ShopSettings, onSave: (ShopSettings) -> Unit) {
  var interval by remember(initial) { mutableStateOf(initial.slotIntervalMinutes.toString()) }
  var maxAdvance by remember(initial) { mutableStateOf(initial.maxAdvanceDays.toString()) }
  var cancelWindow by remember(initial) { mutableStateOf(initial.cancellationWindowHours.toString()) }
  var rescheduleWindow by remember(initial) { mutableStateOf(initial.rescheduleWindowHours.toString()) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Booking Configuration", style = MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = interval, onValueChange = { interval = it.filter(Char::isDigit) }, label = { Text("Slot interval (min)") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = maxAdvance, onValueChange = { maxAdvance = it.filter(Char::isDigit) }, label = { Text("Max advance days") }, modifier = Modifier.weight(1f))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = cancelWindow, onValueChange = { cancelWindow = it.filter(Char::isDigit) }, label = { Text("Cancel window (hrs)") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = rescheduleWindow, onValueChange = { rescheduleWindow = it.filter(Char::isDigit) }, label = { Text("Reschedule hrs") }, modifier = Modifier.weight(1f))
      }
      Button(
        onClick = {
          onSave(
            initial.copy(
              slotIntervalMinutes = (interval.toIntOrNull() ?: 30).coerceIn(10, 120),
              maxAdvanceDays = (maxAdvance.toIntOrNull() ?: 30).coerceIn(1, 365),
              cancellationWindowHours = (cancelWindow.toIntOrNull() ?: 2).coerceIn(0, 168),
              rescheduleWindowHours = (rescheduleWindow.toIntOrNull() ?: 2).coerceIn(0, 168),
            )
          )
        },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) { Text("Save Booking Rules") }
    }
  }
}

@Composable
private fun AdminPaymentSettingsCard(initial: ShopSettings, onSave: (ShopSettings) -> Unit) {
  var cashEnabled by remember(initial) { mutableStateOf(initial.cashEnabled) }
  var upiEnabled by remember(initial) { mutableStateOf(initial.upiEnabled) }
  var upiId by remember(initial) { mutableStateOf(initial.upiId) }
  var payeeName by remember(initial) { mutableStateOf(initial.upiPayeeName) }
  var instructions by remember(initial) { mutableStateOf(initial.paymentInstructions) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Payment Settings", style = MaterialTheme.typography.titleMedium)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Accept Cash at Salon")
        Switch(checked = cashEnabled, onCheckedChange = { cashEnabled = it })
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Accept UPI Payments")
        Switch(checked = upiEnabled, onCheckedChange = { upiEnabled = it })
      }
      OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = payeeName, onValueChange = { payeeName = it }, label = { Text("UPI Payee Name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Payment Instructions (optional)") }, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = {
          onSave(
            initial.copy(
              cashEnabled = cashEnabled,
              upiEnabled = upiEnabled,
              upiId = upiId.trim(),
              upiPayeeName = payeeName.trim().ifBlank { initial.shopName },
              paymentInstructions = instructions.trim(),
            )
          )
        },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) { Text("Save Payment Settings") }
    }
  }
}

@Composable
private fun AdminAppConfigSettingsCard(initial: ShopSettings, onSave: (ShopSettings) -> Unit) {
  var defaultLang by remember(initial) { mutableStateOf(initial.defaultLanguage) }
  var registrationEnabled by remember(initial) { mutableStateOf(initial.registrationEnabled) }
  var notificationsEnabled by remember(initial) { mutableStateOf(initial.notificationsEnabled) }
  var latestVersion by remember(initial) { mutableStateOf(initial.latestAppVersion) }
  var minVersion by remember(initial) { mutableStateOf(initial.minAppVersion) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Application Configuration", style = MaterialTheme.typography.titleMedium)
      Text("Default Language", style = MaterialTheme.typography.labelMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEach { lang ->
          FilterChip(
            selected = defaultLang == lang.code,
            onClick = { defaultLang = lang.code },
            label = { Text(lang.nativeLabel) },
          )
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Allow Customer Registration")
        Switch(checked = registrationEnabled, onCheckedChange = { registrationEnabled = it })
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Enable Notifications")
        Switch(checked = notificationsEnabled, onCheckedChange = { notificationsEnabled = it })
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = latestVersion, onValueChange = { latestVersion = it }, label = { Text("Latest Version") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = minVersion, onValueChange = { minVersion = it }, label = { Text("Min Version") }, modifier = Modifier.weight(1f))
      }
      Button(
        onClick = {
          onSave(
            initial.copy(
              defaultLanguage = defaultLang,
              registrationEnabled = registrationEnabled,
              notificationsEnabled = notificationsEnabled,
              latestAppVersion = latestVersion.trim().ifBlank { "1.0" },
              minAppVersion = minVersion.trim().ifBlank { "1.0" },
            )
          )
        },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = SalonTheme.colors.actionDark, contentColor = SalonTheme.colors.onActionDark),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) { Text("Save App Config") }
    }
  }
}

// AdminAccountSettingsCard extracted to AdminReviewAndAccountComponents.kt

@Composable
private fun AdminI18nEditorCard(initial: ShopSettings, onSave: (ShopSettings) -> Unit) {
  var selectedLang by remember { mutableStateOf(AppLanguage.EN) }
  val langCode = selectedLang.code
  val currentMap = remember(initial.i18nOverrides, langCode) {
    initial.i18nOverrides[langCode].orEmpty()
  }
  var appNameText by remember(initial.i18nOverrides, langCode) {
    mutableStateOf(currentMap["app_name"].orEmpty())
  }
  var subtitleText by remember(initial.i18nOverrides, langCode) {
    mutableStateOf(currentMap["auth_subtitle"].orEmpty())
  }
  var searchHintText by remember(initial.i18nOverrides, langCode) {
    mutableStateOf(currentMap["search_hint"].orEmpty())
  }
  var upiNoteText by remember(initial.i18nOverrides, langCode) {
    mutableStateOf(currentMap["upi_verification_note"].orEmpty())
  }
  var offlineText by remember(initial.i18nOverrides, langCode) {
    mutableStateOf(currentMap["offline_banner"].orEmpty())
  }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("App Text Editor (EN / MR / HI)", style = MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEach { lang ->
          FilterChip(
            selected = selectedLang == lang,
            onClick = { selectedLang = lang },
            label = { Text(lang.nativeLabel) },
          )
        }
      }
      OutlinedTextField(value = appNameText, onValueChange = { appNameText = it }, label = { Text("App Title override") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = subtitleText, onValueChange = { subtitleText = it }, label = { Text("Subtitle override") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = searchHintText, onValueChange = { searchHintText = it }, label = { Text("Search Hint override") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = upiNoteText, onValueChange = { upiNoteText = it }, label = { Text("UPI Verification Note override") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = offlineText, onValueChange = { offlineText = it }, label = { Text("Offline Banner override") }, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = {
          val updatedLangMap = buildMap<String, String> {
            putAll(currentMap)
            if (appNameText.isNotBlank()) put("app_name", appNameText.trim()) else remove("app_name")
            if (subtitleText.isNotBlank()) put("auth_subtitle", subtitleText.trim()) else remove("auth_subtitle")
            if (searchHintText.isNotBlank()) put("search_hint", searchHintText.trim()) else remove("search_hint")
            if (upiNoteText.isNotBlank()) put("upi_verification_note", upiNoteText.trim()) else remove("upi_verification_note")
            if (offlineText.isNotBlank()) put("offline_banner", offlineText.trim()) else remove("offline_banner")
          }
          val nextOverrides = initial.i18nOverrides.toMutableMap().apply {
            if (updatedLangMap.isEmpty()) remove(langCode) else put(langCode, updatedLangMap)
          }
          onSave(initial.copy(i18nOverrides = nextOverrides))
        },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
          containerColor = SalonTheme.colors.actionDark,
          contentColor = SalonTheme.colors.onActionDark,
        ),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) { Text("Save ${selectedLang.label} Text") }
    }
  }
}

@Composable
private fun AdminBlockedDatesCard(
  blocks: List<BlockedSlot>,
  onAdd: (BlockedSlot) -> Unit,
  onDelete: (String) -> Unit,
) {
  var date by remember { mutableStateOf(SalonTimeAndValidation.todayIsoDate()) }
  var reason by remember { mutableStateOf("Shop Holiday") }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Holidays & Blocked Dates", style = MaterialTheme.typography.titleMedium)
      OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = { onAdd(BlockedSlot("", date.trim(), true, null, null, reason)) },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
          containerColor = SalonTheme.colors.actionDark,
          contentColor = SalonTheme.colors.onActionDark,
        ),
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Block Full Day") }
      blocks.forEach { blk ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("${blk.blockDate} — ${blk.reason}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
          IconButton(onClick = { onDelete(blk.id) }) {
            Icon(Icons.Filled.Delete, contentDescription = "Remove block")
          }
        }
      }
    }
  }
}
