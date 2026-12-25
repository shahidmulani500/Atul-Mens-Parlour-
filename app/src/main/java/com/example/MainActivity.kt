package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.LocalNotificationHelper
import com.example.i18n.LocalSalonStrings
import com.example.i18n.SalonTranslator
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.SalonBottomBar
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookingScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyBookingsScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ResetPasswordScreen
import com.example.ui.screens.SalonDetailsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SlotBoardScreen
import com.example.ui.screens.TrustInfoScreen
import com.example.ui.theme.AtulSalonTheme
import com.example.ui.theme.SalonTheme
import com.example.firebase.configureAppCheck
import com.example.viewmodel.AppScreen
import com.example.viewmodel.SalonViewModel
import androidx.compose.runtime.mutableStateOf

class MainActivity : FragmentActivity() {
  private val pendingResetToken = mutableStateOf<Pair<String, String>?>(null)
  private val pendingResetError = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      setRecentsScreenshotEnabled(true)
    }
    requestHighRefreshRate()
    enableEdgeToEdge()
    LocalNotificationHelper.ensureChannel(this)
    extractResetDeepLink(intent)
    setContent {
      val resetPair by pendingResetToken
      val resetErr by pendingResetError
      AtulSalonApp(
        pendingResetToken = resetPair,
        pendingResetError = resetErr,
        onResetTokenConsumed = { pendingResetToken.value = null },
        onResetErrorConsumed = { pendingResetError.value = null },
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractResetDeepLink(intent)
  }

  private fun requestHighRefreshRate() {
    runCatching {
      val disp: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        display
      } else {
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay
      }
      val bestMode = disp?.supportedModes?.maxByOrNull { it.refreshRate }
      if (bestMode != null && bestMode.refreshRate >= 60f) {
        val attrs: WindowManager.LayoutParams = window.attributes
        attrs.preferredDisplayModeId = bestMode.modeId
        window.attributes = attrs
      }
    }
  }

  private fun extractResetDeepLink(intent: Intent?) {
    val uri: Uri = intent?.data ?: return
    val isResetHost = (uri.scheme == "atulsalon" && uri.host == "reset-password") ||
      (uri.host == "atulsalon.app" && uri.path?.startsWith("/reset-password") == true)
    if (!isResetHost) return

    val params = mutableMapOf<String, String>()
    uri.queryParameterNames.forEach { key ->
      uri.getQueryParameter(key)?.let { params[key] = it }
    }
    uri.fragment?.split("&")?.forEach { part ->
      val idx = part.indexOf('=')
      if (idx > 0) {
        params[part.substring(0, idx)] = Uri.decode(part.substring(idx + 1))
      }
    }
    val accessToken = params["access_token"].orEmpty()
    val refreshToken = params["refresh_token"].orEmpty()
    val type = params["type"].orEmpty()
    val errorMsg = params["error_description"] ?: params["error"] ?: params["error_code"]
    if (!errorMsg.isNullOrBlank()) {
      pendingResetError.value = errorMsg.replace('+', ' ')
    } else if (accessToken.isNotBlank() && (type.isBlank() || type.equals("recovery", ignoreCase = true))) {
      pendingResetToken.value = accessToken to refreshToken
    }
  }
}

