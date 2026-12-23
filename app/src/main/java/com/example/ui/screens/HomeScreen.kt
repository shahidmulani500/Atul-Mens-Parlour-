package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.ui.components.CircularBlackArrowButton
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SetupRequiredBanner
import com.example.ui.components.SkeletonBlock
import com.example.ui.components.openSalonDirections
import com.example.ui.components.serviceDrawableRes
import com.example.ui.theme.SalonTheme
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

/**
 * Matches attached screen__2__51324654.png & code__1__12e15f71.html:
 * - Warm #FFF8F5 header: "Atul Saloon · Open until 9:00 PM" + bold "Hello, <Name>" + circular bell
 * - Full-width pill search bar
 * - Vibrant #EE8E2E offer card with white pill tag, dark #2E1500 title & black circular arrow
 * - Horizontal pill Categories (active = solid #18181B black pill, inactive = white bordered pill)
 * - Popular Services rounded-xl (20.dp) cards with 80.dp rounded-lg (16.dp) photo, title, duration,
 *   #8F4E00 Mulish ₹ price, and black circular arrow button
 */
@Composable
fun HomeScreen(
  state: SalonUiState,
  onSearchChange: (String) -> Unit,
  onCategorySelect: (String) -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenSlotBoard: () -> Unit,
  onOpenAuth: () -> Unit,
  onBookService: (SalonService) -> Unit,
  onBookOffer: (SalonOffer) -> Unit,
  modifier: Modifier = Modifier,
) {
  val categories = remember {
    listOf("All", "Haircut", "Beard", "Facial", "Massage", "Hair Spa", "Hair Colour", "Package")
  }
  var showFullMenu by remember { mutableStateOf(false) }

  val totalActiveCount = remember(state.services) {
    state.services.count { it.isActive }
  }

  val filteredServices = remember(state.services, state.searchQuery, state.selectedCategory, showFullMenu) {
    val q = state.searchQuery.trim().lowercase()
    val matches = state.services.filter { svc ->
      val catMatch = state.selectedCategory == "All" || svc.category.equals(state.selectedCategory, ignoreCase = true)
      val qMatch = q.isBlank() || svc.name.lowercase().contains(q) ||
        svc.description.lowercase().contains(q) || svc.category.lowercase().contains(q)
      svc.isActive && catMatch && qMatch
    }
    if (state.selectedCategory == "All" && q.isBlank() && !showFullMenu) {
      matches.filter { it.isPopular }.ifEmpty { matches.take(4) }
    } else {
      matches
    }
  }

  val activeOffer = remember(state.offers) {
    state.offers.firstOrNull { it.isActive }
  }

  val displayFirstName = state.profile?.firstName?.takeIf { it.isNotBlank() } ?: "Guest"

  val context = LocalContext.current
  val cityLabel = remember(state.shopSettings.address) {
    state.shopSettings.address.split(",").take(2).joinToString(",").trim().ifBlank { "Daund, Pune" }
  }

  val todayHoursLabel = remember(state.workingHours) {
    val dow = SalonTimeAndValidation.dayOfWeekIndex(SalonTimeAndValidation.todayIsoDate())
    val today = state.workingHours.firstOrNull { it.dayOfWeek == dow }
    if (today == null || !today.isOpen) "Closed today"
    else "Open until ${SalonTimeAndValidation.formatTime12(today.closeTime)}"
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    // 1. Greeting Header
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .clickable { if (state.session == null) onOpenAuth() }
            .padding(end = 8.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = "${state.shopSettings.shopName} · $cityLabel · $todayHoursLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "Hello, $displayFirstName",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Surface(
          shape = CircleShape,
          color = SalonTheme.colors.cardSurface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
          Box(contentAlignment = Alignment.TopEnd) {
            IconButton(
              onClick = onOpenNotifications,
              modifier = Modifier.testTag("home_notifications_button"),
            ) {
              Icon(
                imageVector = if (state.unreadNotificationsCount > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                contentDescription = "Notifications",
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
            if (state.unreadNotificationsCount > 0) {
              Box(
                modifier = Modifier
                  .padding(top = 10.dp, end = 10.dp)
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(SalonTheme.colors.accent)
              )
            }
          }
        }
      }
    }

    if (!state.isLocalMode && !state.isSupabaseConfigured) {
      item { SetupRequiredBanner() }
    }

    // 2. Pill Search Bar
    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = SalonTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
      ) {
        TextField(
          value = state.searchQuery,
          onValueChange = onSearchChange,
          placeholder = {
            Text(
              "Search haircut, beard trim, facial...",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          trailingIcon = {
            if (state.searchQuery.isNotBlank()) {
              IconButton(onClick = { onSearchChange("") }) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search")
              }
            }
          },
          singleLine = true,
          colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("home_search_input"),
        )
      }
    }

    // 3. Active Offer Card (matches solid #EE8E2E rounded-2xl card!)
    if (activeOffer != null) {
      item {
        OfferHeroCard(offer = activeOffer, onClaim = { onBookOffer(activeOffer) })
      }
    } else if (state.isBootstrapping) {
      item { SkeletonBlock(height = 112.dp) }
    }

    // 4. Categories horizontal pills (active = dark #18181B pill!)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Categories",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "$totalActiveCount services",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(categories, key = { it }) { cat ->
            val selected = state.selectedCategory.equals(cat, ignoreCase = true)
            Surface(
              shape = RoundedCornerShape(50),
              color = if (selected) SalonTheme.colors.actionDark else SalonTheme.colors.cardSurface,
              border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
              modifier = Modifier
                .height(40.dp)
                .clickable { onCategorySelect(cat) }
                .testTag("category_${cat.lowercase().replace(" ", "_")}"),
            ) {
              Box(
                modifier = Modifier.padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = cat,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    // 5. Popular Services Header
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = when {
            state.selectedCategory == "All" && state.searchQuery.isBlank() && !showFullMenu -> "Popular Services"
            state.selectedCategory == "All" && state.searchQuery.isBlank() -> "Full Menu ($totalActiveCount)"
            else -> "${state.selectedCategory} (${filteredServices.size})"
          },
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (state.selectedCategory == "All" && state.searchQuery.isBlank() && totalActiveCount > 4) {
            Text(
              text = if (showFullMenu) "Show Popular" else "Full Menu ($totalActiveCount)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { showFullMenu = !showFullMenu }
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("home_full_menu_toggle"),
            )
          }
          Text(
            text = "Live Slots",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onOpenSlotBoard)
              .padding(horizontal = 6.dp, vertical = 4.dp)
              .testTag("home_live_slots_link"),
          )
        }
      }
    }

    if (state.isBootstrapping) {
      items(3) { SkeletonBlock(height = 104.dp) }
    } else if (filteredServices.isEmpty()) {
      item {
        EmptyStateCard(
          title = if (!state.isLocalMode && !state.isSupabaseConfigured) "Services load from Supabase" else "No matching services",
          subtitle = if (!state.isLocalMode && !state.isSupabaseConfigured) {
            "Run supabase/schema.sql to load Atul Saloon's live service menu and special offers."
          } else {
            "Try another category or clear your search filter."
          },
          icon = Icons.Outlined.ContentCut,
          actionLabel = if (!state.isLocalMode && !state.isSupabaseConfigured) "Open Book & Slots" else "Reset Filter",
          onAction = {
            if (!state.isLocalMode && !state.isSupabaseConfigured) onOpenSlotBoard()
            else {
              onSearchChange("")
              onCategorySelect("All")
            }
          },
        )
      }
    } else {
      items(filteredServices, key = { it.id }) { service ->
        ServiceCard(
          service = service,
          onClick = { onBookService(service) },
        )
      }
    }

    // 6. Visit Us / Salon Location Card
    item {
      SalonLocationCard(
        shopName = state.shopSettings.shopName,
        ownerName = state.shopSettings.ownerName,
        ownerMobile = state.shopSettings.ownerMobile,
        address = state.shopSettings.address,
        onGetDirections = {
          openSalonDirections(context, state.shopSettings.shopName, state.shopSettings.address)
        },
      )
    }
  }
}

