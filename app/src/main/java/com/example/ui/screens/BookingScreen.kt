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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.salonStrings
import com.example.model.ComputedSlot
import com.example.model.SlotState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.SetupRequiredBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.UpiQrPaymentCard
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedBg
import com.example.ui.theme.StatusBookedText
import com.example.ui.theme.StatusFreeBg
import com.example.ui.theme.StatusFreeText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.WarningColor
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

@Composable
fun BookingScreen(
  state: SalonUiState,
  onSelectDate: (String) -> Unit,
  onConfirmBooking: (
    serviceIds: List<String>,
    stylistId: String?,
    stylistName: String,
    date: String,
    startTime: String,
    paymentMethod: String,
    utrReference: String?,
    note: String?,
    offerId: String?,
    selectedHairstyle: String?,
    hairstyleNotes: String?,
    onSuccess: () -> Unit,
  ) -> Unit,
  onClearPreselectedHairstyle: () -> Unit = {},
  onUpiCopied: () -> Unit,
  onClearBookingError: () -> Unit = {},
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  val t = salonStrings()
  val haptics = LocalHapticFeedback.current
  val dates = remember { SalonTimeAndValidation.upcomingDateChips(14) }
  val activeServices = remember(state.services) { state.services.filter { it.isActive } }
  val activeStylists = remember(state.stylists) { state.stylists.filter { it.isActive } }

  var selectedServiceIds by remember(state.preselectedServiceIds, state.preselectedServiceId, activeServices) {
    val initial = when {
      state.preselectedServiceIds.isNotEmpty() -> state.preselectedServiceIds.filter { id -> activeServices.any { it.id == id } }
      state.preselectedServiceId != null -> listOfNotNull(activeServices.firstOrNull { it.id == state.preselectedServiceId }?.id)
      else -> listOfNotNull(activeServices.firstOrNull()?.id)
    }
    mutableStateOf(initial.ifEmpty { listOfNotNull(activeServices.firstOrNull()?.id) })
  }
  val selectedServices = remember(activeServices, selectedServiceIds) {
    activeServices.filter { it.id in selectedServiceIds }
  }
  val primaryService = selectedServices.firstOrNull()
  val combinedDuration = remember(selectedServices) {
    selectedServices.sumOf { it.durationMinutes }.coerceAtLeast(15)
  }
  val combinedServiceLabel = remember(selectedServices, t.language) {
    selectedServices.joinToString(" + ") { t.serviceName(it) }
  }

  var selectedStylistId by remember { mutableStateOf<String?>(null) }
  val selectedStylistName = remember(selectedStylistId, activeStylists, t.language) {
    activeStylists.firstOrNull { it.id == selectedStylistId }?.name ?: t["any_stylist"]
  }

  val activeOffer = remember(state.preselectedOfferId, state.offers, selectedServiceIds, state.selectedDate) {
    state.offers.firstOrNull { offer ->
      offer.isActive &&
        (state.preselectedOfferId == null || offer.id == state.preselectedOfferId) &&
        (offer.serviceId == null || offer.serviceId in selectedServiceIds) &&
        state.selectedDate >= offer.validFrom && state.selectedDate <= offer.validTo
    }
  }
  var applyOffer by remember(activeOffer?.id, selectedServiceIds) {
    mutableStateOf(activeOffer != null)
  }

  val daySlots = remember(
    state.selectedDate,
    combinedDuration,
    state.shopSettings.slotIntervalMinutes,
    state.shopSettings.lunchBreakEnabled,
    state.shopSettings.lunchBreakStart,
    state.shopSettings.lunchBreakEnd,
    state.workingHours,
    state.blockedSlots,
    state.slotBoard,
  ) {
    SalonTimeAndValidation.computeDaySlots(
      isoDate = state.selectedDate,
      serviceDurationMinutes = combinedDuration,
      intervalMinutes = state.shopSettings.slotIntervalMinutes,
      workingHours = state.workingHours,
      blockedSlots = state.blockedSlots,
      slotBoardEntries = state.slotBoard,
      includePastSlots = false,
      lunchBreakEnabled = state.shopSettings.lunchBreakEnabled,
      lunchBreakStart = state.shopSettings.lunchBreakStart,
      lunchBreakEnd = state.shopSettings.lunchBreakEnd,
    )
  }
  val slotRows = remember(daySlots) { daySlots.chunked(2) }

  var selectedSlotTime by remember(state.preselectedSlotTime, state.selectedDate, selectedServiceIds) {
    mutableStateOf(state.preselectedSlotTime)
  }
  LaunchedEffect(daySlots) {
    if (selectedSlotTime != null && daySlots.none { it.time24 == selectedSlotTime && it.state == SlotState.FREE }) {
      selectedSlotTime = null
    }
  }

  var paymentMethod by remember(state.shopSettings.upiEnabled, state.shopSettings.cashEnabled) {
    mutableStateOf(
      when {
        state.shopSettings.upiEnabled -> "upi"
        state.shopSettings.cashEnabled -> "cash"
        else -> "cash"
      }
    )
  }
  var utrReference by remember { mutableStateOf("") }
  var customerNote by remember { mutableStateOf("") }

  val basePrice = selectedServices.sumOf { it.priceInr }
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
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            t["live_availability"],
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            t["book_slot_board"],
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Surface(
            shape = RoundedCornerShape(50),
            color = SalonTheme.colors.cardSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
          ) {
            Text(
              t["mins_short", combinedDuration],
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
          if (state.session != null && state.pendingBookingsCount > 0) {
            Surface(
              shape = RoundedCornerShape(50),
              color = StatusPendingBg,
              modifier = Modifier.testTag("pending_limit_counter"),
            ) {
              Text(
                t["pending_requests_counter", state.pendingBookingsCount],
                style = MaterialTheme.typography.labelSmall,
                color = StatusPendingText,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }
      }
    }

    if (!state.isLocalMode && !state.isSupabaseConfigured) {
      item { SetupRequiredBanner() }
    }

    if (!state.preselectedHairstyle.isNullOrBlank()) {
      item {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = SalonTheme.colors.accent.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, SalonTheme.colors.accent.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth().testTag("booking_ai_hairstyle_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SalonTheme.colors.accent)
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  "${t["ai_selected_style_badge"]}: ${state.preselectedHairstyle}",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                if (!state.preselectedHairstyleNotes.isNullOrBlank()) {
                  Text(
                    "${t["hairstyle_notes_label"]}: ${state.preselectedHairstyleNotes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
            TextButton(onClick = onClearPreselectedHairstyle, modifier = Modifier.testTag("clear_ai_hairstyle_btn")) {
              Text(t["clear_btn"])
            }
          }
        }
      }
    }

    state.profile?.let { prof ->
      if (prof.isBlocked) {
        item {
          InlineErrorBanner(message = t["err_account_blocked"], onDismiss = {})
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selectedServices.isNotEmpty()) {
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
                  "${t["selected_service"]} (${selectedServices.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(combinedServiceLabel, style = MaterialTheme.typography.titleMedium)
                Text(
                  "${t["mins_short", combinedDuration]} · $selectedStylistName",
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
            title = t["no_matching_services"],
            subtitle = "Connect Supabase and run supabase/schema.sql to load Atul Salon services.",
            icon = Icons.Outlined.ContentCut,
          )
        }

        if (activeServices.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(activeServices, key = { it.id }) { svc ->
              val selected = svc.id in selectedServiceIds
              Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) SalonTheme.colors.actionDark else SalonTheme.colors.cardSurface,
                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                  .height(48.dp)
                  .clip(RoundedCornerShape(50))
                  .clickable {
                    selectedServiceIds = if (selected) {
                      if (selectedServiceIds.size > 1) selectedServiceIds - svc.id else selectedServiceIds
                    } else {
                      selectedServiceIds + svc.id
                    }
                  }
                  .testTag("book_select_service_${svc.id}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  if (selected) {
                    Icon(
                      Icons.Filled.Check,
                      contentDescription = null,
                      tint = SalonTheme.colors.onActionDark,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                  Text(
                    "${t.serviceName(svc)} · ${SalonTimeAndValidation.formatInr(svc.priceInr)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }

        // Stylist selector ("Any Stylist" + active stylists)
        if (activeStylists.isNotEmpty()) {
          Spacer(Modifier.height(4.dp))
          Text(t["all_stylists_label"], style = MaterialTheme.typography.titleMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "any_stylist") {
              val selected = selectedStylistId == null
              Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) SalonTheme.colors.actionDark else SalonTheme.colors.cardSurface,
                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                  .height(48.dp)
                  .clip(RoundedCornerShape(50))
                  .clickable { selectedStylistId = null }
                  .testTag("stylist_any"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    Icons.Filled.Person,
                    contentDescription = null,
                    tint = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    t["any_stylist"],
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
            items(activeStylists, key = { it.id }) { st ->
              val selected = selectedStylistId == st.id
              Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) SalonTheme.colors.actionDark else SalonTheme.colors.cardSurface,
                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                  .height(48.dp)
                  .clip(RoundedCornerShape(50))
                  .clickable { selectedStylistId = st.id }
                  .testTag("stylist_${st.id}"),
              ) {
                Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                  Text(
                    st.name,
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

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t["select_date"], style = MaterialTheme.typography.titleLarge)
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

    item(key = "slot_board_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(t["slot_board"], style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          LegendBadge(t["free"], StatusFreeBg, StatusFreeText)
          LegendBadge(t["pending"], StatusPendingBg, StatusPendingText)
        }
      }
    }

    if (state.shopSettings.lunchBreakEnabled) {
      item(key = "lunch_break_banner") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = StatusPendingBg,
          border = BorderStroke(1.dp, StatusPendingText.copy(alpha = 0.28f)),
          modifier = Modifier.fillMaxWidth().testTag("lunch_break_banner"),
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
              state.shopSettings.lunchBreakLabel.ifBlank {
                SalonTimeAndValidation.lunchBreakBannerLabel(
                  state.shopSettings.lunchBreakStart,
                  state.shopSettings.lunchBreakEnd,
                )
              },
              style = MaterialTheme.typography.labelLarge,
              color = StatusPendingText,
            )
            Text(
              "Appointments cannot be booked during this daily rest window.",
              style = MaterialTheme.typography.bodySmall,
              color = StatusPendingText.copy(alpha = 0.9f),
            )
          }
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
            t["no_open_slots", SalonTimeAndValidation.friendlyDate(state.selectedDate)],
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
        t["safe_view_note"],
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (activeOffer != null && selectedServices.isNotEmpty()) {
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
              Text(t.offerTitle(activeOffer), style = MaterialTheme.typography.titleSmall)
              Text(
                "${activeOffer.code} · ${activeOffer.discountPercent}% (-${SalonTimeAndValidation.formatInr(if (applyOffer) discountInr else (basePrice * activeOffer.discountPercent) / 100)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              if (applyOffer) t["applied_label"] else t["apply_code_btn"],
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t["payment_method"], style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          if (state.shopSettings.cashEnabled) {
            PaymentMethodPill(
              label = t["cash_at_shop"],
              icon = Icons.Filled.Payments,
              selected = paymentMethod == "cash",
              onClick = { paymentMethod = "cash" },
              testTag = "payment_cash",
              modifier = Modifier.weight(1f),
            )
          }
          if (state.shopSettings.upiEnabled) {
            PaymentMethodPill(
              label = t["pay_by_upi"],
              icon = Icons.Filled.QrCode2,
              selected = paymentMethod == "upi",
              onClick = { paymentMethod = "upi" },
              testTag = "payment_upi",
              modifier = Modifier.weight(1f),
            )
          }
        }
        if (state.shopSettings.paymentInstructions.isNotBlank()) {
          Text(
            state.shopSettings.paymentInstructions,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (paymentMethod == "upi") {
          UpiQrPaymentCard(
            upiId = state.shopSettings.upiId,
            payeeName = state.shopSettings.upiPayeeName,
            amountInr = finalPrice,
            note = "${state.shopSettings.shopName} ${primaryService?.name ?: "Booking"}",
            onCopied = onUpiCopied,
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
              value = utrReference,
              onValueChange = {
                utrReference = it.trim()
                if (state.bookingError != null) onClearBookingError()
              },
              label = { Text(t["upi_utr_label"]) },
              leadingIcon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
              supportingText = { Text(t["upi_verification_note"]) },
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
          label = { Text(t["note_hint", state.shopSettings.ownerName]) },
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

    if (state.bookingError != null) {
      item {
        InlineErrorBanner(
          message = state.bookingError,
          onDismiss = onClearBookingError,
        )
      }
    }

    item {
      Button(
        onClick = {
          if (selectedServiceIds.isEmpty()) return@Button
          val slot = selectedSlotTime ?: return@Button
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onConfirmBooking(
            selectedServiceIds,
            selectedStylistId,
            selectedStylistName,
            state.selectedDate,
            slot,
            paymentMethod,
            utrReference.takeIf { paymentMethod == "upi" },
            customerNote.takeIf { it.isNotBlank() },
            if (applyOffer) activeOffer?.id else null,
            state.preselectedHairstyle,
            state.preselectedHairstyleNotes,
          ) {
            utrReference = ""
            customerNote = ""
          }
        },
        enabled = !state.isBusy && selectedServiceIds.isNotEmpty() && selectedSlotTime != null,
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
              t["request_slot_cta", selectedSlotLabel, SalonTimeAndValidation.formatInr(finalPrice)]
            } else {
              t["select_free_slot_cta"]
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
  val t = salonStrings()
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
    selected -> t["selected_free"]
    slot.state == SlotState.FREE -> t["free"]
    slot.state == SlotState.PENDING -> "${t["pending"]} · ${slot.firstName ?: t["guest"]}"
    slot.state == SlotState.BOOKED -> "${t["booked"]} · ${slot.firstName ?: t["guest"]}"
    slot.state == SlotState.BLOCKED -> slot.reason ?: t["blocked"]
    else -> t["past"]
  }
  val statusColor = when {
    selected -> SalonTheme.colors.onActionDark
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
        tint = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurface,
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
