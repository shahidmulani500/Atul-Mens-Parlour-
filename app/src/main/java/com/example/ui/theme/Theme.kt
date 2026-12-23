package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.ThemeMode

private val SalonShapes = Shapes(
  small = RoundedCornerShape(12.dp),       // chips / badges
  medium = RoundedCornerShape(16.dp),      // inputs / slot tiles
  large = RoundedCornerShape(20.dp),       // service & booking cards (xl)
  extraLarge = RoundedCornerShape(28.dp),  // hero offer / auth card (2xl)
)

@Immutable
data class SalonExtendedColors(
  val accent: Color,
  val onAccent: Color,
  val actionDark: Color,
  val onActionDark: Color,
  val cardSurface: Color,
  val surfaceContainerLow: Color,
  val surfaceContainer: Color,
  val surfaceContainerHigh: Color,
  val bookedSlotBg: Color,
  val pendingSlotBg: Color,
  val pendingSlotText: Color,
  val freeSlotText: Color,
  val isDark: Boolean,
)

private val LocalSalonExtendedColors = staticCompositionLocalOf {
  SalonExtendedColors(
    accent = BrandAccent,
    onAccent = OnBrandAccent,
    actionDark = ActionDark,
    onActionDark = OnActionDark,
    cardSurface = LightSurfaceLowest,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    bookedSlotBg = LightSurfaceHigh,
    pendingSlotBg = WarningContainer,
    pendingSlotText = OnWarningContainer,
    freeSlotText = SuccessColor,
    isDark = false,
  )
}

object SalonTheme {
  val colors: SalonExtendedColors
    @Composable get() = LocalSalonExtendedColors.current
}

fun parseAccentColor(hex: String): Color =
  runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(BrandAccent)

@Composable
fun AtulSalonTheme(
  themeMode: ThemeMode = ThemeMode.LIGHT,
  accentHex: String = "#EE8E2E",
  content: @Composable () -> Unit,
) {
  val darkTheme = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
  }
  val accent = parseAccentColor(accentHex)

  val colorScheme = if (darkTheme) {
    darkColorScheme(
      primary = if (accentHex.equals("#EE8E2E", true)) DarkPrimary else accent,
      onPrimary = DarkOnPrimary,
      primaryContainer = accent,
      onPrimaryContainer = DarkOnPrimaryContainer,
      secondary = DarkSecondary,
      onSecondary = DarkOnSecondary,
      secondaryContainer = DarkSecondaryContainer,
      onSecondaryContainer = DarkOnSecondaryContainer,
      tertiary = DarkTertiary,
      onTertiary = DarkOnTertiary,
      tertiaryContainer = DarkTertiaryContainer,
      onTertiaryContainer = DarkOnTertiaryContainer,
      error = DarkError,
      onError = DarkOnError,
      errorContainer = DarkErrorContainer,
      onErrorContainer = DarkOnErrorContainer,
      background = DarkBackground,
      onBackground = DarkOnBackground,
      surface = DarkSurface,
      onSurface = DarkOnBackground,
      surfaceVariant = DarkSurfaceVariant,
      onSurfaceVariant = DarkOnSurfaceVariant,
      outline = DarkOutline,
      outlineVariant = DarkOutlineVariant,
    )
  } else {
    lightColorScheme(
      primary = if (accentHex.equals("#EE8E2E", true)) LightPrimary else accent,
      onPrimary = LightOnPrimary,
      primaryContainer = accent,
      onPrimaryContainer = OnBrandAccent,
      secondary = LightSecondary,
      onSecondary = LightOnSecondary,
      secondaryContainer = LightSecondaryContainer,
      onSecondaryContainer = LightOnSecondaryContainer,
      tertiary = LightTertiary,
      onTertiary = LightOnTertiary,
      tertiaryContainer = LightTertiaryContainer,
      onTertiaryContainer = LightOnTertiaryContainer,
      error = LightError,
      onError = LightOnError,
      errorContainer = LightErrorContainer,
      onErrorContainer = LightOnErrorContainer,
      background = LightBackground,
      onBackground = LightOnBackground,
      surface = LightSurface,
      onSurface = LightOnBackground,
      surfaceVariant = LightSurfaceVariant,
      onSurfaceVariant = LightOnSurfaceVariant,
      outline = LightOutline,
      outlineVariant = LightOutlineVariant,
    )
  }

  val extended = if (darkTheme) {
    SalonExtendedColors(
      accent = accent,
      onAccent = OnBrandAccent,
      actionDark = DarkOnBackground,
      onActionDark = DarkBackground,
      cardSurface = DarkSurfaceLow,
      surfaceContainerLow = DarkSurfaceContainer,
      surfaceContainer = DarkSurfaceHigh,
      surfaceContainerHigh = DarkSurfaceHighest,
      bookedSlotBg = DarkSurfaceHigh,
      pendingSlotBg = Color(0xFF4A2B05),
      pendingSlotText = Color(0xFFFDE68A),
      freeSlotText = Color(0xFF86EFAC),
      isDark = true,
    )
  } else {
    SalonExtendedColors(
      accent = accent,
      onAccent = OnBrandAccent,
      actionDark = ActionDark,
      onActionDark = OnActionDark,
      cardSurface = LightSurfaceLowest,
      surfaceContainerLow = LightSurfaceLow,
      surfaceContainer = LightSurfaceContainer,
      surfaceContainerHigh = LightSurfaceHigh,
      bookedSlotBg = LightSurfaceHigh,
      pendingSlotBg = WarningContainer,
      pendingSlotText = OnWarningContainer,
      freeSlotText = SuccessColor,
      isDark = false,
    )
  }

  CompositionLocalProvider(LocalSalonExtendedColors provides extended) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = SalonTypography,
      shapes = SalonShapes,
      content = content,
    )
  }
}
