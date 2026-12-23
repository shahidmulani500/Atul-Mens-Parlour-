package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ComputedSlot
import com.example.model.SlotState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SetupRequiredBanner
import com.example.ui.components.UpiQrPaymentCard
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusFreeBg
import com.example.ui.theme.StatusFreeText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.WarningColor
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

/**
 * Unified "Book & Slot Board" screen matching attached screen__4__0d7ce793.png & code__3__c2d24f5e.html:
 * - Header: "Asia/Kolkata · Live Availability" + "Book & Slot Board" + interval pill
 * - Selected Service Summary white card with Mulish ₹ price
 * - Horizontal selectable date tiles (Today, Thu, Fri, Sat...)
 * - 2-column tactile Slot Board grid (Booked · FirstName, Pending · FirstName, Selected · Free, Free)
 * - Payment Method 2-column toggle (Cash at Shop / Pay by UPI)
 * - UPI Details panel with Source Code Pro UPI ID (shahidmulani500@oksbi), real Google Pay QR,
 *   orange pill "Pay ₹XXX with UPI App", monospace UTR input
 * - Full-width #18181B pill CTA: "Request <Time> Slot · ₹<Price>"
 */
@Composable
fun BookingScreen(
  state: SalonUiState,
  onSelectDate: (String) -> Unit,
  onConfirmBooking: (
    serviceId: String,
    date: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    note: String?,
    offerId: String?,
    onSuccess: () -> Unit,
  ) -> Unit,
  onUpiCopied: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  val haptics = LocalHapticFeedback.current
  val dates = remember { SalonTimeAndValidation.upcomingDateChips(14) }
  var selectedServiceId by remember(state.preselectedServiceId, state.services) {
    mutableStateOf(state.preselectedServiceId ?: state.services.firstOrNull { it.isActive }?.id)
  }
  val selectedService = state.services.firstOrNull { it.id == selectedServiceId }
  val activeOffer = remember(state.preselectedOfferId, state.offers, selectedServiceId, state.selectedDate) {
    state.offers.firstOrNull { offer ->
      offer.isActive &&
        (state.preselectedOfferId == null || offer.id == state.preselectedOfferId) &&
        (offer.serviceId == null || offer.serviceId == selectedServiceId) &&
        state.selectedDate >= offer.validFrom && state.selectedDate <= offer.validTo
    }
  }
  var applyOffer by remember(activeOffer?.id, selectedServiceId) {
    mutableStateOf(activeOffer != null)
  }

  val daySlots = remember(
    state.selectedDate,
    selectedService?.durationMinutes,
    state.shopSettings.slotIntervalMinutes,
    state.workingHours,
    state.blockedSlots,
    state.slotBoard,
  ) {
    SalonTimeAndValidation.computeDaySlots(
      isoDate = state.selectedDate,
      serviceDurationMinutes = selectedService?.durationMinutes ?: 30,
      intervalMinutes = state.shopSettings.slotIntervalMinutes,
      workingHours = state.workingHours,
      blockedSlots = state.blockedSlots,
      slotBoardEntries = state.slotBoard,
      includePastSlots = false,
    )
  }
  val slotRows = remember(daySlots) { daySlots.chunked(2) }

  var selectedSlotTime by remember(state.preselectedSlotTime, state.selectedDate, selectedServiceId) {
    mutableStateOf(state.preselectedSlotTime)
  }
  LaunchedEffect(daySlots) {
    if (selectedSlotTime != null && daySlots.none { it.time24 == selectedSlotTime && it.state == SlotState.FREE }) {
      selectedSlotTime = null
    }
  }

  var paymentMethod by remember { mutableStateOf("upi") }
  var utrReference by remember { mutableStateOf("") }
  var customerNote by remember { mutableStateOf("") }

  val basePrice = selectedService?.priceInr ?: 0
  val (discountInr, finalPrice) = remember(basePrice, applyOffer, activeOffer) {
    SalonTimeAndValidation.computeDiscountedPrice(basePrice, if (applyOffer) activeOffer else null)
  }

  val selectedSlotLabel = selectedSlotTime?.let { SalonTimeAndValidation.formatTime12(it) } ?: "Slot"

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    // Header
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            "Asia/Kolkata · Live Availability",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            "Book & Slot Board",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }
        Surface(
          shape = RoundedCornerShape(50),
          color = SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        ) {
          Text(
            "${selectedService?.durationMinutes ?: state.shopSettings.slotIntervalMinutes} min",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }
    }

    if (!state.isLocalMode && !state.isSupabaseConfigured) {
      item { SetupRequiredBanner() }
    }

    // Selected Service Summary + Service picker row
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selectedService != null) {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = SalonTheme.colors.cardSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  "Selected Service",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(selectedService.name, style = MaterialTheme.typography.titleLarge)
                Text(
                  "${selectedService.durationMinutes} mins · ${state.shopSettings.ownerName}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp),
                  )
                  Text(
                    state.shopSettings.address,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Text(
                SalonTimeAndValidation.formatInr(finalPrice),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        } else if (state.services.isEmpty()) {
          EmptyStateCard(
            title = "No services loaded",
            subtitle = "Connect Supabase and run supabase/schema.sql to load Atul Saloon's services.",
            icon = Icons.Outlined.ContentCut,
          )
        }

        if (state.services.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.services.filter { it.isActive }, key = { it.id }) { svc ->
              val selected = svc.id == selectedServiceId
              Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) SalonTheme.colors.actionDark else SalonTheme.colors.cardSurface,
                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                  .height(38.dp)
                  .clickable { selectedServiceId = svc.id }
                  .testTag("book_select_service_${svc.id}"),
              ) {
                Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                  Text(
                    "${svc.name} · ${SalonTimeAndValidation.formatInr(svc.priceInr)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }
      }
    }

    // Select Date
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Select Date", style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(dates, key = { it.isoDate }) { chip ->
            val selected = chip.isoDate == state.selectedDate
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = if (selected) SalonTheme.colors.actionDark else SalonTheme.colors.cardSurface,
              border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
              modifier = Modifier
                .width(80.dp)
                .clickable { onSelectDate(chip.isoDate) }
                .testTag("book_date_${chip.isoDate}"),
            ) {
              Column(
                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  chip.topLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  chip.bottomLabel,
                  style = MaterialTheme.typography.titleMedium,
                  color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }

    // 2-Column Live Slot Board Header
    item(key = "slot_board_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Slot Board", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          LegendBadge("Free", StatusFreeBg, StatusFreeText)
          LegendBadge("Pending", StatusPendingBg, StatusPendingText)
        }
      }
    }

    if (daySlots.isEmpty()) {
      item(key = "slot_board_empty") {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            "No open slots available for ${SalonTimeAndValidation.friendlyDate(state.selectedDate)}. Please pick another date.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(items = slotRows, key = { it.first().time24 }) { pair ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          pair.forEach { slot ->
            SlotBoardTile(
              slot = slot,
              selected = selectedSlotTime == slot.time24 && slot.state == SlotState.FREE,
              onClick = {
                if (slot.state == SlotState.FREE) {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  selectedSlotTime = slot.time24
                }
              },
              modifier = Modifier.weight(1f),
            )
          }
          if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
        }
      }
    }

    item(key = "slot_board_privacy_note") {
      Text(
        "Safe view: only first names are shown for held slots. Phone, email & payment stay private.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // Optional Offer Banner
    if (activeOffer != null && selectedService != null) {
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = SalonTheme.colors.surfaceContainerLow,
          border = BorderStroke(1.dp, SalonTheme.colors.accent.copy(alpha = 0.5f)),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { applyOffer = !applyOffer },
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(activeOffer.title, style = MaterialTheme.typography.titleSmall)
              Text(
                "${activeOffer.code} · ${activeOffer.discountPercent}% off (-${SalonTimeAndValidation.formatInr(if (applyOffer) discountInr else (basePrice * activeOffer.discountPercent) / 100)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              if (applyOffer) "Applied" else "Apply",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // Payment Method Toggle (Cash at Shop / Pay by UPI)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Payment Method", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          PaymentMethodPill(
            label = "Cash at Shop",
            icon = Icons.Filled.Payments,
            selected = paymentMethod == "cash",
            onClick = { paymentMethod = "cash" },
            testTag = "payment_cash",
            modifier = Modifier.weight(1f),
          )
          PaymentMethodPill(
            label = "Pay by UPI",
            icon = Icons.Filled.QrCode2,
            selected = paymentMethod == "upi",
            onClick = { paymentMethod = "upi" },
            testTag = "payment_upi",
            modifier = Modifier.weight(1f),
          )
        }

        if (paymentMethod == "upi") {
          UpiQrPaymentCard(
            upiId = state.shopSettings.upiId,
            payeeName = state.shopSettings.upiPayeeName,
            amountInr = finalPrice,
            note = "${state.shopSettings.shopName} ${selectedService?.name ?: "Booking"}",
            onCopied = onUpiCopied,
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("UPI Transaction Reference (UTR)", style = MaterialTheme.typography.labelMedium)
            OutlinedTextField(
              value = utrReference,
              onValueChange = { utrReference = it.trim() },
              placeholder = { Text("Enter 12-digit UTR number") },
              leadingIcon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
              supportingText = { Text(stringResource(R.string.upi_default_note)) },
              textStyle = MonoTextStyle,
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SalonTheme.colors.accent,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = SalonTheme.colors.cardSurface,
                unfocusedContainerColor = SalonTheme.colors.cardSurface,
              ),
              modifier = Modifier.fillMaxWidth().testTag("upi_utr_input"),
            )
          }
        }

        OutlinedTextField(
          value = customerNote,
          onValueChange = { customerNote = it.take(200) },
          placeholder = { Text("Optional note for ${state.shopSettings.ownerName}") },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SalonTheme.colors.accent,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedContainerColor = SalonTheme.colors.cardSurface,
            unfocusedContainerColor = SalonTheme.colors.cardSurface,
          ),
          modifier = Modifier.fillMaxWidth().testTag("booking_note_input"),
        )
      }
    }

    // Confirm Booking CTA
    item {
      Button(
        onClick = {
          val svc = selectedService ?: return@Button
          val slot = selectedSlotTime ?: return@Button
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onConfirmBooking(
            svc.id,
            state.selectedDate,
            slot,
            paymentMethod,
            utrReference.takeIf { paymentMethod == "upi" },
            customerNote.takeIf { it.isNotBlank() },
            if (applyOffer) activeOffer?.id else null,
          ) {
            utrReference = ""
            customerNote = ""
          }
        },
        enabled = !state.isBusy && selectedService != null && selectedSlotTime != null,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
          containerColor = SalonTheme.colors.actionDark,
          contentColor = SalonTheme.colors.onActionDark,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .testTag("confirm_booking_button"),
      ) {
        if (state.isBusy) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), color = SalonTheme.colors.onActionDark, strokeWidth = 2.dp)
        } else {
          Text(
            text = if (selectedSlotTime != null) {
              "Request $selectedSlotLabel Slot · ${SalonTimeAndValidation.formatInr(finalPrice)}"
            } else {
              "Select a Free Slot to Continue"
            },
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@Composable
private fun LegendBadge(label: String, bg: Color, fg: Color) {
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(50))
      .background(bg)
      .padding(horizontal = 10.dp, vertical = 3.dp),
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
  }
}

