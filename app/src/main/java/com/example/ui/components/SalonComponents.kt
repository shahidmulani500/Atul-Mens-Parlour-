package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SalonTheme
import com.example.ui.theme.StatusBookedBg
import com.example.ui.theme.StatusBookedText
import com.example.ui.theme.StatusFreeBg
import com.example.ui.theme.StatusFreeText
import com.example.ui.theme.StatusInfoBg
import com.example.ui.theme.StatusInfoText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.util.SalonTimeAndValidation
import com.example.viewmodel.AppScreen

@Composable
fun serviceDrawableRes(imageKey: String): Int = when (imageKey.lowercase()) {
  "beard" -> R.drawable.img_service_beard
  "combo", "offer", "hair colour" -> R.drawable.img_service_combo
  "facial", "spa", "hair spa", "massage" -> R.drawable.img_cat_facial
  else -> R.drawable.img_service_haircut
}

@Composable
fun CircularBlackArrowButton(
  onClick: () -> Unit,
  contentDescription: String,
  modifier: Modifier = Modifier,
  visualSize: Dp = 44.dp,
  testTag: String = "arrow_action_button",
) {
  Box(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .size(visualSize)
      .clip(CircleShape)
      .background(SalonTheme.colors.actionDark)
      .clickable(onClick = onClick)
      .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Filled.ArrowForward,
      contentDescription = contentDescription,
      tint = SalonTheme.colors.onActionDark,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
fun StatusPill(
  text: String,
  tone: String,
  modifier: Modifier = Modifier,
) {
  val (bg, fg) = when (tone.lowercase()) {
    "free", "confirmed", "accepted", "paid", "completed" -> StatusFreeBg to StatusFreeText
    "pending", "verification_pending" -> StatusPendingBg to StatusPendingText
    "booked", "rejected", "cancelled", "no_show", "unpaid" -> StatusBookedBg to StatusBookedText
    "info" -> StatusInfoBg to StatusInfoText
    else -> SalonTheme.colors.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
  }
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(50))
      .background(bg)
      .padding(horizontal = 10.dp, vertical = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = fg,
    )
  }
}

/**
 * Clean fixed 4-tab bottom navigation bar matching the attached Atul Saloon HTML & PNG screens:
 * Home | Book | Bookings | Profile
 */
@Composable
fun SalonBottomBar(
  currentScreen: AppScreen,
  onSelect: (AppScreen) -> Unit,
  onQuickBook: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = SalonTheme.colors.cardSurface,
    shadowElevation = 6.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(64.dp)
          .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BottomNavItem(
          selected = currentScreen == AppScreen.HOME,
          icon = if (currentScreen == AppScreen.HOME) Icons.Filled.Home else Icons.Outlined.Home,
          label = "Home",
          testTag = "nav_home",
          onClick = { onSelect(AppScreen.HOME) },
          modifier = Modifier.weight(1f),
        )
        BottomNavItem(
          selected = currentScreen == AppScreen.BOOKING || currentScreen == AppScreen.SLOT_BOARD,
          icon = if (currentScreen == AppScreen.BOOKING || currentScreen == AppScreen.SLOT_BOARD) {
            Icons.Filled.CalendarMonth
          } else {
            Icons.Outlined.CalendarMonth
          },
          label = "Book",
          testTag = "nav_book",
          onClick = onQuickBook,
          modifier = Modifier.weight(1f),
        )
        BottomNavItem(
          selected = currentScreen == AppScreen.MY_BOOKINGS,
          icon = if (currentScreen == AppScreen.MY_BOOKINGS) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong,
          label = "Bookings",
          testTag = "nav_bookings",
          onClick = { onSelect(AppScreen.MY_BOOKINGS) },
          modifier = Modifier.weight(1f),
        )
        BottomNavItem(
          selected = currentScreen == AppScreen.PROFILE,
          icon = if (currentScreen == AppScreen.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
          label = "Profile",
          testTag = "nav_profile",
          onClick = { onSelect(AppScreen.PROFILE) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun BottomNavItem(
  selected: Boolean,
  icon: ImageVector,
  label: String,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
  Column(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
      ),
      color = tint,
    )
  }
}

@Composable
fun SetupRequiredBanner(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = SalonTheme.colors.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Info,
        contentDescription = "Supabase setup required",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Connect Supabase Backend",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "Add SUPABASE_URL & SUPABASE_ANON_KEY in AI Studio Secrets and run supabase/schema.sql for live accounts, slots, and realtime alerts.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun SkeletonBlock(height: Dp = 96.dp, modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "skeleton")
  val alpha by transition.animateFloat(
    initialValue = 0.4f,
    targetValue = 0.85f,
    animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
    label = "alpha",
  )
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .clip(RoundedCornerShape(20.dp))
      .background(SalonTheme.colors.surfaceContainerHigh.copy(alpha = alpha))
  )
}

@Composable
fun EmptyStateCard(
  title: String,
  subtitle: String,
  icon: ImageVector = Icons.Outlined.EventAvailable,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .size(56.dp)
          .clip(CircleShape)
          .background(SalonTheme.colors.surfaceContainerLow),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(26.dp),
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(modifier = Modifier.height(16.dp))
        Button(
          onClick = onAction,
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(
            containerColor = SalonTheme.colors.actionDark,
            contentColor = SalonTheme.colors.onActionDark,
          ),
          modifier = Modifier.height(48.dp).testTag("empty_state_action_button"),
        ) {
          Text(actionLabel, style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

/**
 * Matches the attached Book & Slot Board UPI Details panel style, while displaying the
 * user's real Google Pay QR code (gpay_qr_code.png) and UPI ID (default shahidmulani500@oksbi).
 */
@Composable
fun UpiQrPaymentCard(
  upiId: String,
  payeeName: String,
  amountInr: Int,
  note: String,
  onCopied: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val displayUpi = upiId.ifBlank { "shahidmulani500@oksbi" }
  val upiUri = SalonTimeAndValidation.buildUpiPaymentUri(
    upiId = displayUpi,
    payeeName = payeeName.ifBlank { "Atul Saloon" },
    amountInr = amountInr,
    note = note,
  )

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = SalonTheme.colors.cardSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Atul Saloon UPI ID",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = displayUpi,
              style = MonoTextStyle,
              color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(
              onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("UPI ID", displayUpi))
                onCopied()
              },
              modifier = Modifier.testTag("copy_upi_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "Copy UPI ID",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          Text(
            text = "Amount: ${SalonTimeAndValidation.formatInr(amountInr)}",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      // Full crisp Google Pay QR code for easy scanning on any device
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(Color.White)
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
          .padding(10.dp),
        contentAlignment = Alignment.Center,
      ) {
        Image(
          painter = painterResource(id = R.drawable.gpay_qr_code),
          contentDescription = "Atul Saloon Google Pay UPI QR code for $displayUpi",
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(210.dp),
        )
      }

      Button(
        onClick = {
          runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
            context.startActivity(intent)
          }.onFailure {
            onCopied()
          }
        },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
          containerColor = SalonTheme.colors.accent,
          contentColor = SalonTheme.colors.onAccent,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("pay_with_upi_app_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          "Pay ${SalonTimeAndValidation.formatInr(amountInr)} with UPI App",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

fun openSalonDirections(context: Context, shopName: String, address: String) {
  val query = Uri.encode("$shopName, $address")
  runCatching {
    val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$query"))
    context.startActivity(geoIntent)
  }.onFailure {
    runCatching {
      val webIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.google.com/maps/search/?api=1&query=$query"),
      )
      context.startActivity(webIntent)
    }
  }
}

