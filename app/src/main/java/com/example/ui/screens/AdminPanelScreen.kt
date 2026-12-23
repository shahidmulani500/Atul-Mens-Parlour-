package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BlockedSlot
import com.example.model.Booking
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.WorkingHour
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SalonTheme
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

private enum class AdminTab(val label: String) {
  DASHBOARD("Dashboard"),
  BOOKINGS("Bookings"),
  SERVICES("Services"),
  SHOP("Shop"),
  PEOPLE("Customers"),
}

@Composable
fun AdminPanelScreen(
  state: SalonUiState,
  onRefresh: () -> Unit,
  onUpdateBooking: (id: String, status: String, reason: String?, newDate: String?, newTime: String?) -> Unit,
  onVerifyPayment: (bookingId: String, status: String) -> Unit,
  onAddWalkIn: (name: String, mobile: String, serviceId: String, date: String, time: String, method: String, paid: Boolean) -> Unit,
  onSaveService: (SalonService, isNew: Boolean) -> Unit,
  onDeleteService: (String) -> Unit,
  onSaveOffer: (SalonOffer, isNew: Boolean) -> Unit,
  onSaveShopSettings: (ShopSettings) -> Unit,
  onSaveWorkingHour: (WorkingHour) -> Unit,
  onAddBlock: (BlockedSlot) -> Unit,
  onDeleteBlock: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  var tab by remember { mutableStateOf(AdminTab.DASHBOARD) }
  var showWalkInDialog by remember { mutableStateOf(false) }
  var rejectTarget by remember { mutableStateOf<Booking?>(null) }
  var rescheduleTarget by remember { mutableStateOf<Booking?>(null) }
  var serviceEditor by remember { mutableStateOf<SalonService?>(null) }
  var isNewService by remember { mutableStateOf(false) }
  var offerEditor by remember { mutableStateOf<Boolean>(false) }

  val today = remember { SalonTimeAndValidation.todayIsoDate() }
  val todaysBookings = state.bookings.filter { it.bookingDate == today && it.status !in setOf("rejected", "cancelled") }
  val pendingBookings = state.bookings.filter { it.status == "pending" }
  val verifiedEarnings = state.adminPayments.filter { it.status == "paid" }.sumOf { it.amountInr }

  // Role gate safeguard in UI (real enforcement is in Postgres RLS + RPCs!)
  if (state.profile?.isAdmin != true) {
    Column(
      modifier = modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      EmptyStateCard(
        title = "Admin Access Only",
        subtitle = "This area is restricted to Atul Saloon administrators.",
        actionLabel = "Go Back",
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
    // Header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Column {
          Text("Admin Panel", style = MaterialTheme.typography.headlineSmall)
          Text(
            "${state.shopSettings.shopName} • ${state.shopSettings.ownerName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      IconButton(onClick = onRefresh) {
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
          onClick = { tab = item },
          label = { Text(item.label) },
          modifier = Modifier.testTag("admin_tab_${item.name.lowercase()}"),
        )
      }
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
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
              MetricCard("Today", "${todaysBookings.size}", Modifier.weight(1f))
              MetricCard("Pending", "${pendingBookings.size}", Modifier.weight(1f))
              MetricCard("Earnings", SalonTimeAndValidation.formatInr(verifiedEarnings), Modifier.weight(1f))
            }
          }
          item {
            Button(
              onClick = { showWalkInDialog = true },
              shape = RoundedCornerShape(50),
              colors = ButtonDefaults.buttonColors(
                containerColor = SalonTheme.colors.actionDark,
                contentColor = SalonTheme.colors.onActionDark,
              ),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_walkin_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Add Walk-In Booking")
            }
          }
          item {
            Text("Pending Requests (${pendingBookings.size})", style = MaterialTheme.typography.titleMedium)
          }
          if (pendingBookings.isEmpty()) {
            item {
              EmptyStateCard(
                title = "All caught up",
                subtitle = "No pending booking requests right now.",
              )
            }
          } else {
            items(pendingBookings, key = { it.id }) { b ->
              AdminBookingCard(
                booking = b,
                onAccept = { onUpdateBooking(b.id, "confirmed", null, null, null) },
                onReject = { rejectTarget = b },
                onReschedule = { rescheduleTarget = b },
                onComplete = { onUpdateBooking(b.id, "completed", null, null, null) },
                onNoShow = { onUpdateBooking(b.id, "no_show", null, null, null) },
                onMarkPaid = { onVerifyPayment(b.id, "paid") },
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
                onAccept = { onUpdateBooking(b.id, "confirmed", null, null, null) },
                onReject = { rejectTarget = b },
                onReschedule = { rescheduleTarget = b },
                onComplete = { onUpdateBooking(b.id, "completed", null, null, null) },
                onNoShow = { onUpdateBooking(b.id, "no_show", null, null, null) },
                onMarkPaid = { onVerifyPayment(b.id, "paid") },
              )
            }
          }
        }

        AdminTab.SERVICES -> {
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = {
                  isNewService = true
                  serviceEditor = SalonService("", "", "Haircuts", "", 30, 150, "haircut", false, true, state.services.size + 1)
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                  containerColor = SalonTheme.colors.actionDark,
                  contentColor = SalonTheme.colors.onActionDark,
                ),
                modifier = Modifier.weight(1f),
              ) { Text("+ Add Service") }
              OutlinedButton(
                onClick = { offerEditor = true },
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f),
              ) { Text("+ Add Offer") }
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
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(svc.name, style = MaterialTheme.typography.titleSmall)
                  Text(
                    "${svc.category} • ${SalonTimeAndValidation.formatInr(svc.priceInr)} • ${svc.durationMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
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
            item { Text("Active Offers", style = MaterialTheme.typography.titleMedium) }
            items(state.offers, key = { it.id }) { offer ->
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${offer.title} (${offer.discountPercent}% off)", style = MaterialTheme.typography.titleSmall)
                    Text("${offer.validFrom} to ${offer.validTo}", style = MaterialTheme.typography.bodySmall)
                  }
                  Switch(
                    checked = offer.isActive,
                    onCheckedChange = { onSaveOffer(offer.copy(isActive = it), false) },
                  )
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
                    if (hr.isOpen) "${hr.openTime} – ${hr.closeTime}" else "Closed",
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

        AdminTab.PEOPLE -> {
          item { Text("Customers (${state.adminCustomers.size})", style = MaterialTheme.typography.titleMedium) }
          items(state.adminCustomers, key = { it.id }) { c ->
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
                  Text(c.fullName, style = MaterialTheme.typography.titleSmall)
                  Text("${c.mobile} • ${c.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(text = c.role.uppercase(), tone = if (c.isAdmin) "info" else "neutral")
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
                  StatusPill(text = "Paid", tone = "paid")
                }
              }
            }
          }
        }
      }
    }
  }

  // Walk-in Dialog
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

  // Reject Reason Dialog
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
      dismissButton = { TextButton(onClick = { rejectTarget = null }) { Text("Cancel") } },
    )
  }

  // Admin Reschedule Dialog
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
      dismissButton = { TextButton(onClick = { rescheduleTarget = null }) { Text("Cancel") } },
    )
  }

  // Service Editor Dialog
  serviceEditor?.let { svc ->
    var name by remember { mutableStateOf(svc.name) }
    var category by remember { mutableStateOf(svc.category) }
    var price by remember { mutableStateOf(svc.priceInr.toString()) }
    var duration by remember { mutableStateOf(svc.durationMinutes.toString()) }
    var desc by remember { mutableStateOf(svc.description) }
    AlertDialog(
      onDismissRequest = { serviceEditor = null },
      title = { Text(if (isNewService) "Add Service" else "Edit Service") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service Name") })
          OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category (Haircuts, Beard, Facial, Hair Colour, Spa, Combo)") })
          OutlinedTextField(value = price, onValueChange = { price = it.filter(Char::isDigit) }, label = { Text("Price (₹)") })
          OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit) }, label = { Text("Duration (mins)") })
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
        }
      },
      confirmButton = {
        Button(onClick = {
          onSaveService(
            svc.copy(
              name = name,
              category = category,
              priceInr = price.toIntOrNull() ?: svc.priceInr,
              durationMinutes = (duration.toIntOrNull() ?: svc.durationMinutes).coerceAtLeast(10),
              description = desc,
            ),
            isNewService,
          )
          serviceEditor = null
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { serviceEditor = null }) { Text("Cancel") } },
    )
  }

  // Add Offer Dialog
  if (offerEditor) {
    var title by remember { mutableStateOf("Weekend Special") }
    var percent by remember { mutableStateOf("15") }
    val from = SalonTimeAndValidation.todayIsoDate()
    var validTo by remember { mutableStateOf(SalonTimeAndValidation.upcomingDates(14).last()) }
    AlertDialog(
      onDismissRequest = { offerEditor = false },
      title = { Text("Add Offer") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Offer Title") })
          OutlinedTextField(value = percent, onValueChange = { percent = it.filter(Char::isDigit) }, label = { Text("Discount %") })
          OutlinedTextField(value = validTo, onValueChange = { validTo = it }, label = { Text("Valid To (YYYY-MM-DD)") })
        }
      },
      confirmButton = {
        Button(onClick = {
          onSaveOffer(
            SalonOffer("", title, "Limited time offer", (percent.toIntOrNull() ?: 10).coerceIn(1, 80), from, validTo, null, true),
            true,
          )
          offerEditor = false
        }) { Text("Add") }
      },
      dismissButton = { TextButton(onClick = { offerEditor = false }) { Text("Cancel") } },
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
  onAccept: () -> Unit,
  onReject: () -> Unit,
  onReschedule: () -> Unit,
  onComplete: () -> Unit,
  onNoShow: () -> Unit,
  onMarkPaid: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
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
          Text(
            "${booking.serviceName}${if (booking.isWalkIn) " (Walk-In)" else ""}",
            style = MaterialTheme.typography.titleSmall,
          )
          Text(
            "${SalonTimeAndValidation.friendlyDate(booking.bookingDate)} • ${SalonTimeAndValidation.formatTime12(booking.startTime)} • ${SalonTimeAndValidation.formatInr(booking.finalPriceInr)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (!booking.walkInName.isNullOrBlank()) {
            Text("Client: ${booking.walkInName} ${booking.walkInMobile.orEmpty()}", style = MaterialTheme.typography.bodySmall)
          }
          if (!booking.utrReference.isNullOrBlank()) {
            Text("UPI UTR: ${booking.utrReference}", style = MonoTextStyle, color = MaterialTheme.colorScheme.primary)
          }
        }
        StatusPill(text = booking.status, tone = booking.status)
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        if (booking.status == "pending") {
          Button(onClick = onAccept, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { Text("Accept") }
          OutlinedButton(onClick = onReject, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { Text("Reject") }
        }
        if (booking.status == "confirmed") {
          Button(onClick = onComplete, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { Text("Complete") }
          OutlinedButton(onClick = onNoShow, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { Text("No-Show") }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        if (booking.status in setOf("pending", "confirmed")) {
          TextButton(onClick = onReschedule) { Text("Reschedule") }
        }
        if (booking.paymentStatus != "paid") {
          TextButton(onClick = onMarkPaid) {
            Text(if (booking.paymentMethod == "upi") "Verify UPI Paid" else "Mark Cash Paid")
          }
        } else {
          StatusPill(text = "Paid", tone = "paid")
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
  var address by remember(initial) { mutableStateOf(initial.address) }
  var upiId by remember(initial) { mutableStateOf(initial.upiId) }
  var interval by remember(initial) { mutableStateOf(initial.slotIntervalMinutes.toString()) }
  var cancelWindow by remember(initial) { mutableStateOf(initial.cancellationWindowHours.toString()) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Shop & Payment Settings", style = MaterialTheme.typography.titleMedium)
      OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Shop Name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = ownerMobile, onValueChange = { ownerMobile = it }, label = { Text("Owner Mobile") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Shop Location / Address") },
        modifier = Modifier.fillMaxWidth().testTag("admin_shop_address_input"),
      )
      OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID (e.g. shahidmulani500@oksbi)") }, modifier = Modifier.fillMaxWidth())
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = interval, onValueChange = { interval = it.filter(Char::isDigit) }, label = { Text("Slot min") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = cancelWindow, onValueChange = { cancelWindow = it.filter(Char::isDigit) }, label = { Text("Cancel hrs") }, modifier = Modifier.weight(1f))
      }
      Button(
        onClick = {
          onSave(
            initial.copy(
              shopName = shopName.trim(),
              ownerName = ownerName.trim(),
              ownerMobile = ownerMobile.trim(),
              address = address.trim(),
              upiId = upiId.trim(),
              slotIntervalMinutes = interval.toIntOrNull() ?: 30,
              cancellationWindowHours = cancelWindow.toIntOrNull() ?: 2,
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
