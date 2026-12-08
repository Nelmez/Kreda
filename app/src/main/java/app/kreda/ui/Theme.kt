package app.kreda.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kreda.R
import app.kreda.data.Settings
import app.kreda.data.ThemeMode

val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B6B57),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB4F0D9),
    onPrimaryContainer = Color(0xFF002118),
    secondary = Color(0xFF4B635A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE9DC),
    onSecondaryContainer = Color(0xFF072019),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDA8),
    onTertiaryContainer = Color(0xFF2B1800),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7F5EF),
    onBackground = Color(0xFF191C1B),
    surface = Color(0xFFF7F5EF),
    onSurface = Color(0xFF191C1B),
    surfaceVariant = Color(0xFFDCE5DF),
    onSurfaceVariant = Color(0xFF404945),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F0EA),
    surfaceContainer = Color(0xFFECEBE4),
    surfaceContainerHigh = Color(0xFFE6E5DE),
    surfaceContainerHighest = Color(0xFFE0DFD8),
    outline = Color(0xFF707975),
    outlineVariant = Color(0xFFC0C9C3),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8BD6BC),
    onPrimary = Color(0xFF00382B),
    primaryContainer = Color(0xFF005140),
    onPrimaryContainer = Color(0xFFA7F2D7),
    secondary = Color(0xFFB2CCC0),
    onSecondary = Color(0xFF1D352D),
    secondaryContainer = Color(0xFF344C43),
    onSecondaryContainer = Color(0xFFCDE9DC),
    tertiary = Color(0xFFFFBA4A),
    onTertiary = Color(0xFF482A00),
    tertiaryContainer = Color(0xFF684300),
    onTertiaryContainer = Color(0xFFFFDDA8),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101413),
    onBackground = Color(0xFFE0E3E0),
    surface = Color(0xFF101413),
    onSurface = Color(0xFFE0E3E0),
    surfaceVariant = Color(0xFF404945),
    onSurfaceVariant = Color(0xFFC0C9C3),
    surfaceContainerLowest = Color(0xFF0B0F0E),
    surfaceContainerLow = Color(0xFF181D1B),
    surfaceContainer = Color(0xFF1C211F),
    surfaceContainerHigh = Color(0xFF262B29),
    surfaceContainerHighest = Color(0xFF313634),
    outline = Color(0xFF8A938E),
    outlineVariant = Color(0xFF404945),
)

private val base = Typography()
private fun TextStyle.p(weight: FontWeight? = null) = copy(fontFamily = Poppins, fontWeight = weight ?: fontWeight)

private val KredaTypography = Typography(
    displayLarge = base.displayLarge.p(FontWeight.SemiBold),
    displayMedium = base.displayMedium.p(FontWeight.SemiBold),
    displaySmall = base.displaySmall.p(FontWeight.SemiBold),
    headlineLarge = base.headlineLarge.p(FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.p(FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.p(FontWeight.SemiBold),
    titleLarge = base.titleLarge.p(FontWeight.SemiBold),
    titleMedium = base.titleMedium.p(FontWeight.SemiBold),
    titleSmall = base.titleSmall.p(FontWeight.Medium),
    bodyLarge = base.bodyLarge.p(),
    bodyMedium = base.bodyMedium.p(),
    bodySmall = base.bodySmall.p(),
    labelLarge = base.labelLarge.p(FontWeight.Medium),
    labelMedium = base.labelMedium.p(FontWeight.Medium),
    labelSmall = base.labelSmall.p(FontWeight.Medium).copy(letterSpacing = 0.3.sp),
)

private val KredaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Colours that carry meaning (grades, attendance, lesson changes), tuned for light and dark. */
@Immutable
data class SemanticColors(
    val excellent: Color,
    val good: Color,
    val fair: Color,
    val weak: Color,
    val bad: Color,
    val neutral: Color,
    val changed: Color,
    val accent: Color,
)

private val LightSemantic = SemanticColors(
    excellent = Color(0xFF0E8A5F), good = Color(0xFF2F7FD0), fair = Color(0xFFC98A00),
    weak = Color(0xFFE0661B), bad = Color(0xFFD03B3B), neutral = Color(0xFF7A7F86),
    changed = Color(0xFF7A4FD0), accent = Color(0xFFF4B940),
)
private val DarkSemantic = SemanticColors(
    excellent = Color(0xFF4FD39C), good = Color(0xFF7DB7F2), fair = Color(0xFFF2C14E),
    weak = Color(0xFFF79B5E), bad = Color(0xFFFF8A80), neutral = Color(0xFFA9AEB5),
    changed = Color(0xFFB79CF5), accent = Color(0xFFF4B940),
)

val LocalSemantic = staticCompositionLocalOf { LightSemantic }

@Composable
fun KredaTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val context = LocalContext.current
    val colors: ColorScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalSemantic provides if (dark) DarkSemantic else LightSemantic) {
        MaterialTheme(colorScheme = colors, typography = KredaTypography, shapes = KredaShapes) {
            // Screens sit on plain Boxes, so give text the theme's on-background colour by default.
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onBackground, content = content)
        }
    }
}
