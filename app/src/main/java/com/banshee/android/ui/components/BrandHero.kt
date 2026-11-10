package com.banshee.android.ui.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.banshee.android.R
import com.banshee.android.ui.theme.BansheeBrandAmber
import com.banshee.android.ui.theme.RajdhaniFamily
import kotlin.math.pow

/**
 * Cartel de la marca: el globo, el teléfono con sus anillos, las rocas, los códigos
 * y el título BANSHEE en 3D. Son los píxeles de la imagen aprobada (recortados con
 * `tools/hero-art/export-poster.js`, ver docs/diseno/README.md), no un dibujo nuevo.
 *
 * Es una imagen fija. Lo ÚNICO que se mueve en toda la pantalla son las ondas que
 * salen del teléfono ([PhoneWaves]); el resto de la interfaz no se anima.
 *
 * El título viene dentro de la imagen, así que el nombre se declara como
 * encabezado para el lector de pantalla. El subtítulo NO viene en la imagen: lo
 * escribe [BrandSubtitle] para poder traducirlo.
 *
 * @param animateWaves false deja el cartel completamente fijo.
 */
@Composable
fun BrandHero(modifier: Modifier = Modifier, animateWaves: Boolean = rememberAnimationsEnabled()) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(POSTER_ASPECT)
            .semantics { heading() }
    ) {
        Image(
            painter = painterResource(R.drawable.hero_poster),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxSize()
        )
        if (animateWaves) PhoneWaves(Modifier.fillMaxSize())
    }
}

/** true si el usuario no apagó las animaciones del sistema (Ajustes > Accesibilidad > Quitar animaciones). */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

/** Relación ancho/alto de la imagen recortada (984 x 714 px). */
private const val POSTER_ASPECT = 984f / 714f

// ── Ondas del teléfono ──
// Medidas sobre la imagen recortada de 984 px de ancho (original: x - 296, y - 80). El telefono mide
// x 449..523 e y 248..402; las ondas salen de su centro y llegan hasta el anillo más externo del dibujo.
private const val IMAGE_WIDTH_PX = 984f
private const val PHONE_CENTER_X = 486f
private const val PHONE_CENTER_Y = 325f
private const val PHONE_LEFT = 449f
private const val PHONE_TOP = 248f
private const val PHONE_RIGHT = 523f
private const val PHONE_BOTTOM = 402f
private const val PHONE_CORNER = 14f
private const val WAVE_START_PX = 40f
private const val WAVE_END_PX = 215f
private const val WAVE_COUNT = 3
private const val WAVE_PERIOD_MS = 2600
private val WAVE_COLOR = Color(0xFFFF4A1C)

/**
 * Ondas que salen del teléfono hacia el borde del globo: tres anillos rojos que
 * nacen detrás del teléfono, avanzan rápido, frenan y se apagan, uno tras otro.
 * Se suman a la luz de la imagen (modo aditivo) para que parezcan parte de ella.
 *
 * Es la única animación de la pantalla. Solo se pinta este lienzo en cada cuadro.
 */
@Composable
private fun PhoneWaves(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "phoneWaves")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(WAVE_PERIOD_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "phoneWavePhase"
    )
    Canvas(modifier) {
        val u = size.width / IMAGE_WIDTH_PX
        val center = Offset(PHONE_CENTER_X * u, PHONE_CENTER_Y * u)
        // Las ondas nacen detrás del teléfono: su silueta se recorta
        val phone = Path().apply {
            addRoundRect(
                RoundRect(
                    PHONE_LEFT * u, PHONE_TOP * u, PHONE_RIGHT * u, PHONE_BOTTOM * u,
                    CornerRadius(PHONE_CORNER * u)
                )
            )
        }
        clipPath(phone, clipOp = ClipOp.Difference) {
            for (k in 0 until WAVE_COUNT) {
                val t = (phase.value + k.toFloat() / WAVE_COUNT) % 1f
                val travel = 1f - (1f - t) * (1f - t)                  // sale rápido y frena
                val radius = (WAVE_START_PX + (WAVE_END_PX - WAVE_START_PX) * travel) * u
                val alpha = (t / 0.12f).coerceIn(0f, 1f) * (1f - t).pow(1.5f)
                drawCircle(
                    color = WAVE_COLOR.copy(alpha = 0.30f * alpha), radius = radius, center = center,
                    style = Stroke((12f - 6f * t) * u), blendMode = BlendMode.Plus
                )
                drawCircle(
                    color = WAVE_COLOR.copy(alpha = 0.90f * alpha), radius = radius, center = center,
                    style = Stroke((4.5f - 2.5f * t) * u), blendMode = BlendMode.Plus
                )
            }
        }
    }
}

/** El título ocupa 886 de los 984 px de ancho de la imagen; en la imagen el subtítulo mide lo mismo. */
private const val TITLE_WIDTH_FRACTION = 886f / 984f

private const val REFERENCE_DP = 20f          // tamaño con el que se mide el texto
private const val TRACKING_EM = 0.09f         // separación entre letras de la imagen
private const val MIN_SIZE_DP = 14f
private const val MAX_SIZE_DP = 22f

/**
 * Subtítulo bajo el cartel: Rajdhani Bold, plano, en ámbar. Se calcula el tamaño y
 * la separación entre letras para que ocupe el mismo ancho que el título, en
 * español o en inglés, como en la imagen.
 *
 * Su tamaño no sigue la escala de letra del sistema: forma un solo bloque con el
 * título, que tampoco crece.
 */
@Composable
fun BrandSubtitle(text: String, modifier: Modifier = Modifier) {
    val upper = text.uppercase()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val targetPx = constraints.maxWidth * TITLE_WIDTH_FRACTION
        val referenceSp = with(density) { REFERENCE_DP.dp.toSp() }
        val fit = remember(upper, targetPx, density.density) {
            fitToWidth(measurer, upper, targetPx, density.density, referenceSp)
        }
        Text(
            text = upper,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontFamily = RajdhaniFamily,
                fontWeight = FontWeight.Bold,
                fontSize = with(density) { fit.sizeDp.dp.toSp() },
                letterSpacing = fit.trackingEm.em,
                color = BansheeBrandAmber
            )
        )
    }
}

private class SubtitleFit(val sizeDp: Float, val trackingEm: Float)

/**
 * Elige tamaño y separación para que [text] mida [targetPx] de ancho. Parte de la
 * separación de la imagen ([TRACKING_EM]) y solo la ajusta cuando el tamaño llega
 * a su tope o a su piso.
 */
private fun fitToWidth(
    measurer: TextMeasurer,
    text: String,
    targetPx: Float,
    density: Float,
    referenceSp: TextUnit
): SubtitleFit {
    val ref = measurer.measure(
        text = text,
        style = TextStyle(fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = referenceSp),
        softWrap = false,
        maxLines = 1
    )
    val n = text.length.coerceAtLeast(1)
    val widthPerPx = ref.size.width / (REFERENCE_DP * density)   // ancho natural por cada px de letra
    val sizePx = (targetPx / (widthPerPx + TRACKING_EM * n)).coerceIn(MIN_SIZE_DP * density, MAX_SIZE_DP * density)
    val tracking = (targetPx / sizePx - widthPerPx) / n
    return SubtitleFit(sizePx / density, tracking.coerceAtLeast(0f))
}
