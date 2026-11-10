package com.banshee.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.banshee.android.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Fondo de marca. Todas las pantallas llevan los colores de fondo (noche violeta casi
 * negra) y la niebla morada de la imagen. Solo la pantalla de inicio y la de arranque
 * suman las telarañas de las esquinas y las chispas ([decorated] = true); en las demás
 * pantallas no hay telarañas, ni globo, ni chispas.
 *
 * Fijo, sin animación. La niebla son dos franjas de la imagen original (píxeles reales,
 * recortadas con `tools/hero-art/export-fog.js`), una por lado.
 */
@Composable
fun BrandBackdrop(modifier: Modifier = Modifier, decorated: Boolean = true) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Colores de fondo: casi negro arriba, igual que el borde del cartel, para que se
        // fundan sin que se note un rectángulo.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.verticalGradient(
                    0f to Color(0xFF06010F), 0.45f to Color(0xFF04010C), 1f to Color(0xFF080112)
                )
            )
        }

        // Niebla: cada franja mide el alto de la pantalla; la parte que sobra sale por el
        // lado contrario y se pierde. Su borde interior ya viene difuminado.
        val fogWidth = maxHeight * FOG_ASPECT
        Image(
            painter = painterResource(R.drawable.fog_left),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.align(Alignment.CenterStart).requiredSize(fogWidth, maxHeight)
        )
        Image(
            painter = painterResource(R.drawable.fog_right),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.align(Alignment.CenterEnd).requiredSize(fogWidth, maxHeight)
        )

        if (decorated) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Chispas naranjas y violetas por todo el espacio (mismas posiciones siempre)
                val rnd = Random(SPARK_SEED)
                repeat(SPARK_COUNT) {
                    val c = Offset(rnd.nextFloat() * w, rnd.nextFloat() * h)
                    val orange = rnd.nextFloat() < 0.65f
                    val color = if (orange) Color(0xFFFF8A2B) else Color(0xFFB07CFF)
                    val r = (0.5f + rnd.nextFloat() * 1.1f).dp.toPx()
                    val a = 0.35f + rnd.nextFloat() * 0.55f
                    if (rnd.nextFloat() < 0.25f) drawCircle(color.copy(alpha = 0.10f * a), r * 4f, c)
                    drawCircle(color.copy(alpha = a), r, c)
                }

                // Telarañas. Las de abajo van más tenues para no pelear con el pie de página.
                val web = 118.dp.toPx()
                drawWeb(Offset(0f, 0f), 1f, 1f, web, 1f)
                drawWeb(Offset(w, 0f), -1f, 1f, web, 1f)
                drawWeb(Offset(0f, h), 1f, -1f, web, 0.4f)
                drawWeb(Offset(w, h), -1f, -1f, web, 0.4f)
            }
        }
    }
}

private const val FOG_ASPECT = 320f / 875f   // ancho / alto de las franjas de niebla
private const val SPARK_SEED = 20261109
private const val SPARK_COUNT = 70

/**
 * Telaraña de una esquina: 7 hilos radiales y 6 anillos que se hunden hacia la
 * esquina. [dirX] y [dirY] (±1) la voltean para las otras tres esquinas.
 */
private fun DrawScope.drawWeb(corner: Offset, dirX: Float, dirY: Float, sizePx: Float, alpha: Float) {
    val n = 7
    val unit = sizePx / 120f   // el dibujo base mide 120 unidades
    val quarter = (PI / 2).toFloat()
    fun point(r: Float, i: Float) = Offset(r * cos(i / (n - 1) * quarter), r * sin(i / (n - 1) * quarter))

    val path = Path()
    for (i in 0 until n) {
        val p = point(118f, i.toFloat())
        path.moveTo(0f, 0f)
        path.lineTo(p.x, p.y)
    }
    for (r in floatArrayOf(16f, 30f, 47f, 68f, 92f, 118f)) {
        val first = point(r, 0f)
        path.moveTo(first.x, first.y)
        for (j in 1 until n) {
            val a = (j - 0.5f) / (n - 1) * quarter
            val p = point(r, j.toFloat())
            path.quadraticTo(r * 0.84f * cos(a), r * 0.84f * sin(a), p.x, p.y)
        }
    }
    withTransform({
        translate(corner.x, corner.y)
        scale(dirX * unit, dirY * unit, pivot = Offset.Zero)
    }) {
        drawPath(
            path = path,
            color = Color(0xFFC8A0FF).copy(alpha = 0.34f * alpha),
            style = Stroke(width = 0.7.dp.toPx() / unit)
        )
    }
}
