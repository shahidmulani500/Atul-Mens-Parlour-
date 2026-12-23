package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.LocalNotificationHelper
import com.example.ui.components.SalonBottomBar
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookingScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyBookingsScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SlotBoardScreen
import com.example.ui.theme.AtulSalonTheme
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedBg
import com.example.ui.theme.StatusBookedText
import com.example.viewmodel.AppScreen
import com.example.viewmodel.SalonViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    LocalNotificationHelper.ensureChannel(this)
    setContent {
      AtulSalonApp()
    }
  }
}

@Composable
fun AtulSalonApp(vm: SalonViewModel = viewModel()) {
  val state by vm.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = { /* gracefully respects user choice */ },
  )

  LaunchedEffect(state.session, state.notificationsEnabled) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      state.session != null &&
      state.notificationsEnabled &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  LaunchedEffect(state.snackbarMessage) {
    val msg = state.snackbarMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    vm.clearSnackbar()
  }

  val showMainNav = state.currentScreen in listOf(
    AppScreen.HOME,
    AppScreen.SLOT_BOARD,
    AppScreen.BOOKING,
    AppScreen.MY_BOOKINGS,
    AppScreen.PROFILE,
  )

  AtulSalonTheme(themeMode = state.themeMode, accentHex = state.accentHex) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useRail = maxWidth >= 840.dp

      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
          SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.padding(bottom = if (showMainNav && !useRail) 88.dp else 12.dp),
          )
        },
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .statusBarsPadding(),
        ) {
          if (showMainNav && useRail) {
            NavigationRail(
              containerColor = MaterialTheme.colorScheme.surface,
              header = {
                FloatingActionButton(
                  onClick = { vm.startBooking() },
                  containerColor = SalonTheme.colors.actionDark,
                  contentColor = SalonTheme.colors.onActionDark,
                ) {
                  Icon(Icons.Filled.Add, contentDescription = "Book appointment")
                }
              },
              modifier = Modifier.fillMaxHeight(),
            ) {
              NavigationRailItem(
                selected = state.currentScreen == AppScreen.HOME,
                onClick = { vm.navigateTo(AppScreen.HOME) },
                icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                label = { Text("Home") },
              )
              NavigationRailItem(
                selected = state.currentScreen == AppScreen.SLOT_BOARD,
                onClick = { vm.navigateTo(AppScreen.SLOT_BOARD) },
                icon = { Icon(Icons.Filled.GridView, contentDescription = "Slots") },
                label = { Text("Slots") },
              )
              NavigationRailItem(
                selected = state.currentScreen == AppScreen.MY_BOOKINGS,
                onClick = { vm.navigateTo(AppScreen.MY_BOOKINGS) },
                icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = "Bookings") },
                label = { Text("Bookings") },
              )
              NavigationRailItem(
                selected = state.currentScreen == AppScreen.PROFILE,
                onClick = { vm.navigateTo(AppScreen.PROFILE) },
                icon = { Icon(Icons.Filled.Person, contentDescription = "Profile") },
                label = { Text("Profile") },
              )
            }
          }

          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter,
          ) {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            ) {
              // Dismissible inline error banner
              if (state.errorMessage != null) {
                Surface(
                  color = StatusBookedBg,
                  shape = RoundedCornerShape(16.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                  Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = state.errorMessage.orEmpty(),
                      style = MaterialTheme.typography.bodySmall,
                      color = StatusBookedText,
                      modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { vm.clearError() }) {
                      Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = StatusBookedText)
                    }
                  }
                }
              }

              AnimatedContent(
                targetState = state.currentScreen,
                transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(100)) },
                label = "screen_transition",
                modifier = Modifier.weight(1f),
              ) { screen ->
                when (screen) {
                  AppScreen.HOME -> HomeScreen(
                    state = state,
                    onSearchChange = vm::updateSearchQuery,
                    onCategorySelect = vm::selectCategory,
                    onOpenNotifications = { vm.navigateTo(AppScreen.NOTIFICATIONS) },
                    onOpenSlotBoard = { vm.navigateTo(AppScreen.SLOT_BOARD) },
                    onOpenAuth = { vm.navigateTo(AppScreen.AUTH) },
                    onBookService = { svc -> vm.startBooking(serviceId = svc.id) },
                    onBookOffer = { offer -> vm.startBooking(serviceId = offer.serviceId, offerId = offer.id) },
                  )

                  AppScreen.SLOT_BOARD -> SlotBoardScreen(
                    state = state,
                    onSelectDate = vm::selectDate,
                    onRefresh = { vm.refreshAllData() },
                    onTapFreeSlot = { d, t -> vm.startBooking(date = d, slotTime = t) },
                  )

                  AppScreen.BOOKING -> BookingScreen(
                    state = state,
                    onSelectDate = vm::selectDate,
                    onConfirmBooking = vm::createBooking,
                    onUpiCopied = { vm.showMessage("UPI ID copied: ${state.shopSettings.upiId}") },
                    onBack = { vm.navigateBack() },
                  )

                  AppScreen.MY_BOOKINGS -> MyBookingsScreen(
                    state = state,
                    onOpenAuth = { vm.navigateTo(AppScreen.AUTH) },
                    onBookNow = { vm.startBooking() },
                    onCancelBooking = vm::cancelBooking,
                    onRequestReschedule = vm::requestReschedule,
                  )

                  AppScreen.PROFILE -> ProfileScreen(
                    state = state,
                    onOpenAuth = { vm.navigateTo(AppScreen.AUTH) },
                    onOpenSettings = { vm.navigateTo(AppScreen.SETTINGS) },
                    onOpenNotifications = { vm.navigateTo(AppScreen.NOTIFICATIONS) },
                    onOpenAdmin = { vm.navigateTo(AppScreen.ADMIN) },
                    onSignOut = vm::signOut,
                    onUpiCopied = { vm.showMessage("UPI ID copied: ${state.shopSettings.upiId}") },
                  )

                  AppScreen.NOTIFICATIONS -> NotificationsScreen(
                    state = state,
                    onMarkRead = vm::markNotificationRead,
                    onMarkAllRead = vm::markAllNotificationsRead,
                    onOpenAuth = { vm.navigateTo(AppScreen.AUTH) },
                    onBack = { vm.navigateBack() },
                  )

                  AppScreen.SETTINGS -> SettingsScreen(
                    state = state,
                    onThemeChange = vm::setThemeMode,
                    onAccentChange = vm::setAccentColor,
                    onNotificationsToggle = vm::setNotificationsEnabled,
                    onUpdateProfile = vm::updateProfile,
                    onChangePassword = vm::changePassword,
                    onDeleteAccount = vm::deleteAccount,
                    onBack = { vm.navigateBack() },
                  )

                  AppScreen.AUTH -> AuthScreen(
                    state = state,
                    onSignIn = vm::signIn,
                    onSignUp = vm::signUp,
                    onForgotPassword = vm::sendForgotPassword,
                    onBack = { vm.navigateBack() },
                  )

                  AppScreen.ADMIN -> AdminPanelScreen(
                    state = state,
                    onRefresh = { vm.refreshAllData() },
                    onUpdateBooking = vm::adminUpdateBooking,
                    onVerifyPayment = vm::adminVerifyPayment,
                    onAddWalkIn = vm::adminAddWalkIn,
                    onSaveService = vm::adminSaveService,
                    onDeleteService = vm::adminDeleteService,
                    onSaveOffer = vm::adminSaveOffer,
                    onSaveShopSettings = vm::adminSaveShopSettings,
                    onSaveWorkingHour = vm::adminSaveWorkingHour,
                    onAddBlock = vm::adminAddBlock,
                    onDeleteBlock = vm::adminDeleteBlock,
                    onBack = { vm.navigateBack() },
                  )
                }
              }
            }

            if (showMainNav && !useRail) {
              SalonBottomBar(
                currentScreen = state.currentScreen,
                onSelect = vm::navigateTo,
                onQuickBook = { vm.startBooking() },
                modifier = Modifier.align(Alignment.BottomCenter),
              )
            }
          }
        }
      }
    }
  }
}
