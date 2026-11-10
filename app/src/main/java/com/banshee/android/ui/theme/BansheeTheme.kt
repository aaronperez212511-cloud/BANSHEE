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

// Marca de la pantalla de inicio. Colores medidos en la imagen del globo
// (docs/diseno/README.md). NO son colores de triaje: verde, amarillo, rojo y
// negro de prioridad no cambian y no se usan como acento.
val BansheeOrange      = Color(0xFFFF5500)  // acción principal y título
val BansheeOrangeHi    = Color(0xFFFA7A05)  // texto naranja sobre BansheeNight (7.77:1 calculado)
val BansheeBrandAmber  = Color(0xFFFFB447)  // subtítulo
val BansheeViolet      = Color(0xFF9D4EDD)  // acción secundaria y borde del globo
val BansheeVioletHi    = Color(0xFFC9A0F5)  // texto sobre violeta
val BansheeMuted       = Color(0xFFA58ACB)  // texto de apoyo sobre BansheeNight (7.02:1 calculado)
val BansheeMutedDim    = Color(0xFF8F78B3)  // pie de página sobre BansheeNight (5.45:1 calculado)
val BansheeNight       = Color(0xFF020108)  // fondo base
val BansheeInk         = Color(0xFFF3E9FF)  // texto principal
val BansheeInkOnOrange = Color(0xFF1A0600)  // texto sobre BansheeOrange (6.12:1 calculado; el blanco da 3.21:1)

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
