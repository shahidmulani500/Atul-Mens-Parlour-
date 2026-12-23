package com.example.ui.screens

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
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.model.Booking
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SalonTheme
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

@Composable
fun MyBookingsScreen(
  state: SalonUiState,
  onOpenAuth: () -> Unit,
  onBookNow: () -> Unit,
  onCancelBooking: (String) -> Unit,
  onRequestReschedule: (bookingId: String, newDate: String, newTime: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var filterTab by remember { mutableStateOf("Upcoming") }
  var rescheduleTarget by remember { mutableStateOf<Booking?>(null) }
  var cancelTarget by remember { mutableStateOf<Booking?>(null) }

  val filtered = remember(state.bookings, filterTab) {
    val active = setOf("pending", "confirmed")
    when (filterTab) {
      "Upcoming" -> state.bookings.filter { it.status in active }
      "History" -> state.bookings.filter { it.status !in active }
      else -> state.bookings
    }
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("My Bookings", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Track status, cancel or request a reschedule",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (state.session == null) {
      item {
        EmptyStateCard(
          title = "Sign in to view your bookings",
          subtitle = "Track pending requests, accepted appointments, and payment verification status in real time.",
          icon = Icons.Outlined.CalendarMonth,
          actionLabel = "Log In / Sign Up",
          onAction = onOpenAuth,
        )
      }
      return@LazyColumn
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Upcoming", "History", "All").forEach { tab ->
          FilterChip(
            selected = filterTab == tab,
            onClick = { filterTab = tab },
            label = { Text(tab) },
            modifier = Modifier.testTag("bookings_filter_${tab.lowercase()}"),
          )
        }
      }
    }

    if (filtered.isEmpty()) {
      item {
        EmptyStateCard(
          title = "No $filterTab bookings yet",
          subtitle = "Pick a service and reserve a free slot at Atul Saloon.",
          icon = Icons.Outlined.CalendarMonth,
          actionLabel = "Book Now",
          onAction = onBookNow,
        )
      }
    } else {
      items(filtered, key = { it.id }) { booking ->
        BookingHistoryCard(
          booking = booking,
          onCancel = { cancelTarget = booking },
          onReschedule = { rescheduleTarget = booking },
        )
      }
    }
  }

  cancelTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { cancelTarget = null },
      title = { Text("Cancel booking?") },
      text = {
        Text(
          "Cancel ${target.serviceName} on ${SalonTimeAndValidation.friendlyDate(target.bookingDate)} at ${SalonTimeAndValidation.formatTime12(target.startTime)}? Note: confirmed bookings require ${state.shopSettings.cancellationWindowHours}h advance notice."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onCancelBooking(target.id)
            cancelTarget = null
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = SalonTheme.colors.actionDark,
            contentColor = SalonTheme.colors.onActionDark,
          ),
        ) { Text("Yes, Cancel") }
      },
      dismissButton = {
        TextButton(onClick = { cancelTarget = null }) { Text("Keep") }
      },
    )
  }

  rescheduleTarget?.let { target ->
    RescheduleDialog(
      booking = target,
      onDismiss = { rescheduleTarget = null },
      onSubmit = { d, t ->
        onRequestReschedule(target.id, d, t)
        rescheduleTarget = null
      },
    )
  }
}

@Composable
private fun BookingHistoryCard(
  booking: Booking,
  onCancel: () -> Unit,
  onReschedule: () -> Unit,
) {
  val canModify = booking.status == "pending" || booking.status == "confirmed"
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    shadowElevation = 1.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(booking.serviceName, style = MaterialTheme.typography.titleMedium)
          Text(
            "#${booking.bookingCode}",
            style = MonoTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            "${SalonTimeAndValidation.friendlyDate(booking.bookingDate)} · ${SalonTimeAndValidation.formatTime12(booking.startTime)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        StatusPill(
          text = booking.status.replace('_', ' ').replaceFirstChar { it.uppercase() },
          tone = booking.status,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "${SalonTimeAndValidation.formatInr(booking.finalPriceInr)} • ${booking.paymentMethod.uppercase()}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.primary,
        )
        StatusPill(
          text = when (booking.paymentStatus) {
            "verification_pending" -> "Verification pending"
            "paid" -> "Paid"
            "refunded" -> "Refunded"
            else -> "Unpaid"
          },
          tone = booking.paymentStatus,
        )
      }

      if (!booking.utrReference.isNullOrBlank()) {
        Text(
          "UTR Ref: ${booking.utrReference}",
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (!booking.rejectionReason.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            "Rejection reason: ${booking.rejectionReason}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(10.dp),
          )
        }
      }
      if (booking.requestedRescheduleDate != null && booking.requestedRescheduleTime != null) {
        Text(
          "Reschedule requested: ${SalonTimeAndValidation.friendlyDate(booking.requestedRescheduleDate)} at ${SalonTimeAndValidation.formatTime12(booking.requestedRescheduleTime)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      if (canModify) {
        Spacer(modifier = Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = onReschedule,
            shape = RoundedCornerShape(50),
            modifier = Modifier.weight(1f).height(44.dp),
          ) { Text("Reschedule") }
          Button(
            onClick = onCancel,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
              containerColor = SalonTheme.colors.actionDark,
              contentColor = SalonTheme.colors.onActionDark,
            ),
            modifier = Modifier.weight(1f).height(44.dp),
          ) { Text("Cancel") }
        }
      }
    }
  }
}

@Composable
private fun RescheduleDialog(
  booking: Booking,
  onDismiss: () -> Unit,
  onSubmit: (String, String) -> Unit,
) {
  val dates = remember { SalonTimeAndValidation.upcomingDates(10) }
  var selectedDate by remember { mutableStateOf(booking.bookingDate) }
  var timeInput by remember { mutableStateOf(booking.startTime) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Request Reschedule") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Pick preferred date & 24h time (IST):", style = MaterialTheme.typography.bodySmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(dates) { d ->
            FilterChip(
              selected = selectedDate == d,
              onClick = { selectedDate = d },
              label = { Text(SalonTimeAndValidation.dayNumberLabel(d) + " " + SalonTimeAndValidation.shortDayLabel(d)) },
            )
          }
        }
        OutlinedTextField(
          value = timeInput,
          onValueChange = { timeInput = it },
          label = { Text("Time (HH:mm, e.g. 16:30)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(selectedDate, SalonTimeAndValidation.normalizeTime24(timeInput)) },
        colors = ButtonDefaults.buttonColors(
          containerColor = SalonTheme.colors.actionDark,
          contentColor = SalonTheme.colors.onActionDark,
        ),
      ) { Text("Send Request") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
