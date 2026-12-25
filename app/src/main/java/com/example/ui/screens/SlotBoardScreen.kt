package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.salonStrings
import com.example.model.SlotState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SetupRequiredBanner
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
fun SlotBoardScreen(
  state: SalonUiState,
  onSelectDate: (String) -> Unit,
  onRefresh: () -> Unit,
  onTapFreeSlot: (date: String, time24: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val t = salonStrings()
  val dates = remember { SalonTimeAndValidation.upcomingDateChips(14) }
  val slots = remember(
    state.selectedDate,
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
      serviceDurationMinutes = state.shopSettings.slotIntervalMinutes.coerceAtLeast(15),
      intervalMinutes = state.shopSettings.slotIntervalMinutes.coerceAtLeast(15),
      workingHours = state.workingHours,
      blockedSlots = state.blockedSlots,
      slotBoardEntries = state.slotBoard,
      includePastSlots = false,
      lunchBreakEnabled = state.shopSettings.lunchBreakEnabled,
      lunchBreakStart = state.shopSettings.lunchBreakStart,
      lunchBreakEnd = state.shopSettings.lunchBreakEnd,
    )
  }
  val slotRows = remember(slots) { slots.chunked(2) }

  val freeCount = slots.count { it.state == SlotState.FREE }
  val pendingCount = slots.count { it.state == SlotState.PENDING }
  val bookedCount = slots.count { it.state == SlotState.BOOKED }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            "${SalonTimeAndValidation.friendlyDate(state.selectedDate)} · Asia/Kolkata",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(t["slot_board"], style = MaterialTheme.typography.headlineLarge)
        }
        Surface(
          shape = CircleShape,
          color = SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        ) {
          IconButton(onClick = onRefresh, modifier = Modifier.testTag("slot_board_refresh")) {
            Icon(Icons.Filled.Refresh, contentDescription = t["slot_board"])
          }
        }
      }
    }

    if (!state.isLocalMode && !state.isSupabaseConfigured) {
      item { SetupRequiredBanner() }
    }

    if (state.shopSettings.lunchBreakEnabled) {
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = StatusPendingBg,
          border = BorderStroke(1.dp, StatusPendingText.copy(alpha = 0.28f)),
          modifier = Modifier.fillMaxWidth().testTag("slot_board_lunch_banner"),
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
              t["no_open_slots", SalonTimeAndValidation.friendlyDate(state.selectedDate)],
              style = MaterialTheme.typography.bodySmall,
              color = StatusPendingText.copy(alpha = 0.9f),
            )
          }
        }
      }
    }

    item {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = SalonTheme.colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
          Text(
            t["safe_view_note"],
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(dates, key = { it.isoDate }) { chip ->
          val selected = chip.isoDate == state.selectedDate
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (selected) SalonTheme.colors.actionDark else SalonTheme.colors.cardSurface,
            border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
              .width(76.dp)
              .clickable { onSelectDate(chip.isoDate) }
              .testTag("slot_date_${chip.isoDate}"),
          ) {
            Column(
              modifier = Modifier.padding(vertical = 10.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                chip.topLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(2.dp))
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

    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SlotLegendPill("${t["free"]} ($freeCount)", StatusFreeBg, StatusFreeText, Modifier.weight(1f))
        SlotLegendPill("${t["pending"]} ($pendingCount)", StatusPendingBg, StatusPendingText, Modifier.weight(1f))
        SlotLegendPill("${t["booked"]} ($bookedCount)", StatusBookedBg, StatusBookedText, Modifier.weight(1f))
      }
    }

    if (slots.isEmpty()) {
      item {
        EmptyStateCard(
          title = t["no_open_slots", SalonTimeAndValidation.friendlyDate(state.selectedDate)],
          subtitle = t["try_another_filter"],
          icon = Icons.Outlined.Schedule,
        )
      }
    } else {
      items(items = slotRows, key = { it.first().time24 }) { pair ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          pair.forEach { slot ->
            val bg = when (slot.state) {
              SlotState.PENDING -> SalonTheme.colors.pendingSlotBg
              SlotState.BOOKED, SlotState.BLOCKED -> SalonTheme.colors.bookedSlotBg
              else -> SalonTheme.colors.cardSurface
            }
            val border = when (slot.state) {
              SlotState.PENDING -> BorderStroke(1.dp, WarningColor.copy(alpha = 0.35f))
              SlotState.FREE -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
              else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = bg,
              border = border,
              modifier = Modifier
                .weight(1f)
                .clickable(enabled = slot.state == SlotState.FREE) {
                  onTapFreeSlot(state.selectedDate, slot.time24)
                }
                .testTag("slot_row_${slot.time24}"),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(slot.displayLabel, style = MaterialTheme.typography.titleMedium)
                Text(
                  when (slot.state) {
                    SlotState.FREE -> t["free"]
                    SlotState.PENDING -> "${t["pending"]} · ${slot.firstName ?: t["guest"]}"
                    SlotState.BOOKED -> "${t["booked"]} · ${slot.firstName ?: t["guest"]}"
                    SlotState.BLOCKED -> slot.reason ?: t["blocked"]
                    SlotState.PAST -> t["past"]
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = when (slot.state) {
                    SlotState.FREE -> SalonTheme.colors.freeSlotText
                    SlotState.PENDING -> SalonTheme.colors.pendingSlotText
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun SlotLegendPill(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(50))
      .background(bg)
      .padding(vertical = 7.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
  }
}
