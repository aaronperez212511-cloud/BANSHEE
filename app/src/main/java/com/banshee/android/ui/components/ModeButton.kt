package com.banshee.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.banshee.android.ui.theme.BansheeInkOnOrange
import com.banshee.android.ui.theme.BansheeOrange
import com.banshee.android.ui.theme.BansheeViolet
import com.banshee.android.ui.theme.BansheeVioletHi
import com.banshee.android.ui.theme.OrbitronFamily
import com.banshee.android.ui.theme.RajdhaniFamily

/** Jerarquía visual de un botón de modo. */
enum class ModeButtonStyle {
    /** Acción principal: relleno naranja con texto oscuro. */
    Filled,

    /** Acción secundaria: contorno violeta. */
    Outlined
}

/**
 * Botón grande de modo (baliza, rescatista) de la pantalla de inicio: ícono,
 * título en Orbitron y una línea de apoyo. Crece si el usuario sube el tamaño
 * de letra del sistema.
 */
@Composable
fun ModeButton(
    title: String,
    hint: String,
    icon: ImageVector,
    style: ModeButtonStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cornerRadius = 12.dp
    val shape = RoundedCornerShape(cornerRadius)
    val filled = style == ModeButtonStyle.Filled
    val fill: Brush = if (filled) {
        Brush.verticalGradient(listOf(Color(0xFFFF6A1A), Color(0xFFE64A00)))
    } else {
        SolidColor(BansheeViolet.copy(alpha = 0.12f))
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .outerGlow(
                color = if (filled) BansheeOrange else BansheeViolet,
                alpha = if (filled) 0.42f else 0.28f,
                radius = 18.dp,
                cornerRadius = cornerRadius
            ),
        shape = shape,
        color = Color.Transparent,
        contentColor = if (filled) BansheeInkOnOrange else BansheeVioletHi,
        border = if (filled) null else BorderStroke(1.5.dp, BansheeViolet)
    ) {
        Row(
            modifier = Modifier
                .background(fill)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(30.dp))
            Column {
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = OrbitronFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        lineHeight = 18.sp,
                        letterSpacing = 0.09.em
                    )
                )
                Text(
                    text = hint,
                    style = TextStyle(
                        fontFamily = RajdhaniFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 0.03.em
                    ),
                    modifier = Modifier.padding(top = 3.dp).alpha(0.92f)
                )
            }
        }
    }
}

/**
 * Resplandor que solo se pinta FUERA del botón. La sombra de elevación del
 * sistema se vería a través de un botón translúcido y dejaría un rectángulo
 * oscuro adentro; además no tiene color antes de Android 9.
 *
 * Varias capas concéntricas con poca opacidad dan el efecto de desenfoque: a
 * [radius] del borde ya no queda nada.
 */
private fun Modifier.outerGlow(color: Color, alpha: Float, radius: Dp, cornerRadius: Dp): Modifier =
    drawBehind {
        val reach = radius.toPx()
        val corner = cornerRadius.toPx()
        val body = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner)))
        }
        val layers = 7
        clipPath(body, clipOp = ClipOp.Difference) {
            for (i in layers downTo 1) {
                val grow = reach * i / layers
                drawRoundRect(
                    color = color.copy(alpha = alpha * 1.3f / layers),
                    topLeft = Offset(-grow, -grow),
                    size = Size(size.width + 2 * grow, size.height + 2 * grow),
                    cornerRadius = CornerRadius(corner + grow)
                )
            }
        }
    }
