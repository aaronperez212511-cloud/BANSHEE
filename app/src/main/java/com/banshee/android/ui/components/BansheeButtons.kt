package com.banshee.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Botones reutilizables de BANSHEE.
 *
 * Fundamento de diseño: unifican forma, espaciado e iconografía de acción para
 * que las llamadas a la acción se lean igual en todas las pantallas. El icono
 * guía (leading [Icon]) sustituye a los antiguos glifos de texto, dando
 * un peso visual consistente e independiente de la fuente del sistema.
 */

/**
 * Botón de acción primaria — relleno sólido con color de énfasis.
 *
 * @param icon Icono guía opcional a la izquierda del texto.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        ButtonContent(text = text, icon = icon)
    }
}

/**
 * Botón de acción secundaria — contorno sin relleno para jerarquía inferior.
 *
 * @param icon Icono guía opcional a la izquierda del texto.
 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = MaterialTheme.colorScheme.secondary
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor)
    ) {
        ButtonContent(text = text, icon = icon)
    }
}

/** Contenido común: icono guía opcional + etiqueta, con espaciado uniforme. */
@Composable
private fun ButtonContent(text: String, icon: ImageVector?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BansheeSpacing.sm)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(text = text)
    }
}
