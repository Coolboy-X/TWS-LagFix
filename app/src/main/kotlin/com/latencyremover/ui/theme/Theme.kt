package com.latencyremover.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.latencyremover.R

/*
 * Colours come from the shared design system's OKLCH palette, converted to
 * sRGB and checked for WCAG 2.2 AA contrast. Two corrections were measured:
 * - Light mode keeps a separate, darker set of status colours for text,
 *   because the palette's success, warn and danger hues do not reach 4.5:1
 *   on the light background.
 * - The light muted text token is #64686E (not #6E7278) because #6E7278
 *   measures 4.43:1 on the #F4F5F7 card surface and 4.05:1 on the #E9EBEE
 *   raised surface; #64686E measures 5.14:1 and 4.69:1 there.
 */
private val LightBackground = Color(0xFFF9FAFB)
private val LightSurface = Color(0xFFF4F5F7)
private val LightSurfaceRaised = Color(0xFFE9EBEE)
private val LightForeground = Color(0xFF181B1F)
private val LightMuted = Color(0xFF64686E)
private val LightOutline = Color(0xFFDADBDD)
private val LightOutlineVariant = Color(0xFFE5E7E9)
private val LightHairline = Color(0x1A181B1F)
private val DarkHairline = Color(0x14DEDEDE)
private val LightPrimary = Color(0xFF296CD8)
private val LightOnPrimary = Color(0xFFFCFCFC)
private val LightPrimaryContainer = Color(0xFFD8E2F3)
private val LightSecondary = Color(0xFFC16ABA)
private val LightSecondaryContainer = Color(0xFFECDFED)
private val LightTertiary = Color(0xFF009956)
private val LightTertiaryContainer = Color(0xFFCDE6DD)
private val LightSuccess = Color(0xFF3AA85B)
private val LightSuccessContainer = Color(0xFFD6E9DE)
private val LightSuccessText = Color(0xFF137738)
private val LightWarning = Color(0xFFDCA331)
private val LightWarningContainer = Color(0xFFF0E6D3)
private val LightWarningText = Color(0xFF8A5600)
private val LightDanger = Color(0xFFE64343)
private val LightDangerContainer = Color(0xFFF2DCDE)
private val LightDangerText = Color(0xFFB02A2D)

private val DarkBackground = Color(0xFF090909)
private val DarkSurface = Color(0xFF121212)
private val DarkSurfaceRaised = Color(0xFF1F1F1F)
private val DarkForeground = Color(0xFFDEDEDE)
private val DarkMuted = Color(0xFF929292)
private val DarkOutline = Color(0xFF2F2F2F)
private val DarkOutlineVariant = Color(0xFF222222)
private val DarkPrimary = Color(0xFF6FA4FC)
private val DarkOnPrimary = Color(0xFF090B0F)
private val DarkPrimaryContainer = Color(0xFF1F2633)
private val DarkSecondary = Color(0xFFD991D2)
private val DarkSecondaryContainer = Color(0xFF322631)
private val DarkTertiary = Color(0xFF60BB83)
private val DarkTertiaryContainer = Color(0xFF1E2D24)
private val DarkSuccess = Color(0xFF60BB83)
private val DarkSuccessContainer = Color(0xFF1E2D24)
private val DarkSuccessText = Color(0xFF60BB83)
private val DarkWarning = Color(0xFFF7B83D)
private val DarkWarningContainer = Color(0xFF3B301A)
private val DarkWarningText = Color(0xFFF7B83D)
private val DarkDanger = Color(0xFFEA6A64)
private val DarkDangerContainer = Color(0xFF301E1D)
private val DarkDangerText = Color(0xFFEA6A64)

/** Status colours that are safe to use as text on the current background. */
data class StatusColors(
    val success: Color,
    val successContainer: Color,
    val successText: Color,
    val warning: Color,
    val warningContainer: Color,
    val warningText: Color,
    val danger: Color,
    val dangerContainer: Color,
    val dangerText: Color,
) {
    /** Softer semantic borders for tinted status surfaces. */
    val successBorder: Color get() = success.copy(alpha = 0.45f)
    val warningBorder: Color get() = warning.copy(alpha = 0.45f)
    val dangerBorder: Color get() = danger.copy(alpha = 0.45f)
}

/** Subtle divider and secondary-card edge, semi-transparent in both themes. */
val LocalHairlineColor = staticCompositionLocalOf { LightHairline }

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(
        success = LightSuccess,
        successContainer = LightSuccessContainer,
        successText = LightSuccessText,
        warning = LightWarning,
        warningContainer = LightWarningContainer,
        warningText = LightWarningText,
        danger = LightDanger,
        dangerContainer = LightDangerContainer,
        dangerText = LightDangerText,
    )
}

/**
 * The system's animation scale. Zero means the user has turned animations
 * off, and non essential motion must then be skipped.
 */
val LocalMotionScale = staticCompositionLocalOf { 1f }

@OptIn(ExperimentalTextApi::class)
private fun variableFontFamily(resourceId: Int): FontFamily = FontFamily(
    Font(
        resourceId,
        FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resourceId,
        FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resourceId,
        FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
)

val PlusJakartaSans = variableFontFamily(R.font.plus_jakarta_sans)
val DMSans = variableFontFamily(R.font.dm_sans)

private val TwsTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 48.sp,
        lineHeight = 50.sp,
        letterSpacing = (-1.5).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 37.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = DMSans,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = DMSans,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = DMSans,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 25.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = DMSans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = DMSans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = DMSans,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = DMSans,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = DMSans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
    ),
)

