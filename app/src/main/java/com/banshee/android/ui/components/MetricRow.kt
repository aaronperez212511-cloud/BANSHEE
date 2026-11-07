package com.banshee.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Fila de métrica etiqueta/valor para datos técnicos.
 *
 * Fundamento de diseño: en los modos técnicos (rescatista/simulación) los datos
 * del canal —SNR en dB, atenuación, tasa de error, frecuencias en Hz— se leen
 * mejor con el valor en tipografía monoespaciada (ancho fijo), de modo que las
 * cifras no salten al actualizarse en tiempo real. Un [Icon] vectorial opcional
 * sustituye a los antiguos glifos de texto para marcar éxito o fallo.
 */
@Composable
fun MetricRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueIcon: ImageVector? = null,
    valueIconTint: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = BansheeSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BansheeSpacing.xs)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge
            )
            if (valueIcon != null) {
                Icon(
                    imageVector = valueIcon,
                    contentDescription = null,
                    tint = valueIconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
