package de.aletschnavi.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.aletschnavi.app.R

/*
 * The look of a Swiss signpost and timetable: white paper, black type, hairlines, and the yellow of the hiking
 * signposts for where you want to go. Colour only where it means something: the levels of the runs, open or closed,
 * your route; winter walks are pink, as their signs are in Switzerland.
 */

/** The yellow of the Swiss signposts: the goal, the way there. Black type on it, as on the signs. */
val SignYellow = Color(0xFFFFCC00)

private val Paper = Color.White
private val Ink = Color.Black
private val Granite = Color(0xFF5A646E)
private val Firn = Color(0xFFF1F3F5)
private val Hairline = Color(0xFFDDE2E6)
private val Pasture = Color(0xFF00804A)

private val Light = lightColorScheme(
    primary = Ink, onPrimary = Paper,
    primaryContainer = Firn, onPrimaryContainer = Ink,
    secondary = Pasture, onSecondary = Paper,
    secondaryContainer = Color(0xFFE2F2E9), onSecondaryContainer = Color(0xFF003D22),
    tertiary = SignYellow, onTertiary = Ink,
    tertiaryContainer = Color(0xFFFFF4CC), onTertiaryContainer = Color(0xFF3D3000),
    error = Color(0xFFD52B1E), onError = Paper,
    errorContainer = Color(0xFFFDE8E6), onErrorContainer = Color(0xFF5C0A04),
    background = Paper, onBackground = Ink,
    surface = Paper, onSurface = Ink, surfaceTint = Paper,
    surfaceVariant = Firn, onSurfaceVariant = Granite,
    surfaceContainerLowest = Paper, surfaceContainerLow = Color(0xFFF7F8F9),
    surfaceContainer = Firn, surfaceContainerHigh = Color(0xFFE8EBEE), surfaceContainerHighest = Hairline,
    outline = Color(0xFF8E979F), outlineVariant = Hairline,
)

private val Dark = darkColorScheme(
    primary = Paper, onPrimary = Ink,
    primaryContainer = Color(0xFF1C1F22), onPrimaryContainer = Paper,
    secondary = Color(0xFF4CC38A), onSecondary = Color(0xFF00391C),
    secondaryContainer = Color(0xFF123D27), onSecondaryContainer = Color(0xFFCDEFD9),
    tertiary = SignYellow, onTertiary = Ink,
    tertiaryContainer = Color(0xFF3D3100), onTertiaryContainer = Color(0xFFFFE89A),
    error = Color(0xFFFF6B5E), onError = Color(0xFF450A04),
    errorContainer = Color(0xFF5E1610), onErrorContainer = Color(0xFFFFDAD6),
    background = Ink, onBackground = Paper,
    surface = Ink, onSurface = Paper, surfaceTint = Ink,
    surfaceVariant = Color(0xFF1C1F22), onSurfaceVariant = Color(0xFFA3ACB4),
    surfaceContainerLowest = Ink, surfaceContainerLow = Color(0xFF0F1113),
    surfaceContainer = Color(0xFF16181B), surfaceContainerHigh = Color(0xFF1F2226), surfaceContainerHighest = Color(0xFF2A2E33),
    outline = Color(0xFF6B747C), outlineVariant = Color(0xFF2A2E33),
)

/** Colours of the mountain itself, beside the scheme: slope levels, lines of lifts, trains and walks. */
@Immutable
data class Trail(
    val blue: Color, val red: Color, val black: Color, val route: Color,
    val lift: Color, val train: Color, val walk: Color, val open: Color, val soon: Color,
)

private val LightTrail = Trail(
    blue = Color(0xFF1F5FD0), red = Color(0xFFD52B1E), black = Ink, route = Color(0xFFE07B00),
    lift = Ink, train = Granite, walk = Color(0xFFD6338A), open = Pasture, soon = Color(0xFFB36A00),
)
private val DarkTrail = Trail(
    blue = Color(0xFF6FA0FF), red = Color(0xFFFF6B5E), black = Paper, route = Color(0xFFFFB45C),
    lift = Paper, train = Color(0xFFA3ACB4), walk = Color(0xFFFF7DBE), open = Color(0xFF4CC38A), soon = Color(0xFFFFB45C),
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

/** Archivo: a grotesque in the line of the Swiss posters and timetables, with figures that stand in columns. */
val Archivo = FontFamily(
    Font(R.font.archivo_regular, FontWeight.Normal),
    Font(R.font.archivo_medium, FontWeight.Medium),
    Font(R.font.archivo_semibold, FontWeight.SemiBold),
    Font(R.font.archivo_bold, FontWeight.Bold),
)

/** Figures of equal width, so that times stand in a column like on a departure board. */
val Tabular = TextStyle(fontFeatureSettings = "tnum")

private val AppType: Typography = Typography().let { t ->
    fun TextStyle.a(size: Int, weight: FontWeight, line: Int, tracking: Float = 0f) = copy(
        fontFamily = Archivo, fontSize = size.sp, fontWeight = weight, lineHeight = line.sp, letterSpacing = tracking.sp,
    )
    Typography(
        displayLarge = t.displayLarge.a(57, FontWeight.Bold, 60, -1f),
        displayMedium = t.displayMedium.a(48, FontWeight.Bold, 52, -0.75f),
        displaySmall = t.displaySmall.a(44, FontWeight.Bold, 48, -0.75f),
        headlineLarge = t.headlineLarge.a(32, FontWeight.Bold, 36, -0.5f),
        headlineMedium = t.headlineMedium.a(28, FontWeight.Bold, 32, -0.25f),
        headlineSmall = t.headlineSmall.a(24, FontWeight.Bold, 28, -0.25f),
        titleLarge = t.titleLarge.a(20, FontWeight.Bold, 26),
        titleMedium = t.titleMedium.a(17, FontWeight.SemiBold, 22),
        titleSmall = t.titleSmall.a(15, FontWeight.SemiBold, 20),
        bodyLarge = t.bodyLarge.a(16, FontWeight.Normal, 22),
        bodyMedium = t.bodyMedium.a(15, FontWeight.Normal, 20),
        bodySmall = t.bodySmall.a(13, FontWeight.Normal, 18),
        labelLarge = t.labelLarge.a(15, FontWeight.SemiBold, 20),
        labelMedium = t.labelMedium.a(13, FontWeight.Medium, 16),
        labelSmall = t.labelSmall.a(12, FontWeight.Medium, 16),
    )
}

/** Small corners: the plates of a signpost, not pills. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

@Composable
fun AletschTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    androidx.compose.runtime.CompositionLocalProvider(LocalTrail provides if (dark) DarkTrail else LightTrail) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppType, shapes = AppShapes, content = content)
    }
}
