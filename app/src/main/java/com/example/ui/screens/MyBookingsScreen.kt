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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import android.content.Intent
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.salonStrings
import com.example.model.Booking
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InlineErrorBanner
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
  onBookAgain: (Booking) -> Unit,
  onCancelBooking: (String) -> Unit,
  onRequestReschedule: (bookingId: String, newDate: String, newTime: String) -> Unit,
  onSubmitReview: (bookingId: String, rating: Int, comment: String) -> Unit,
  onClearBookingError: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val t = salonStrings()
  val context = LocalContext.current
  var filterTab by remember { mutableStateOf("Upcoming") }
  var rescheduleTarget by remember { mutableStateOf<Booking?>(null) }
  var cancelTarget by remember { mutableStateOf<Booking?>(null) }
  var receiptTarget by remember { mutableStateOf<Booking?>(null) }
  var reviewTarget by remember { mutableStateOf<Booking?>(null) }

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
      Text(t["my_bookings"], style = MaterialTheme.typography.headlineMedium)
      Text(
        t["my_bookings_sub"],
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (state.bookingError != null) {
      item {
        InlineErrorBanner(
          message = state.bookingError,
          onDismiss = onClearBookingError,
        )
      }
    }

    if (state.session == null) {
      item {
        EmptyStateCard(
          title = t["sign_in_bookings_title"],
          subtitle = t["sign_in_bookings_sub"],
          icon = Icons.Outlined.CalendarMonth,
          actionLabel = t["login_signup"],
          onAction = onOpenAuth,
        )
      }
      return@LazyColumn
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
          "Upcoming" to t["filter_upcoming"],
          "History" to t["filter_history"],
          "All" to t["filter_all"],
        ).forEach { (tab, label) ->
          FilterChip(
            selected = filterTab == tab,
            onClick = { filterTab = tab },
            label = { Text(label) },
            modifier = Modifier.testTag("bookings_filter_${tab.lowercase()}"),
          )
        }
      }
    }

    if (filtered.isEmpty()) {
      item {
        EmptyStateCard(
          title = t["no_bookings_yet"],
          subtitle = t["no_bookings_sub"],
          icon = Icons.Outlined.CalendarMonth,
          actionLabel = t["book_now"],
          onAction = onBookNow,
        )
      }
    } else {
      items(filtered, key = { it.id }) { booking ->
        BookingHistoryCard(
          booking = booking,
          cancellationWindowHours = state.shopSettings.cancellationWindowHours,
          onCancel = { cancelTarget = booking },
          onReschedule = { rescheduleTarget = booking },
          onBookAgain = { onBookAgain(booking) },
          onOpenReceipt = { receiptTarget = booking },
          onRateReview = { reviewTarget = booking },
        )
      }
    }
  }

  cancelTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { cancelTarget = null },
      title = { Text(t["cancel_dialog_title"]) },
      text = {
        Text(
          t[
            "cancel_dialog_body",
            target.serviceName,
            SalonTimeAndValidation.friendlyDate(target.bookingDate),
            SalonTimeAndValidation.formatTime12(target.startTime),
            state.shopSettings.cancellationWindowHours,
          ]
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
        ) { Text(t["yes_cancel"]) }
      },
      dismissButton = {
        TextButton(onClick = { cancelTarget = null }) { Text(t["keep"]) }
      },
    )
  }

  rescheduleTarget?.let { target ->
    RescheduleDialog(
      booking = target,
      onDismiss = { rescheduleTarget = null },
      onSubmit = { d, tTime ->
        onRequestReschedule(target.id, d, tTime)
        rescheduleTarget = null
      },
    )
  }

  receiptTarget?.let { b ->
    val receiptText = buildString {
      appendLine(state.shopSettings.shopName)
      appendLine(state.shopSettings.address)
      appendLine("Receipt #${b.bookingCode}")
      appendLine("Date: ${SalonTimeAndValidation.friendlyDate(b.bookingDate)} ${SalonTimeAndValidation.formatTime12(b.startTime)}")
      appendLine("Service: ${b.serviceName}")
      appendLine("Stylist: ${b.stylistName}")
      appendLine("Amount: ${SalonTimeAndValidation.formatInr(b.finalPriceInr)} (${b.paymentMethod.uppercase()})")
      appendLine("Payment Status: ${t.paymentStatus(b.paymentStatus)}")
      if (!b.utrReference.isNullOrBlank()) appendLine("UTR: ${b.utrReference}")
      appendLine("Booking Status: ${t.bookingStatus(b.status)}")
    }
    AlertDialog(
      onDismissRequest = { receiptTarget = null },
      title = { Text("Digital Receipt") },
      text = {
        Text(receiptText, style = MonoTextStyle)
      },
      confirmButton = {
        Button(
          onClick = {
            runCatching {
              val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Atul Salon Receipt #${b.bookingCode}")
                putExtra(Intent.EXTRA_TEXT, receiptText)
              }
              context.startActivity(Intent.createChooser(shareIntent, "Share Receipt"))
            }
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = SalonTheme.colors.actionDark,
            contentColor = SalonTheme.colors.onActionDark,
          ),
        ) {
          Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Share")
        }
      },
      dismissButton = { TextButton(onClick = { receiptTarget = null }) { Text(t["close"]) } },
    )
  }

  reviewTarget?.let { target ->
    var rating by remember(target.id) { mutableIntStateOf(5) }
    var comment by remember(target.id) { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { reviewTarget = null },
      title = { Text("Rate & Review") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("${target.serviceName} · ${SalonTimeAndValidation.friendlyDate(target.bookingDate)}", style = MaterialTheme.typography.bodySmall)
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..5).forEach { star ->
              IconButton(onClick = { rating = star }, modifier = Modifier.testTag("review_star_$star")) {
                Icon(
                  imageVector = if (star <= rating) Icons.Filled.Star else Icons.Outlined.StarOutline,
                  contentDescription = "$star stars",
                  tint = SalonTheme.colors.accent,
                )
              }
            }
          }
          OutlinedTextField(
            value = comment,
            onValueChange = { comment = it.take(300) },
            label = { Text("Your review (optional)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("review_comment_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onSubmitReview(target.id, rating, comment.trim())
            reviewTarget = null
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = SalonTheme.colors.actionDark,
            contentColor = SalonTheme.colors.onActionDark,
          ),
          modifier = Modifier.testTag("submit_review_button"),
        ) { Text("Submit") }
      },
      dismissButton = { TextButton(onClick = { reviewTarget = null }) { Text(t["cancel"]) } },
    )
  }
}

