package de.aletschnavi.app.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import de.aletschnavi.app.platform.readAsset

/** Archivo: a grotesque in the line of the Swiss posters and timetables, with figures that stand in columns. */
val Archivo: FontFamily = runCatching {
    FontFamily(
        Font("Archivo-Regular", readAsset(null, "archivo_regular.ttf"), FontWeight.Normal),
        Font("Archivo-Medium", readAsset(null, "archivo_medium.ttf"), FontWeight.Medium),
        Font("Archivo-SemiBold", readAsset(null, "archivo_semibold.ttf"), FontWeight.SemiBold),
        Font("Archivo-Bold", readAsset(null, "archivo_bold.ttf"), FontWeight.Bold),
    )
}.getOrDefault(FontFamily.Default)
