package com.banshee.android.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.banshee.android.R

/**
 * Tipografías de marca de la pantalla de inicio. Ambas con licencia SIL OFL 1.1
 * (texto en docs/licencias/).
 *
 *  - Orbitron: título y botones de modo. Es una fuente variable (eje de peso
 *    400-900): se piden 700, 800 y 900 con el mismo archivo.
 *  - Rajdhani Bold: subtítulo, textos de apoyo y enlaces.
 */
@OptIn(ExperimentalTextApi::class)
val OrbitronFamily = FontFamily(
    Font(R.font.orbitron, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.orbitron, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
    Font(R.font.orbitron, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900)))
)

val RajdhaniFamily = FontFamily(Font(R.font.rajdhani_bold, FontWeight.Bold))
