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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.EmptyStateCard
import com.example.viewmodel.SalonUiState

@Composable
fun NotificationsScreen(
  state: SalonUiState,
  onMarkRead: (String) -> Unit,
  onMarkAllRead: () -> Unit,
  onOpenAuth: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("notifications_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
          Spacer(modifier = Modifier.width(4.dp))
          Column {
            Text("Notifications", style = MaterialTheme.typography.headlineSmall)
            Text(
              text = if (state.isRealtimeConnected) "Live updates active" else "Connect Supabase for realtime",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (state.unreadNotificationsCount > 0) {
          TextButton(onClick = onMarkAllRead, modifier = Modifier.testTag("mark_all_read_button")) {
            Text("Mark all read")
          }
        }
      }
    }

    if (state.session == null) {
      item {
        EmptyStateCard(
          title = "Sign in for booking alerts",
          subtitle = "Get instant updates when Atul Saloon accepts, rejects, or reschedules your booking.",
          icon = Icons.Outlined.Notifications,
          actionLabel = "Log In",
          onAction = onOpenAuth,
        )
      }
    } else if (state.notifications.isEmpty()) {
      item {
        EmptyStateCard(
          title = "No notifications yet",
          subtitle = "Realtime booking confirmations and updates will appear here automatically.",
          icon = Icons.Outlined.Notifications,
        )
      }
    } else {
      items(state.notifications, key = { it.id }) { notif ->
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = if (!notif.isRead) com.example.ui.theme.SalonTheme.colors.surfaceContainerLow
          else com.example.ui.theme.SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { if (!notif.isRead) onMarkRead(notif.id) },
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = if (!notif.isRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = notif.title,
                  style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (!notif.isRead) FontWeight.Bold else FontWeight.SemiBold
                  ),
                )
                if (!notif.isRead) {
                  Box(
                    modifier = Modifier
                      .size(8.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primary)
                  )
                }
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = notif.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