@Composable
fun AtulSalonApp(
  pendingResetToken: Pair<String, String>? = null,
  pendingResetError: String? = null,
  onResetTokenConsumed: () -> Unit = {},
  onResetErrorConsumed: () -> Unit = {},
  vm: SalonViewModel = viewModel(),
) {
  val state by vm.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val advisorFocusSignal = remember { mutableStateOf(0) }

  LaunchedEffect(pendingResetToken) {
    val pair = pendingResetToken ?: return@LaunchedEffect
    vm.handlePasswordResetDeepLink(pair.first, pair.second)
    onResetTokenConsumed()
  }

  LaunchedEffect(pendingResetError) {
    val err = pendingResetError ?: return@LaunchedEffect
    vm.handlePasswordResetError(err)
    onResetErrorConsumed()
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_STOP -> vm.onAppBackgrounded()
        Lifecycle.Event.ON_START -> vm.onAppForegrounded()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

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

  val translator = remember(state.language, state.shopSettings.i18nOverrides) {
    SalonTranslator(state.language, state.shopSettings.i18nOverrides)
  }

  AtulSalonTheme(themeMode = state.themeMode, accentHex = state.accentHex) {
    CompositionLocalProvider(LocalSalonStrings provides translator) {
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
                    Icon(Icons.Filled.Add, contentDescription = translator["nav_book"])
                  }
                },
                modifier = Modifier.fillMaxHeight(),
              ) {
                NavigationRailItem(
                  selected = state.currentScreen == AppScreen.HOME,
                  onClick = { vm.navigateTo(AppScreen.HOME) },
                  icon = { Icon(Icons.Filled.Home, contentDescription = translator["nav_home"]) },
                  label = { Text(translator["nav_home"]) },
                )
                NavigationRailItem(
                  selected = state.currentScreen == AppScreen.SLOT_BOARD,
                  onClick = { vm.navigateTo(AppScreen.SLOT_BOARD) },
                  icon = { Icon(Icons.Filled.GridView, contentDescription = translator["nav_slots"]) },
                  label = { Text(translator["nav_slots"]) },
                )
                NavigationRailItem(
                  selected = state.currentScreen == AppScreen.MY_BOOKINGS,
                  onClick = { vm.navigateTo(AppScreen.MY_BOOKINGS) },
                  icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = translator["nav_bookings"]) },
                  label = { Text(translator["nav_bookings"]) },
                )
                NavigationRailItem(
                  selected = state.currentScreen == AppScreen.PROFILE,
                  onClick = { vm.navigateTo(AppScreen.PROFILE) },
                  icon = { Icon(Icons.Filled.Person, contentDescription = translator["nav_profile"]) },
                  label = { Text(translator["nav_profile"]) },
                )
                NavigationRailItem(
                  selected = state.currentScreen == AppScreen.ADMIN || (state.currentScreen == AppScreen.AUTH && state.authIntentAdminTab),
                  onClick = vm::openAdminTab,
                  icon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = translator["nav_admin"]) },
                  label = { Text(translator["nav_admin"]) },
                  modifier = Modifier.testTag("rail_admin"),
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
                if (state.isOffline) {
                  OfflineStatusBanner()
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
                      onOpenSalonDetails = { vm.navigateTo(AppScreen.SALON_DETAILS) },
                      onDismissUpdateBanner = vm::dismissUpdateBanner,
                      onBookService = { svc -> vm.startBooking(serviceId = svc.id) },
                      onBookOffer = { offer -> vm.startBooking(serviceId = offer.serviceId, offerId = offer.id) },
                      onBookWithHairstyle = { svcId, styleName, notes ->
                        vm.startBooking(
                          serviceId = svcId,
                          selectedHairstyle = styleName,
                          hairstyleNotes = notes,
                        )
                      },
                      onSaveFavoriteToCloud = vm::saveHairstyleFavorite,
                      focusAdvisorSignal = advisorFocusSignal.value,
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
                      onConfirmBooking = { serviceIds, stylistId, stylistName, date, time, method, utr, note, offerId, selectedHairstyle, hairstyleNotes, onDone ->
                        vm.createBooking(
                          serviceIds = serviceIds,
                          stylistId = stylistId,
                          stylistName = stylistName,
                          bookingDate = date,
                          startTime = time,
                          paymentMethod = method,
                          utrReference = utr,
                          customerNote = note,
                          offerId = offerId,
                          selectedHairstyle = selectedHairstyle,
                          hairstyleNotes = hairstyleNotes,
                        ) {
                          onDone()
                        }
                      },
                      onClearPreselectedHairstyle = vm::clearPreselectedHairstyle,
                      onUpiCopied = { vm.showMessage(state.shopSettings.upiId) },
                      onClearBookingError = vm::clearBookingError,
                      onBack = { vm.navigateBack() },
                    )

                    AppScreen.MY_BOOKINGS -> MyBookingsScreen(
                      state = state,
                      onOpenAuth = { vm.navigateTo(AppScreen.AUTH) },
                      onBookNow = { vm.startBooking() },
                      onBookAgain = vm::bookAgain,
                      onCancelBooking = vm::cancelBooking,
                      onRequestReschedule = vm::requestReschedule,
                      onSubmitReview = vm::submitReview,
                      onNotify = vm::showMessage,
                      onClearBookingError = vm::clearBookingError,
                    )

                    AppScreen.PROFILE -> ProfileScreen(
                      state = state,
                      onOpenAuth = { vm.navigateTo(AppScreen.AUTH) },
                      onOpenSettings = { vm.navigateTo(AppScreen.SETTINGS) },
                      onOpenNotifications = { vm.navigateTo(AppScreen.NOTIFICATIONS) },
                      onOpenSalonDetails = { vm.navigateTo(AppScreen.SALON_DETAILS) },
                      onOpenTrustPage = { page -> vm.navigateTo(AppScreen.TRUST_INFO, trustPage = page) },
                      onOpenAdmin = vm::openAdminTab,
                      onSignOut = vm::signOut,
                      onDeleteAccount = vm::deleteAccount,
                      onUpiCopied = { vm.showMessage(state.shopSettings.upiId) },
                      onOpenAtulAdvisor = {
                        advisorFocusSignal.value += 1
                        vm.navigateTo(AppScreen.HOME)
                      },
                      onNotify = vm::showMessage,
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
                      onPreviewSettings = vm::previewSettings,
                      onSaveSettings = vm::saveSettings,
                      onUpdateEmail = vm::updateCustomerEmail,
                      onSavePin = vm::savePin,
                      onRemovePin = vm::removePin,
                      onBiometricToggle = vm::setBiometricPreference,
                      onChangePassword = vm::changePassword,
                      onDeleteAccount = vm::deleteAccount,
                      onClearSettingsError = vm::clearSettingsError,
                      onBack = { vm.navigateBack() },
                    )

                    AppScreen.AUTH -> AuthScreen(
                      state = state,
                      onSignIn = vm::signIn,
                      onSignUp = vm::signUp,
                      onSendPasswordReset = vm::sendPasswordResetEmail,
                      onClearError = vm::clearAuthError,
                      onBack = { vm.navigateBack() },
                    )

                    AppScreen.RESET_PASSWORD -> ResetPasswordScreen(
                      state = state,
                      onSaveNewPassword = vm::completePasswordReset,
                      onClearError = vm::clearAuthError,
                      onBack = { vm.navigateTo(AppScreen.AUTH) },
                    )

                    AppScreen.SALON_DETAILS -> SalonDetailsScreen(
                      state = state,
                      onBookNow = { vm.startBooking() },
                      onBack = { vm.navigateBack() },
                    )

                    AppScreen.TRUST_INFO -> TrustInfoScreen(
                      pageType = state.trustPageType,
                      state = state,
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
                      onSaveStylist = vm::adminSaveStylist,
                      onDeleteStylist = vm::adminDeleteStylist,
                      onSaveGalleryPhoto = vm::adminSaveGalleryPhoto,
                      onDeleteGalleryPhoto = vm::adminDeleteGalleryPhoto,
                      onToggleReviewVisibility = vm::adminToggleReviewVisibility,
                      onModerateReview = vm::adminModerateReview,
                      onDeleteReview = vm::adminDeleteReview,
                      onSaveOffer = vm::adminSaveOffer,
                      onDeleteOffer = vm::adminDeleteOffer,
                      onSaveShopSettings = vm::adminSaveShopSettings,
                      onSaveWorkingHour = vm::adminSaveWorkingHour,
                      onAddBlock = vm::adminAddBlock,
                      onDeleteBlock = vm::adminDeleteBlock,
                      onToggleUserBlock = vm::adminToggleUserBlock,
                      onSetUserRole = vm::adminSetUserRole,
                      onCreateAdmin = vm::adminCreateAdmin,
                      onChangePassword = vm::changePassword,
                      onNotify = vm::showMessage,
                      onLogout = { vm.signOut("Signed out from Admin.", navigateToAuth = true) },
                      onExportCsv = vm::buildExportCsv,
                      onTouchActivity = vm::touchAdminActivity,
                      onClearAdminError = vm::clearAdminError,
                      onBack = { vm.navigateBack() },
                    )
                  }
                }
              }

              if (showMainNav && !useRail) {
                SalonBottomBar(
                  currentScreen = state.currentScreen,
                  isAdminSelected = state.currentScreen == AppScreen.ADMIN || (state.currentScreen == AppScreen.AUTH && state.authIntentAdminTab),
                  onSelect = vm::navigateTo,
                  onQuickBook = { vm.startBooking() },
                  onOpenAdmin = vm::openAdminTab,
                  modifier = Modifier.align(Alignment.BottomCenter),
                )
              }
            }
          }
        }

        if (state.isPinLocked) {
          PinLockScreen(
            state = state,
            onVerifyPin = vm::verifyPin,
            onUnlockBiometric = vm::unlockWithBiometric,
            onForgotPin = vm::forgotPin,
            onClearError = vm::clearPinError,
          )
        }
      }
    }
  }
}