@Composable
private fun SalonLocationCard(
  shopName: String,
  ownerName: String,
  ownerMobile: String,
  address: String,
  onGetDirections: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onGetDirections)
      .testTag("home_location_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(SalonTheme.colors.surfaceContainerLow),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.LocationOn,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Visit $shopName",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = address,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "$ownerName · $ownerMobile",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      CircularBlackArrowButton(
        onClick = onGetDirections,
        contentDescription = "Open directions to $shopName",
        visualSize = 44.dp,
        testTag = "home_directions_button",
      )
    }
  }
}

@Composable
private fun OfferHeroCard(offer: SalonOffer, onClaim: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(28.dp),
    color = SalonTheme.colors.accent,
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClaim)
      .testTag("home_offer_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
          shape = RoundedCornerShape(50),
          color = Color.White,
        ) {
          Text(
            text = "OFFER · ${offer.code.ifBlank { "${offer.discountPercent}% OFF" }}",
            style = MaterialTheme.typography.labelSmall,
            color = SalonTheme.colors.onAccent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = offer.title,
          style = MaterialTheme.typography.headlineSmall,
          color = SalonTheme.colors.onAccent,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = offer.subtitle.ifBlank {
            "Valid ${SalonTimeAndValidation.friendlyDate(offer.validFrom)} – ${SalonTimeAndValidation.friendlyDate(offer.validTo)}"
          },
          style = MaterialTheme.typography.bodySmall,
          color = SalonTheme.colors.onAccent.copy(alpha = 0.88f),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      CircularBlackArrowButton(
        onClick = onClaim,
        contentDescription = "Book ${offer.title}",
        visualSize = 44.dp,
        testTag = "offer_claim_arrow",
      )
    }
  }
}

@Composable
fun ServiceCard(
  service: SalonService,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag("service_card_${service.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(id = serviceDrawableRes(service.imageKey)),
        contentDescription = service.name,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .size(80.dp)
          .clip(RoundedCornerShape(16.dp)),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = service.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${service.durationMinutes} mins · ${service.description.ifBlank { service.category }}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = SalonTimeAndValidation.formatInr(service.priceInr),
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      CircularBlackArrowButton(
        onClick = onClick,
        contentDescription = "Book ${service.name}",
        visualSize = 44.dp,
        testTag = "book_service_${service.id}",
      )
    }
  }
}
