package com.abulkhair.wealthlab.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.provides
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.abulkhair.wealthlab.R

/** Cairo for everything human, IBM Plex Mono for every figure (Section 4). */
val CairoFamily = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold)
)
val MonoFamily = FontFamily(
    Font(R.font.plex_mono_regular, FontWeight.Normal),
    Font(R.font.plex_mono_medium, FontWeight.Medium),
    Font(R.font.plex_mono_semibold, FontWeight.SemiBold)
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 48.sp),
    displayMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineLarge = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = CairoFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp)
)

/** Figures: always monospaced so columns of money line up. */
val MoneyTextStyle = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 34.sp)
val MoneySmallTextStyle = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
val MoneyTinyTextStyle = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)

fun Long.toComposeColor(): Color = Color(this)

/** Convenience wrapper so every screen reads colours by ROLE, never by hex. */
@Composable
fun ThemeSpec.colors() = MaterialTheme.colorScheme

val LocalThemeSpec = staticCompositionLocalOf { ThemeCatalogue.brandDark }
val LocalIsArabic = compositionLocalOf { false }
val LocalEasternDigits = compositionLocalOf { false }
val LocalHideAmounts = compositionLocalOf { false }

@Composable
fun WealthLabTheme(spec: ThemeSpec, arabic: Boolean, easternDigits: Boolean, hideAmounts: Boolean = false, content: @Composable () -> Unit) {
    val primary = spec.primary.toComposeColor()
    val onPrimary = ThemeEngine.readableText(spec.primary, spec).toComposeColor()
    val secondary = spec.secondary.toComposeColor()
    val onSecondary = ThemeEngine.readableText(spec.secondary, spec).toComposeColor()
    val accent = spec.accent.toComposeColor()
    val scheme = if (spec.dark) {
        darkColorScheme(
            primary = primary, onPrimary = onPrimary, primaryContainer = spec.border.toComposeColor(),
            onPrimaryContainer = spec.textPrimary.toComposeColor(),
            secondary = secondary, onSecondary = onSecondary, secondaryContainer = spec.card.toComposeColor(),
            onSecondaryContainer = spec.textPrimary.toComposeColor(),
            tertiary = accent, onTertiary = ThemeEngine.readableText(spec.accent, spec).toComposeColor(),
            background = spec.background.toComposeColor(), onBackground = spec.textPrimary.toComposeColor(),
            surface = spec.surface.toComposeColor(), onSurface = spec.textPrimary.toComposeColor(),
            surfaceVariant = spec.card.toComposeColor(), onSurfaceVariant = spec.textSecondary.toComposeColor(),
            outline = spec.border.toComposeColor(), outlineVariant = spec.border.toComposeColor(),
            error = Color(0xFFFF6B6B), onError = Color(0xFF021D24)
        )
    } else {
        lightColorScheme(
            primary = primary, onPrimary = onPrimary, primaryContainer = spec.card.toComposeColor(),
            onPrimaryContainer = spec.textPrimary.toComposeColor(),
            secondary = secondary, onSecondary = onSecondary, secondaryContainer = spec.card.toComposeColor(),
            onSecondaryContainer = spec.textPrimary.toComposeColor(),
            tertiary = accent, onTertiary = ThemeEngine.readableText(spec.accent, spec).toComposeColor(),
            background = spec.background.toComposeColor(), onBackground = spec.textPrimary.toComposeColor(),
            surface = spec.surface.toComposeColor(), onSurface = spec.textPrimary.toComposeColor(),
            surfaceVariant = spec.card.toComposeColor(), onSurfaceVariant = spec.textSecondary.toComposeColor(),
            outline = spec.border.toComposeColor(), outlineVariant = spec.border.toComposeColor(),
            error = Color(0xFFB3261E), onError = Color.White
        )
    }
    CompositionLocalProvider(
        LocalThemeSpec provides spec,
        LocalIsArabic provides arabic,
        LocalEasternDigits provides easternDigits,
        LocalHideAmounts provides hideAmounts
    ) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
