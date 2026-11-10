package com.banshee.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Tema visual de BANSHEE.
 * Paleta oscura con rojo de emergencia — diseñada para máxima legibilidad
 * bajo condiciones de estrés y pantallas dañadas.
 */

// Colores de emergencia
val BansheeRed     = Color(0xFFFF3B30)   // Alerta crítica
val BansheeAmber   = Color(0xFFFF9500)   // Alerta moderada
val BansheeGreen   = Color(0xFF30D158)   // Estado seguro
// "Sin respuesta" (D1): color propio, distinto de toda prioridad de triaje,
// porque no es una prioridad (la víctima no contestó).
val BansheeNoResponse = Color(0xFF64D2FF)
val BansheeSurface = Color(0xFF1C1C1E)   // Fondo oscuro
val BansheeOnSurf  = Color(0xFFEBEBF5)  // Texto sobre fondo oscuro

private val BansheeDarkColorScheme = darkColorScheme(
    primary       = BansheeRed,
    onPrimary     = Color.White,
    secondary     = BansheeAmber,
    onSecondary   = Color.Black,
    tertiary      = BansheeGreen,
    background    = Color(0xFF000000),
    surface       = BansheeSurface,
    onBackground  = BansheeOnSurf,
    onSurface     = BansheeOnSurf,
    error         = BansheeRed,
)

@Composable
fun BansheeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BansheeDarkColorScheme,
        typography = BansheeTypography,
        shapes = BansheeShapes,
        content = content
    )
}