@Composable
private fun BookingHistoryCard(
  booking: Booking,
  cancellationWindowHours: Int,
  onCancel: () -> Unit,
  onReschedule: () -> Unit,
  onBookAgain: () -> Unit,
  onOpenReceipt: () -> Unit,
  onRateReview: () -> Unit,
) {
  val t = salonStrings()
  val isActive = booking.status == "pending" || booking.status == "confirmed"
  val withinWindow = isActive && SalonTimeAndValidation.isAtLeastHoursAhead(booking.bookingDate, booking.startTime, cancellationWindowHours)
  val canReview = booking.status == "completed" && !booking.hasReview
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
            "#${booking.bookingCode} · ${booking.stylistName}",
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
          text = t.bookingStatus(booking.status),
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
          text = t.paymentStatus(booking.paymentStatus),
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
            "${booking.rejectionReason}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(10.dp),
          )
        }
      }
      if (booking.requestedRescheduleDate != null && booking.requestedRescheduleTime != null) {
        Text(
          "${SalonTimeAndValidation.friendlyDate(booking.requestedRescheduleDate)} · ${SalonTimeAndValidation.formatTime12(booking.requestedRescheduleTime)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      if (isActive) {
        Spacer(modifier = Modifier.height(2.dp))
        if (!withinWindow) {
          Text(
            "Online cancel/reschedule closes $cancellationWindowHours hours before your slot. Please call the salon.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = onReschedule,
            enabled = withinWindow,
            shape = RoundedCornerShape(50),
            modifier = Modifier.weight(1f).height(48.dp),
          ) { Text(t["reschedule"]) }
          Button(
            onClick = onCancel,
            enabled = withinWindow,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
              containerColor = SalonTheme.colors.actionDark,
              contentColor = SalonTheme.colors.onActionDark,
            ),
            modifier = Modifier.weight(1f).height(48.dp),
          ) { Text(t["cancel"]) }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onOpenReceipt, modifier = Modifier.testTag("receipt_${booking.id}")) {
          Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Receipt")
        }
        TextButton(onClick = onBookAgain, modifier = Modifier.testTag("book_again_${booking.id}")) {
          Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Book Again")
        }
        if (canReview) {
          TextButton(onClick = onRateReview, modifier = Modifier.testTag("rate_review_${booking.id}")) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = SalonTheme.colors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Rate & Review", color = SalonTheme.colors.accent)
          }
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
  val t = salonStrings()
  val dates = remember { SalonTimeAndValidation.upcomingDates(10) }
  var selectedDate by remember { mutableStateOf(booking.bookingDate) }
  var timeInput by remember { mutableStateOf(booking.startTime) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(t["request_reschedule"]) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("IST (Asia/Kolkata)", style = MaterialTheme.typography.bodySmall)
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
      ) { Text(t["send_request"]) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(t["cancel"]) }
    },
  )
}
