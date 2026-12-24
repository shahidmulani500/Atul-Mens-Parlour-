package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Atul Salon Design System — Brand & Action Tokens
val BrandAccent = Color(0xFFD49A3A)       // Gold accent
val OnBrandAccent = Color(0xFF1A1000)     // High-contrast ink on gold
val ActionDark = Color(0xFF1B1B1B)        // Dark button in light mode
val OnActionDark = Color(0xFFFFFFFF)      // White text on dark button

// Compatibility aliases used across screens
val SalonOrange = BrandAccent
val CrispBlack = ActionDark

// Semantic Status Tokens
val SuccessColor = Color(0xFF15803D)
val OnSuccessColor = Color(0xFFFFFFFF)
val SuccessContainer = Color(0xFFDCFCE7)
val OnSuccessContainer = Color(0xFF14532D)

val WarningColor = Color(0xFFB45309)
val OnWarningColor = Color(0xFFFFFFFF)
val WarningContainer = Color(0xFFFEF3C7)
val OnWarningContainer = Color(0xFF78350F)

val StatusFreeBg = SuccessContainer
val StatusFreeText = OnSuccessContainer
val StatusPendingBg = WarningContainer
val StatusPendingText = OnWarningContainer
val StatusBookedBg = Color(0xFFFFDAD6)
val StatusBookedText = Color(0xFF93000A)
val StatusInfoBg = Color(0xFFE0F2FE)
val StatusInfoText = Color(0xFF004056)

// Light Palette (Warm off-white canvas + crisp white cards + espresso ink)
val LightPrimary = Color(0xFF8F4E00)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFEE8E2E)
val LightOnPrimaryContainer = Color(0xFF5C3000)

val LightSecondary = Color(0xFF80552F)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFFDC395)
val LightOnSecondaryContainer = Color(0xFF784F2A)

val LightTertiary = Color(0xFF006687)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFF00B2E9)
val LightOnTertiaryContainer = Color(0xFF004056)

val LightError = Color(0xFFBA1A1A)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFFDAD6)
val LightOnErrorContainer = Color(0xFF93000A)

val LightBackground = Color(0xFFFFF8F5)
val LightOnBackground = Color(0xFF221A13)
val LightSurface = Color(0xFFFFF8F5)
val LightSurfaceLowest = Color(0xFFFFFFFF)
val LightSurfaceLow = Color(0xFFFFF1E8)
val LightSurfaceContainer = Color(0xFFFCEBDF)
val LightSurfaceHigh = Color(0xFFF6E5DA)
val LightSurfaceHighest = Color(0xFFF1DFD4)
val LightSurfaceVariant = Color(0xFFF7DECC)
val LightOnSurfaceVariant = Color(0xFF544336)
val LightOutline = Color(0xFF877364)
val LightOutlineVariant = Color(0xFFDAC2B0)

// Dark Palette (Pitch Black #000000 canvas + #121212 cards + #FFFFFF text + Gold accent)
val DarkGold = Color(0xFFD49A3A)
val DarkOnGold = Color(0xFF140D00)
val DarkPrimary = DarkGold
val DarkOnPrimary = DarkOnGold
val DarkPrimaryContainer = Color(0xFFEE8E2E)
val DarkOnPrimaryContainer = Color(0xFF140D00)

val DarkSecondary = Color(0xFFE5B869)
val DarkOnSecondary = Color(0xFF140D00)
val DarkSecondaryContainer = Color(0xFF241B0D)
val DarkOnSecondaryContainer = Color(0xFFF5D49A)

val DarkTertiary = Color(0xFF73D1FF)
val DarkOnTertiary = Color(0xFF003548)
val DarkTertiaryContainer = Color(0xFF004F6B)
val DarkOnTertiaryContainer = Color(0xFFD6F2FF)

val DarkError = Color(0xFFFF8A80)
val DarkOnError = Color(0xFF420004)
val DarkErrorContainer = Color(0xFF4C1116)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

val DarkBackground = Color(0xFF000000)         // Pitch black background
val DarkOnBackground = Color(0xFFFFFFFF)       // Pure white text
val DarkSurface = Color(0xFF000000)
val DarkSurfaceLowest = Color(0xFF121212)      // #121212 cards
val DarkSurfaceLow = Color(0xFF121212)
val DarkSurfaceContainer = Color(0xFF181818)
val DarkSurfaceHigh = Color(0xFF202020)
val DarkSurfaceHighest = Color(0xFF2A2A2A)
val DarkSurfaceVariant = Color(0xFF1E1E1E)
val DarkOnSurfaceVariant = Color(0xFFC8C2B8)   // Readable soft grey/ivory on #121212
val DarkOutline = Color(0xFF8C8275)
val DarkOutlineVariant = Color(0xFF2C2C2C)
