package de.aletschnavi.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Glacier blue and fir green, the colors of the widget; the slope levels as on the piste map.
private val Light = lightColorScheme(
    primary = Color(0xFF17406B), onPrimary = Color.White,
    primaryContainer = Color(0xFFD2E3F1), onPrimaryContainer = Color(0xFF0E2233),
    secondary = Color(0xFF17724A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDEBD9), onSecondaryContainer = Color(0xFF0F3D27),
    tertiaryContainer = Color(0xFFFFE6B3), onTertiaryContainer = Color(0xFF4A3200),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF3F8FC), onBackground = Color(0xFF0E2233),
    surface = Color(0xFFF3F8FC), onSurface = Color(0xFF0E2233),
    surfaceVariant = Color(0xFFE1ECF5), onSurfaceVariant = Color(0xFF3E5568),
    surfaceContainer = Color(0xFFE6F1FA), surfaceContainerHigh = Color(0xFFDCE9F4),
    outline = Color(0xFF7F95A8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9CC7F0), onPrimary = Color(0xFF0A2540),
    primaryContainer = Color(0xFF1A3A5C), onPrimaryContainer = Color(0xFFD2E3F1),
    secondary = Color(0xFF6FD6A0), onSecondary = Color(0xFF003920),
    secondaryContainer = Color(0xFF0F5236), onSecondaryContainer = Color(0xFFCDEBD9),
    tertiaryContainer = Color(0xFF5A4300), onTertiaryContainer = Color(0xFFFFE6B3),
    errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1C2B), onBackground = Color(0xFFEAF2FA),
    surface = Color(0xFF0F1C2B), onSurface = Color(0xFFEAF2FA),
    surfaceVariant = Color(0xFF243447), onSurfaceVariant = Color(0xFFAFC0CF),
    surfaceContainer = Color(0xFF16263A), surfaceContainerHigh = Color(0xFF1D2F45),
    outline = Color(0xFF5A6E82),
)

object LevelColors {
    @Composable
    fun color(level: String?): Color {
        val dark = isSystemInDarkTheme()
        return when (level) {
            "blau" -> if (dark) Color(0xFF7FB0FF) else Color(0xFF1D5FC4)
            "rot" -> if (dark) Color(0xFFFF8A80) else Color(0xFFC62828)
            "schwarz" -> if (dark) Color(0xFFEAF2FA) else Color(0xFF0E2233)
            "Skiroute" -> if (dark) Color(0xFFF5C542) else Color(0xFF9A6A00)
            else -> MaterialTheme.colorScheme.outline
        }
    }
}

@Composable
fun AletschTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
