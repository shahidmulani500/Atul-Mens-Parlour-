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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SampleCatalogData
import com.example.firebase.SalonAiStyleCard
import com.example.i18n.salonStrings
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.ui.components.CircularBlackArrowButton
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ServiceThumbnail
import com.example.ui.components.SetupRequiredBanner
import com.example.ui.components.SkeletonBlock
import com.example.ui.components.openSalonDirections
import com.example.ui.theme.SalonTheme
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.SalonUiState

@Composable
fun HomeScreen(
  state: SalonUiState,
  onSearchChange: (String) -> Unit,
  onCategorySelect: (String) -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenSlotBoard: () -> Unit,
  onOpenAuth: () -> Unit,
  onOpenSalonDetails: () -> Unit,
  onDismissUpdateBanner: () -> Unit,
  onBookService: (SalonService) -> Unit,
  onBookOffer: (SalonOffer) -> Unit,
  onBookWithHairstyle: (serviceId: String, hairstyleName: String, notes: String) -> Unit = { _, _, _ -> },
  onSaveFavoriteToCloud: ((faceShape: String, hairstyleName: String, serviceId: String?, notes: String) -> Unit)? = null,
  focusAdvisorSignal: Int = 0,
  modifier: Modifier = Modifier,
) {
  val t = salonStrings()
  val listState = rememberLazyListState()
  val categories = remember { listOf("All") + SampleCatalogData.serviceCategories }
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
      matches.filter { it.isPopular }.ifEmpty { matches.take(5) }
    } else {
      matches
    }
  }

  val activeOffer = remember(state.offers) {
    state.offers.firstOrNull { it.isActive }
  }

  val displayFirstName = state.profile?.firstName?.takeIf { it.isNotBlank() } ?: t["guest"]

  val context = LocalContext.current
  val cityLabel = remember(state.shopSettings.address) {
    state.shopSettings.address.split(",").take(2).joinToString(",").trim().ifBlank { "Daund, Pune" }
  }

  val todayHoursLabel = remember(state.workingHours, t.language) {
    val dow = SalonTimeAndValidation.dayOfWeekIndex(SalonTimeAndValidation.todayIsoDate())
    val today = state.workingHours.firstOrNull { it.dayOfWeek == dow }
    if (today == null || !today.isOpen) t["closed_today"]
    else t["open_until", SalonTimeAndValidation.formatTime12(today.closeTime)]
  }

  LaunchedEffect(focusAdvisorSignal) {
    if (focusAdvisorSignal > 0) {
      val idx = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "atul_advisor_card" }?.index
        ?: run {
          // Locate item index dynamically via known header count before atul_advisor_card
          2 + (if (!state.isLocalMode && !state.isSupabaseConfigured) 1 else 0) +
            (if (state.isUpdateAvailable) 1 else 0) +
            (if (activeOffer != null || state.isBootstrapping) 1 else 0)
        }
      listState.animateScrollToItem(idx)
    }
  }

  LazyColumn(
    state = listState,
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
            text = t["hello_guest", displayFirstName],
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
                contentDescription = t["notifications"],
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

    if (state.isUpdateAvailable) {
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = SalonTheme.colors.accent.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, SalonTheme.colors.accent.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth().testTag("home_update_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                t["update_available_banner", state.shopSettings.latestAppVersion],
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            IconButton(onClick = onDismissUpdateBanner, modifier = Modifier.testTag("dismiss_update_banner")) {
              Icon(Icons.Filled.Close, contentDescription = t["close"])
            }
          }
        }
      }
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
          label = {
            Text(
              t["search_hint"],
              style = MaterialTheme.typography.bodyMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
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

    // 3. Active Offer Banner (when created by Admin)
    if (activeOffer != null) {
      item {
        OfferHeroCard(offer = activeOffer, onClaim = { onBookOffer(activeOffer) })
      }
    } else if (state.isBootstrapping) {
      item { SkeletonBlock(height = 112.dp) }
    }

    // 3b. Atul Advisor (Firebase AI Logic / Gemini)
    item(key = "atul_advisor_card") {
      SalonAiStyleCard(
        services = state.services,
        languageLabel = state.language.nativeLabel,
        focusSignal = focusAdvisorSignal,
        onBookWithHairstyle = onBookWithHairstyle,
        onSaveFavoriteToCloud = onSaveFavoriteToCloud,
      )
    }

    // 4. Exact 7 Categories horizontal pills
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = t["categories"],
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = t["services_count", totalActiveCount],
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
                  text = t.category(cat),
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) SalonTheme.colors.onActionDark else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    // 5. Popular Services / Menu Header
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = when {
            state.selectedCategory == "All" && state.searchQuery.isBlank() && !showFullMenu -> t["popular_services"]
            state.selectedCategory == "All" && state.searchQuery.isBlank() -> t["full_menu_count", totalActiveCount]
            else -> "${t.category(state.selectedCategory)} (${filteredServices.size})"
          },
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (state.selectedCategory == "All" && state.searchQuery.isBlank() && totalActiveCount > 5) {
            Text(
              text = if (showFullMenu) t["show_popular"] else t["full_menu_count", totalActiveCount],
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
            text = t["live_slots"],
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
          title = t["no_matching_services"],
          subtitle = t["try_another_filter"],
          icon = Icons.Outlined.ContentCut,
          actionLabel = t["reset_filter"],
          onAction = {
            onSearchChange("")
            onCategorySelect("All")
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

    // 6. Visit Us / Salon Location Card (tap card -> About Salon details; separate Get Directions button)
    item {
      val approvedReviews = state.approvedReviews
      SalonLocationCard(
        shopName = state.shopSettings.shopName,
        ownerName = state.shopSettings.ownerName,
        ownerMobile = state.shopSettings.ownerMobile,
        address = state.shopSettings.address,
        ratingSummary = if (approvedReviews.isEmpty()) t["no_reviews_yet"] else t["rating_summary_count", "%.1f".format(state.averageRating), approvedReviews.size],
        onOpenDetails = onOpenSalonDetails,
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
  ratingSummary: String,
  onOpenDetails: () -> Unit,
  onGetDirections: () -> Unit,
) {
  val t = salonStrings()
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpenDetails)
      .testTag("home_location_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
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
            text = t["visit_shop", shopName],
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
          Text(
            text = ratingSummary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(50),
          color = SalonTheme.colors.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onOpenDetails)
            .testTag("home_salon_details_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = t["salon_details"],
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(50),
          color = SalonTheme.colors.actionDark,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onGetDirections)
            .testTag("home_directions_button"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.LocationOn,
              contentDescription = null,
              tint = SalonTheme.colors.onActionDark,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = t["get_directions"],
              style = MaterialTheme.typography.labelMedium,
              color = SalonTheme.colors.onActionDark,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OfferHeroCard(offer: SalonOffer, onClaim: () -> Unit) {
  val t = salonStrings()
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
            text = "${offer.code.ifBlank { "${offer.discountPercent}%" }}",
            style = MaterialTheme.typography.labelSmall,
            color = SalonTheme.colors.onAccent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = t.offerTitle(offer),
          style = MaterialTheme.typography.headlineSmall,
          color = SalonTheme.colors.onAccent,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = offer.subtitle.ifBlank {
            "${SalonTimeAndValidation.friendlyDate(offer.validFrom)} – ${SalonTimeAndValidation.friendlyDate(offer.validTo)}"
          },
          style = MaterialTheme.typography.bodySmall,
          color = SalonTheme.colors.onAccent.copy(alpha = 0.88f),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      CircularBlackArrowButton(
        onClick = onClaim,
        contentDescription = t["book_now"],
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
  val t = salonStrings()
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
      ServiceThumbnail(
        photoUrl = service.photoUrl,
        imageKey = service.imageKey,
        contentDescription = service.name,
        modifier = Modifier
          .size(80.dp)
          .clip(RoundedCornerShape(16.dp)),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val localizedName = t.serviceName(service)
        val localizedDesc = t.serviceDescription(service).ifBlank { t.category(service.category) }
        Text(
          text = localizedName,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${t["mins_short", service.durationMinutes]} · $localizedDesc",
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
        contentDescription = t["book_now"],
        visualSize = 44.dp,
        testTag = "book_service_${service.id}",
      )
    }
  }
}
