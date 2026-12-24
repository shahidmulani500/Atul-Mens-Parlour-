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
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.example.model.GalleryPhoto
import com.example.model.SalonReview
import com.example.model.Stylist
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.openSmsMessage
import com.example.ui.components.openWhatsAppMessage
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedText
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

private enum class AdminTab(val label: String) {
  DASHBOARD("Dashboard"),
  BOOKINGS("Bookings"),
  SERVICES("Services"),
  SHOP("Shop & Text"),
  STUDIO("Stylists & Gallery"),
  REVIEWS("Reviews"),
  PEOPLE("Customers"),
  AUDIT("Logs"),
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
  onDeleteReview: (String) -> Unit,
  onSaveOffer: (SalonOffer, isNew: Boolean) -> Unit,
  onDeleteOffer: (String) -> Unit,
  onSaveShopSettings: (ShopSettings) -> Unit,
  onSaveWorkingHour: (WorkingHour) -> Unit,
  onAddBlock: (BlockedSlot) -> Unit,
  onDeleteBlock: (String) -> Unit,
  onToggleUserBlock: (userId: String, blocked: Boolean, reason: String?) -> Unit,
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
  var showWalkInDialog by remember { mutableStateOf(false) }
  var rejectTarget by remember { mutableStateOf<Booking?>(null) }
  var rescheduleTarget by remember { mutableStateOf<Booking?>(null) }
  var serviceEditor by remember { mutableStateOf<SalonService?>(null) }
  var isNewService by remember { mutableStateOf(false) }
  var offerEditor by remember { mutableStateOf<SalonOffer?>(null) }
  var isNewOffer by remember { mutableStateOf(true) }
  var stylistEditor by remember { mutableStateOf<Stylist?>(null) }
  var isNewStylist by remember { mutableStateOf(true) }
  var galleryEditor by remember { mutableStateOf<GalleryPhoto?>(null) }
  var blockUserTarget by remember { mutableStateOf<UserProfile?>(null) }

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
      IconButton(onClick = {
        onTouchActivity()
        onRefresh()
      }) {
        Icon(Icons.Filled.Refresh, contentDescription = "Refresh admin data")
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(AdminTab.entries) { item ->
        FilterChip(
          selected = tab == item,
          onClick = {
            onTouchActivity()
            tab = item
          },
          label = { Text(if (item == AdminTab.AUDIT) t["audit_logs"] else item.label) },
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
                IconButton(onClick = { onDeleteService(svc.id) }) {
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
            AdminShopSettingsCard(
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
          item { Text("Working Hours", style = MaterialTheme.typography.titleMedium) }
          items(state.workingHours, key = { it.dayOfWeek }) { hr ->
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = SalonTheme.colors.cardSurface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(hr.dayName, style = MaterialTheme.typography.titleSmall)
                  Text(
                    if (hr.isOpen) "${hr.openTime} – ${hr.closeTime}" else t["closed_today"],
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = hr.isOpen,
                  onCheckedChange = { onSaveWorkingHour(hr.copy(isOpen = it)) },
                )
              }
            }
          }
          item {
            AdminBlockedDatesCard(
              blocks = state.blockedSlots,
              onAdd = onAddBlock,
              onDelete = onDeleteBlock,
            )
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
          item { Text("Customer Reviews (${state.reviews.size})", style = MaterialTheme.typography.titleMedium) }
          if (state.reviews.isEmpty()) {
            item { EmptyStateCard("No reviews yet", "Only customers with completed bookings can submit verified reviews.") }
          } else {
            items(state.reviews, key = { it.id }) { rev ->
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = SalonTheme.colors.cardSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      Icon(Icons.Filled.Star, contentDescription = null, tint = SalonTheme.colors.accent)
                      Text("${rev.rating}/5 · ${rev.customerName}", style = MaterialTheme.typography.titleSmall)
                    }
                    if (rev.comment.isNotBlank()) {
                      Text(rev.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                  }
                  IconButton(onClick = { onToggleReviewVisibility(rev.id, !rev.isVisible) }) {
                    Icon(
                      if (rev.isVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                      contentDescription = if (rev.isVisible) "Hide review" else "Show review",
                    )
                  }
                  IconButton(onClick = { onDeleteReview(rev.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete review")
                  }
                }
              }
            }
          }
        }

        AdminTab.PEOPLE -> {
          item { Text("Customers (${state.adminCustomers.size})", style = MaterialTheme.typography.titleMedium) }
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
                if (!c.isAdmin) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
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
      onDismiss = { showWalkInDialog = false },
      onSubmit = { name, mobile, svcId, date, time, method, paid ->
        onAddWalkIn(name, mobile, svcId, date, time, method, paid)
        showWalkInDialog = false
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
    AlertDialog(
      onDismissRequest = { rescheduleTarget = null },
      title = { Text("Reschedule Booking") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") })
          OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Time (HH:mm)") })
        }
      },
      confirmButton = {
        Button(onClick = {
          onUpdateBooking(target.id, "reschedule", null, date.trim(), SalonTimeAndValidation.normalizeTime24(time))
          rescheduleTarget = null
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

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
  onDismiss: () -> Unit,
  onSubmit: (String, String, String, String, String, String, Boolean) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var mobile by remember { mutableStateOf("") }
  var serviceId by remember { mutableStateOf(services.first().id) }
  var date by remember { mutableStateOf(SalonTimeAndValidation.todayIsoDate()) }
  var time by remember { mutableStateOf("11:00") }
  var method by remember { mutableStateOf("cash") }
  var markPaid by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Walk-In Booking") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name") })
        OutlinedTextField(value = mobile, onValueChange = { mobile = it.filter(Char::isDigit).take(10) }, label = { Text("Mobile (optional)") })
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(services) { s ->
            FilterChip(selected = s.id == serviceId, onClick = { serviceId = s.id }, label = { Text(s.name) })
          }
        }
        OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") })
        OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Time (HH:mm)") })
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = markPaid, onCheckedChange = { markPaid = it })
          Text("Mark paid now")
        }
      }
    },
    confirmButton = {
      Button(onClick = {
        onSubmit(name, mobile, serviceId, date.trim(), SalonTimeAndValidation.normalizeTime24(time), method, markPaid)
      }) { Text("Add Walk-In") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun AdminShopSettingsCard(initial: ShopSettings, onSave: (ShopSettings) -> Unit) {
  var shopName by remember(initial) { mutableStateOf(initial.shopName) }
  var ownerName by remember(initial) { mutableStateOf(initial.ownerName) }
  var ownerMobile by remember(initial) { mutableStateOf(initial.ownerMobile) }
  var whatsappNumber by remember(initial) { mutableStateOf(initial.whatsappNumber) }
  var adminAlertMobile by remember(initial) { mutableStateOf(initial.adminAlertMobile) }
  var contactEmail by remember(initial) { mutableStateOf(initial.contactEmail) }
  var address by remember(initial) { mutableStateOf(initial.address) }
  var upiId by remember(initial) { mutableStateOf(initial.upiId) }
  var interval by remember(initial) { mutableStateOf(initial.slotIntervalMinutes.toString()) }
  var cancelWindow by remember(initial) { mutableStateOf(initial.cancellationWindowHours.toString()) }
  var latestVersion by remember(initial) { mutableStateOf(initial.latestAppVersion) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Shop, Contact & UPI Settings", style = MaterialTheme.typography.titleMedium)
      OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Shop Name") }, modifier = Modifier.fillMaxWidth())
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
      OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID") }, modifier = Modifier.fillMaxWidth())
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = interval, onValueChange = { interval = it.filter(Char::isDigit) }, label = { Text("Slot min") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = cancelWindow, onValueChange = { cancelWindow = it.filter(Char::isDigit) }, label = { Text("Cancel hrs") }, modifier = Modifier.weight(1f))
      }
      OutlinedTextField(value = latestVersion, onValueChange = { latestVersion = it }, label = { Text("Latest App Version") }, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = {
          onSave(
            initial.copy(
              shopName = shopName.trim(),
              ownerName = ownerName.trim(),
              ownerMobile = ownerMobile.trim(),
              whatsappNumber = whatsappNumber.trim(),
              adminAlertMobile = adminAlertMobile.trim(),
              contactEmail = contactEmail.trim(),
              address = address.trim(),
              upiId = upiId.trim(),
              slotIntervalMinutes = interval.toIntOrNull() ?: 30,
              cancellationWindowHours = cancelWindow.toIntOrNull() ?: 2,
              latestAppVersion = latestVersion.trim().ifBlank { "1.0" },
            )
          )
        },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
          containerColor = SalonTheme.colors.actionDark,
          contentColor = SalonTheme.colors.onActionDark,
        ),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_shop_settings_button"),
      ) { Text("Save Shop Settings") }
    }
  }
}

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
