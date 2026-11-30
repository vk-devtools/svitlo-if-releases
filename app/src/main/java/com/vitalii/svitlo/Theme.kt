package com.vitalii.svitlo

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.glance.material3.ColorProviders

/*
 * Єдина дизайн-система. Дві ColorScheme (світла/темна) — єдине джерело кольорів і для застосунку,
 * і для віджетів (через ColorProviders). Кольори станів «закодовані» в ролях Material:
 *   світло є          → primary / primaryContainer / onPrimaryContainer   (зелений)
 *   світла немає      → error / errorContainer / onErrorContainer          (червоний)
 *   можливе           → tertiary / tertiaryContainer / onTertiaryContainer (бурштиновий)
 *   немає даних       → secondary / surfaceVariant / onSurfaceVariant      (нейтральний)
 */

val SvitloLight = lightColorScheme(
    primary = Color(0xFF1E9A55), onPrimary = Color.White,
    primaryContainer = Color(0xFFA5DDB8), onPrimaryContainer = Color(0xFF0B5A2E),
    secondary = Color(0xFF7A756D), onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE7DF), onSecondaryContainer = Color(0xFF3F3B35),
    tertiary = Color(0xFFE8A317), onTertiary = Color(0xFF3B2A00),
    tertiaryContainer = Color(0xFFF9E6B8), onTertiaryContainer = Color(0xFF7A5200),
    error = Color(0xFFE5484D), onError = Color.White,
    errorContainer = Color(0xFFF7D9DA), onErrorContainer = Color(0xFF9B2328),
    background = Color(0xFFF2EFEA), onBackground = Color(0xFF25231F),
    surface = Color(0xFFFBF9F6), onSurface = Color(0xFF25231F),
    surfaceVariant = Color(0xFFECE7DF), onSurfaceVariant = Color(0xFF7A756D),
    outline = Color(0xFFB5AFA5), outlineVariant = Color(0xFFE0DAD0),
    surfaceContainer = Color(0xFFFBF9F6), surfaceContainerHigh = Color(0xFFF0ECE5)
)

val SvitloDark = darkColorScheme(
    primary = Color(0xFF4CD08A), onPrimary = Color(0xFF00391C),
    primaryContainer = Color(0xFF2A5740), onPrimaryContainer = Color(0xFFA5F0C6),
    secondary = Color(0xFFB5B3AD), onSecondary = Color(0xFF1E1F21),
    secondaryContainer = Color(0xFF323437), onSecondaryContainer = Color(0xFFE3E1DC),
    tertiary = Color(0xFFF2B33D), onTertiary = Color(0xFF3B2A00),
    tertiaryContainer = Color(0xFF4F4120), onTertiaryContainer = Color(0xFFF5CE78),
    error = Color(0xFFF0575C), onError = Color(0xFF4A0B07),
    errorContainer = Color(0xFF4F2A31), onErrorContainer = Color(0xFFFF9A9E),
    background = Color(0xFF1A1B1D), onBackground = Color(0xFFF3F2EF),
    surface = Color(0xFF242527), onSurface = Color(0xFFF3F2EF),
    surfaceVariant = Color(0xFF323437), onSurfaceVariant = Color(0xFFBAB8B2),
    outline = Color(0xFF7C7A76), outlineVariant = Color(0xFF45474B),
    surfaceContainer = Color(0xFF242527), surfaceContainerHigh = Color(0xFF2F3033)
)

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold)
)

private fun manropeTypography(): Typography {
    val d = Typography()
    return Typography(
        displayLarge = d.displayLarge.copy(fontFamily = Manrope), displayMedium = d.displayMedium.copy(fontFamily = Manrope),
        displaySmall = d.displaySmall.copy(fontFamily = Manrope),
        headlineLarge = d.headlineLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold),
        headlineMedium = d.headlineMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold),
        headlineSmall = d.headlineSmall.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold),
        titleLarge = d.titleLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold),
        titleMedium = d.titleMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold),
        titleSmall = d.titleSmall.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold),
        bodyLarge = d.bodyLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium),
        bodyMedium = d.bodyMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium),
        bodySmall = d.bodySmall.copy(fontFamily = Manrope, fontWeight = FontWeight.Medium),
        labelLarge = d.labelLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold),
        labelMedium = d.labelMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold),
        labelSmall = d.labelSmall.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold)
    )
}

private val SvitloShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp), large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(36.dp)
)

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "Тема телефону"),
    LIGHT("light", "Світла"),
    DARK("dark", "Темна");

    companion object {
        fun fromKey(k: String?): ThemeMode = entries.firstOrNull { it.key == k } ?: SYSTEM
    }
}

fun isDarkNow(c: Context, mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM ->
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

/** Кольори віджетів: «Тема телефону» → день/ніч автоматично, інакше фіксована схема. */
fun widgetColors(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> ColorProviders(light = SvitloLight, dark = SvitloDark)
    ThemeMode.LIGHT -> ColorProviders(light = SvitloLight, dark = SvitloLight)
    ThemeMode.DARK -> ColorProviders(light = SvitloDark, dark = SvitloDark)
}

/** Колір фону віджета з урахуванням обраної теми та прозорості (текст і рядки лишаються непрозорими). */
fun widgetBgColor(c: Context, mode: ThemeMode, alpha: Float): Color {
    val cs = if (isDarkNow(c, mode)) SvitloDark else SvitloLight
    return cs.surface.copy(alpha = alpha)
}

@Composable
fun SvitloTheme(mode: ThemeMode = Settings.themeMode(LocalContext.current), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = when (mode) {
            ThemeMode.LIGHT -> SvitloLight
            ThemeMode.DARK -> SvitloDark
            ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) SvitloDark else SvitloLight
        },
        typography = manropeTypography(),
        shapes = SvitloShapes,
        content = content
    )
}

class StateColors(val container: Color, val content: Color, val accent: Color)

fun stateColorsOf(cs: ColorScheme, t: SegType): StateColors = when (t) {
    SegType.ON -> StateColors(cs.primaryContainer, cs.onPrimaryContainer, cs.primary)
    SegType.OFF -> StateColors(cs.errorContainer, cs.onErrorContainer, cs.error)
    SegType.MAYBE -> StateColors(cs.tertiaryContainer, cs.onTertiaryContainer, cs.tertiary)
    SegType.UNKNOWN -> StateColors(cs.surfaceVariant, cs.onSurfaceVariant, cs.secondary)
}

@Composable
fun stateColors(t: SegType): StateColors = stateColorsOf(MaterialTheme.colorScheme, t)

fun stateIcon(t: SegType): Int = when (t) {
    SegType.ON -> R.drawable.ic_flash_on
    SegType.OFF -> R.drawable.ic_flash_off
    SegType.MAYBE -> R.drawable.ic_warning
    SegType.UNKNOWN -> R.drawable.ic_warning
}