@Composable
private fun SlotBoardTile(
  slot: ComputedSlot,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bg = when {
    selected -> SalonTheme.colors.actionDark
    slot.state == SlotState.PENDING -> SalonTheme.colors.pendingSlotBg
    slot.state == SlotState.BOOKED || slot.state == SlotState.BLOCKED -> SalonTheme.colors.bookedSlotBg
    else -> SalonTheme.colors.cardSurface
  }
  val border = when {
    selected -> null
    slot.state == SlotState.PENDING -> BorderStroke(1.dp, WarningColor.copy(alpha = 0.35f))
    slot.state == SlotState.FREE -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
  }
  val timeColor = when {
    selected -> SalonTheme.colors.onActionDark
    slot.state == SlotState.PENDING -> SalonTheme.colors.pendingSlotText
    else -> MaterialTheme.colorScheme.onSurface
  }
  val statusText = when {
    selected -> "Selected · Free"
    slot.state == SlotState.FREE -> "Free"
    slot.state == SlotState.PENDING -> "Pending · ${slot.firstName ?: "Guest"}"
    slot.state == SlotState.BOOKED -> "Booked · ${slot.firstName ?: "Guest"}"
    slot.state == SlotState.BLOCKED -> slot.reason ?: "Blocked"
    else -> "Past"
  }
  val statusColor = when {
    selected -> SalonTheme.colors.accent
    slot.state == SlotState.FREE -> SalonTheme.colors.freeSlotText
    slot.state == SlotState.PENDING -> SalonTheme.colors.pendingSlotText
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = bg,
    border = border,
    modifier = modifier
      .clickable(enabled = slot.state == SlotState.FREE, onClick = onClick)
      .testTag("slot_tile_${slot.time24}"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(slot.displayLabel, style = MaterialTheme.typography.titleMedium, color = timeColor)
      Text(
        statusText,
        style = MaterialTheme.typography.labelSmall,
        color = statusColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun PaymentMethodPill(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = if (selected) SalonTheme.colors.actionDark else SalonTheme.colors.cardSurface,
    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    modifier = modifier
      .height(52.dp)
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) SalonTheme.colors.accent else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(20.dp),
      )
      Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}
