package com.banshee.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.banshee.android.R
import com.banshee.android.core.triage.NoResponsePacket
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeNoResponse
import com.banshee.android.ui.theme.BansheeRed
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Chip de estado por color de prioridad o de rescate.
 *
 * Fundamento de diseño: en el mapa compartido de víctimas el color codifica la
 * urgencia de triaje (RED/YELLOW/GREEN/BLACK) y la fase de rescate
 * (LOCATED/RESCUING/RESCUED). Cada chip lleva un [Icon] vectorial que refuerza
 * el significado sin depender de glifos de texto, garantizando lectura
 * inequívoca bajo estrés.
 */

/** Gris neutro para la prioridad BLACK (fallecida/no recuperable). */
private val BansheeBlack = Color(0xFF8E8E93)

/**
 * Chip genérico: icono + etiqueta sobre una superficie tintada por color.
 */
@Composable
fun StatusChip(
    label: String,
    color: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.2f),
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = BansheeSpacing.md,
                vertical = BansheeSpacing.sm
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BansheeSpacing.xs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = color,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/**
 * Chip de prioridad de triaje a partir del código de color del protocolo
 * START (RED/YELLOW/GREEN/BLACK).
 */
@Composable
fun PriorityChip(priority: String, modifier: Modifier = Modifier) {
    val (label, color, icon) = when (priority) {
        "RED"    -> Triple(stringResource(R.string.priority_red_chip), BansheeRed, BansheeIcons.Alarm)
        "YELLOW" -> Triple(stringResource(R.string.priority_yellow_chip), BansheeAmber, BansheeIcons.Alarm)
        "GREEN"  -> Triple(stringResource(R.string.priority_green_chip), BansheeGreen, BansheeIcons.Check)
        "BLACK"  -> Triple(stringResource(R.string.priority_black_chip), BansheeBlack, BansheeIcons.Cross)
        NoResponsePacket.PRIORITY_NAME ->
            Triple(stringResource(R.string.priority_no_response_chip), BansheeNoResponse, BansheeIcons.Alarm)
        else     -> Triple(priority, BansheeAmber, BansheeIcons.Alarm)
    }
    StatusChip(label = label, color = color, icon = icon, modifier = modifier)
}

/**
 * Chip de fase de rescate (LOCATED/RESCUING/RESCUED) con icono vectorial.
 */
@Composable
fun RescueStatusChip(status: String, modifier: Modifier = Modifier) {
    val (label, color, icon) = when (status) {
        "LOCATED"  -> Triple(stringResource(R.string.rescue_status_located), BansheeRed, BansheeIcons.Location)
        "RESCUING" -> Triple(stringResource(R.string.rescue_status_rescuing), BansheeAmber, BansheeIcons.Search)
        "RESCUED"  -> Triple(stringResource(R.string.rescue_status_rescued), BansheeGreen, BansheeIcons.Check)
        else       -> Triple(status, BansheeAmber, BansheeIcons.Location)
    }
    StatusChip(label = label, color = color, icon = icon, modifier = modifier)
}