private val TwsShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

/**
 * The spring presets from the design system's physics matrix.
 */
object DesignSystemSpring {
    val press = spring<Float>(dampingRatio = 1.0f, stiffness = 900f)
    val pressRelease = spring<Float>(dampingRatio = 0.5f, stiffness = 1500f)
    val hover = spring<Float>(dampingRatio = 0.5f, stiffness = 300f)
    val entry = spring<Float>(dampingRatio = 0.75f, stiffness = 400f)
    val snap = spring<Float>(dampingRatio = 1.0f, stiffness = 600f)
    val expand = spring<Float>(dampingRatio = 0.65f, stiffness = 300f)
}

/**
 * Reads the system animation scale so the app can honour the reduced motion
 * setting instead of animating regardless.
 */
private fun readMotionScale(context: Context): Float = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
} catch (error: Settings.SettingNotFoundException) {
    1f
}

@Composable
fun TwsLagFixTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = DarkPrimary,
            onPrimary = DarkOnPrimary,
            primaryContainer = DarkPrimaryContainer,
            onPrimaryContainer = DarkForeground,
            secondary = DarkSecondary,
            onSecondary = DarkBackground,
            secondaryContainer = DarkSecondaryContainer,
            onSecondaryContainer = DarkForeground,
            tertiary = DarkTertiary,
            onTertiary = DarkBackground,
            tertiaryContainer = DarkTertiaryContainer,
            onTertiaryContainer = DarkForeground,
            background = DarkBackground,
            onBackground = DarkForeground,
            surface = DarkSurface,
            onSurface = DarkForeground,
            surfaceVariant = DarkSurfaceRaised,
            onSurfaceVariant = DarkMuted,
            surfaceContainer = DarkSurfaceRaised,
            surfaceContainerHigh = DarkSurfaceRaised,
            surfaceContainerHighest = DarkSurfaceRaised,
            surfaceContainerLow = DarkSurface,
            surfaceContainerLowest = DarkBackground,
            surfaceBright = DarkSurfaceRaised,
            surfaceDim = DarkBackground,
            outline = DarkOutline,
            outlineVariant = DarkOutlineVariant,
            error = DarkDanger,
            onError = DarkBackground,
            errorContainer = DarkDangerContainer,
            onErrorContainer = DarkDangerText,
            surfaceTint = DarkPrimary,
            inverseSurface = DarkForeground,
            inverseOnSurface = DarkBackground,
            inversePrimary = LightPrimary,
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = LightPrimary,
            onPrimary = LightOnPrimary,
            primaryContainer = LightPrimaryContainer,
            onPrimaryContainer = LightForeground,
            secondary = LightSecondary,
            onSecondary = LightBackground,
            secondaryContainer = LightSecondaryContainer,
            onSecondaryContainer = LightForeground,
            tertiary = LightTertiary,
            onTertiary = LightBackground,
            tertiaryContainer = LightTertiaryContainer,
            onTertiaryContainer = LightForeground,
            background = LightBackground,
            onBackground = LightForeground,
            surface = LightSurface,
            onSurface = LightForeground,
            surfaceVariant = LightSurfaceRaised,
            onSurfaceVariant = LightMuted,
            surfaceContainer = LightSurfaceRaised,
            surfaceContainerHigh = LightSurfaceRaised,
            surfaceContainerHighest = LightSurfaceRaised,
            surfaceContainerLow = LightSurface,
            surfaceContainerLowest = LightBackground,
            surfaceBright = LightSurface,
            surfaceDim = LightSurfaceRaised,
            outline = LightOutline,
            outlineVariant = LightOutlineVariant,
            error = LightDangerText,
            onError = LightOnPrimary,
            errorContainer = LightDangerContainer,
            onErrorContainer = LightDangerText,
            surfaceTint = LightPrimary,
            inverseSurface = LightForeground,
            inverseOnSurface = LightBackground,
            inversePrimary = DarkPrimary,
            scrim = Color.Black,
        )
    }

    val hairline = if (darkTheme) DarkHairline else LightHairline

    val statusColors = if (darkTheme) {
        StatusColors(
            success = DarkSuccess,
            successContainer = DarkSuccessContainer,
            successText = DarkSuccessText,
            warning = DarkWarning,
            warningContainer = DarkWarningContainer,
            warningText = DarkWarningText,
            danger = DarkDanger,
            dangerContainer = DarkDangerContainer,
            dangerText = DarkDangerText,
        )
    } else {
        StatusColors(
            success = LightSuccess,
            successContainer = LightSuccessContainer,
            successText = LightSuccessText,
            warning = LightWarning,
            warningContainer = LightWarningContainer,
            warningText = LightWarningText,
            danger = LightDanger,
            dangerContainer = LightDangerContainer,
            dangerText = LightDangerText,
        )
    }

    val motionScale = remember(context) { readMotionScale(context) }

    CompositionLocalProvider(
        LocalStatusColors provides statusColors,
        LocalHairlineColor provides hairline,
        LocalMotionScale provides motionScale,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TwsTypography,
            shapes = TwsShapes,
            content = content,
        )
    }
}
