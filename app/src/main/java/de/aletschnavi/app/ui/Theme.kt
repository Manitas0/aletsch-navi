package de.aletschnavi.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.aletschnavi.app.R

/*
 * The look of the mountain: snow, granite and moraine, with the yellow of the Swiss signposts for where you want to go.
 * The slope colours are those of the piste map; winter walks are pink, as their signs are in Switzerland.
 */

private val Snow = Color(0xFFF6F8F9)
private val Firn = Color(0xFFEBEFF2)
private val Ice = Color(0xFFE0E6EB)
private val Granite = Color(0xFF1C2430)
private val Moraine = Color(0xFF5B6673)
private val Signpost = Color(0xFFF5C400)
private val Pasture = Color(0xFF1E7F46)

private val Light = lightColorScheme(
    primary = Granite, onPrimary = Color.White,
    primaryContainer = Ice, onPrimaryContainer = Granite,
    secondary = Pasture, onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5EEDD), onSecondaryContainer = Color(0xFF0D3A20),
    tertiary = Signpost, onTertiary = Granite,
    tertiaryContainer = Color(0xFFFFEDB0), onTertiaryContainer = Color(0xFF3A2E00),
    error = Color(0xFFC62828), onError = Color.White,
    errorContainer = Color(0xFFFBDAD6), onErrorContainer = Color(0xFF5C0A04),
    background = Snow, onBackground = Granite,
    surface = Snow, onSurface = Granite,
    surfaceVariant = Firn, onSurfaceVariant = Moraine,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F3F5),
    surfaceContainer = Firn, surfaceContainerHigh = Ice, surfaceContainerHighest = Color(0xFFD5DDE3),
    outline = Color(0xFF9AA5AF), outlineVariant = Color(0xFFD0D8DE),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE8EDF1), onPrimary = Color(0xFF10161D),
    primaryContainer = Color(0xFF263241), onPrimaryContainer = Color(0xFFE8EDF1),
    secondary = Color(0xFF63CF8F), onSecondary = Color(0xFF00391C),
    secondaryContainer = Color(0xFF124D2C), onSecondaryContainer = Color(0xFFCDEFD9),
    tertiary = Signpost, onTertiary = Granite,
    tertiaryContainer = Color(0xFF4A3B00), onTertiaryContainer = Color(0xFFFFE89A),
    error = Color(0xFFFF8A80), onError = Color(0xFF450A04),
    errorContainer = Color(0xFF7A1D16), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF10161D), onBackground = Color(0xFFE8EDF1),
    surface = Color(0xFF10161D), onSurface = Color(0xFFE8EDF1),
    surfaceVariant = Color(0xFF1C2530), onSurfaceVariant = Color(0xFFA3AFBA),
    surfaceContainerLowest = Color(0xFF0B1016), surfaceContainerLow = Color(0xFF141B23),
    surfaceContainer = Color(0xFF18202A), surfaceContainerHigh = Color(0xFF212B37), surfaceContainerHighest = Color(0xFF2A3542),
    outline = Color(0xFF5D6975), outlineVariant = Color(0xFF2E3946),
)

/** Colours of the mountain itself, beside the scheme: slope levels, lines of lifts, trains and walks. */
@Immutable
data class Trail(
    val blue: Color, val red: Color, val black: Color, val route: Color,
    val lift: Color, val train: Color, val walk: Color, val open: Color, val soon: Color,
)

private val LightTrail = Trail(
    blue = Color(0xFF1F5FD0), red = Color(0xFFD7263D), black = Granite, route = Color(0xFFE07B00),
    lift = Color(0xFF6A7581), train = Color(0xFF8A949E), walk = Color(0xFFD6338A), open = Pasture, soon = Color(0xFFB86E00),
)
private val DarkTrail = Trail(
    blue = Color(0xFF6FA0FF), red = Color(0xFFFF7B86), black = Color(0xFFE8EDF1), route = Color(0xFFFFB45C),
    lift = Color(0xFFA3AFBA), train = Color(0xFF8A949E), walk = Color(0xFFFF7DBE), open = Color(0xFF63CF8F), soon = Color(0xFFFFB45C),
)

val LocalTrail = staticCompositionLocalOf { LightTrail }

object LevelColors {
    @Composable
    fun color(level: String?): Color {
        val t = LocalTrail.current
        return when (level) {
            "blau" -> t.blue
            "rot" -> t.red
            "schwarz" -> t.black
            "Skiroute" -> t.route
            else -> MaterialTheme.colorScheme.outline
        }
    }
}

/** Barlow: a grotesque from the lettering of road and trail signs, legible in the glare of the snow. */
val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

/** Figures of equal width, so that times stand in a column like on a departure board. */
val Tabular = TextStyle(fontFeatureSettings = "tnum")

private val AppType: Typography = Typography().let { t ->
    fun TextStyle.b(size: Int? = null, weight: FontWeight? = null, line: Int? = null) = copy(
        fontFamily = Barlow,
        fontSize = size?.sp ?: fontSize,
        fontWeight = weight ?: fontWeight,
        lineHeight = line?.sp ?: lineHeight,
        letterSpacing = 0.sp,
    )
    Typography(
        displayLarge = t.displayLarge.b(weight = FontWeight.SemiBold),
        displayMedium = t.displayMedium.b(weight = FontWeight.SemiBold),
        displaySmall = t.displaySmall.b(size = 40, weight = FontWeight.SemiBold, line = 44),
        headlineLarge = t.headlineLarge.b(weight = FontWeight.SemiBold),
        headlineMedium = t.headlineMedium.b(size = 30, weight = FontWeight.SemiBold, line = 34),
        headlineSmall = t.headlineSmall.b(size = 24, weight = FontWeight.SemiBold, line = 28),
        titleLarge = t.titleLarge.b(size = 22, weight = FontWeight.SemiBold, line = 26),
        titleMedium = t.titleMedium.b(size = 18, weight = FontWeight.SemiBold, line = 23),
        titleSmall = t.titleSmall.b(size = 15, weight = FontWeight.SemiBold, line = 20),
        bodyLarge = t.bodyLarge.b(size = 17, line = 23),
        bodyMedium = t.bodyMedium.b(size = 15, line = 20),
        bodySmall = t.bodySmall.b(size = 13, line = 17),
        labelLarge = t.labelLarge.b(size = 15, weight = FontWeight.SemiBold, line = 20),
        labelMedium = t.labelMedium.b(size = 13, weight = FontWeight.Medium, line = 16),
        labelSmall = t.labelSmall.b(size = 12, weight = FontWeight.Medium, line = 15),
    )
}

@Composable
fun AletschTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    androidx.compose.runtime.CompositionLocalProvider(LocalTrail provides if (dark) DarkTrail else LightTrail) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppType, content = content)
    }
}
