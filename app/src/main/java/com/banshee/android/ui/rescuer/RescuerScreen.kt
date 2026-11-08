package com.banshee.android.ui.rescuer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.R
import com.banshee.android.data.firebase.DetectedVictim
import com.banshee.android.ui.components.BansheeCard
import com.banshee.android.ui.components.BansheeIcons
import com.banshee.android.ui.components.EmptyState
import com.banshee.android.ui.components.MetricRow
import com.banshee.android.ui.components.PriorityChip
import com.banshee.android.ui.components.PrimaryButton
import com.banshee.android.ui.components.RescueStatusChip
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeRed
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Pantalla del modo rescatista con mapa compartido de víctimas.
 *
 * El rescatista presiona el teléfono contra los escombros (acelerómetro =
 * geófono de contacto). Las víctimas detectadas se decodifican y suben a
 * Firestore, visibles en tiempo real para todos los equipos de rescate,
 * ordenadas por prioridad de triaje.
 *
 * Tono técnico: retícula de datos en tipografía monoespaciada, chips de estado
 * y métricas, pensado para lectura rápida por personal de rescate.
 */
@Composable
fun RescuerScreen(
    onBack: () -> Unit,
    viewModel: RescuerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Micro-animación de entrada sobria del encabezado técnico
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = BansheeSpacing.lg)
            .padding(top = BansheeSpacing.lg)
    ) {
        // Encabezado
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(400)) +
                slideInVertically(tween(400)) { -it / 4 }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    viewModel.stopListening()
                    onBack()
                }) {
                    Icon(
                        imageVector = BansheeIcons.Back,
                        contentDescription = stringResource(R.string.nav_back),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(BansheeSpacing.xs))
                    Text(stringResource(R.string.nav_back), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = BansheeIcons.Search,
                        contentDescription = null,
                        tint = BansheeAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(BansheeSpacing.sm))
                    Text(stringResource(R.string.rescuer_mode_title), fontWeight = FontWeight.Bold, color = BansheeAmber)
                }
            }
        }

        Spacer(Modifier.height(BansheeSpacing.md))

        // Visualizador de señal sísmica
        SeismicSignalVisualizer(
            signalLevel = uiState.currentSignalLevel,
            isListening = uiState.isListening,
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
        )

        Spacer(Modifier.height(BansheeSpacing.sm))

        // Botón de escucha
        PrimaryButton(
            text = if (uiState.isListening) stringResource(R.string.rescuer_button_stop)
                   else stringResource(R.string.rescuer_button_start),
            onClick = {
                if (uiState.isListening) viewModel.stopListening()
                else viewModel.startListening()
            },
            icon = if (uiState.isListening) BansheeIcons.Stop else BansheeIcons.Play,
            containerColor = if (uiState.isListening) MaterialTheme.colorScheme.surface
                             else BansheeAmber,
            contentColor = if (uiState.isListening) BansheeAmber
                           else MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        )

        Spacer(Modifier.height(BansheeSpacing.md))

        // Encabezado del mapa compartido
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.rescuer_victim_map),
                fontWeight = FontWeight.Bold,
                color = BansheeRed,
                fontSize = 13.sp,
                letterSpacing = 2.sp
            )
            Text(
                text = stringResource(R.string.rescuer_detected_count, uiState.sharedVictims.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }

        Spacer(Modifier.height(BansheeSpacing.sm))

        // Lista priorizada de víctimas del mapa compartido
        if (uiState.sharedVictims.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    icon = if (uiState.isListening) BansheeIcons.Search else BansheeIcons.NoSignal,
                    title = if (uiState.isListening) stringResource(R.string.rescuer_empty_listening_title)
                            else stringResource(R.string.rescuer_empty_idle_title),
                    description = if (uiState.isListening)
                        stringResource(R.string.rescuer_empty_listening_body)
                    else
                        stringResource(R.string.rescuer_empty_idle_body)
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(BansheeSpacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                items(uiState.sharedVictims, key = { it.id }) { victim ->
                    VictimMapCard(
                        victim = victim,
                        onAdvanceStatus = {
                            viewModel.advanceVictimStatus(victim.id, victim.status)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Tarjeta de víctima en el mapa compartido, con prioridad, estado de rescate
 * y botón para avanzar el estado (LOCATED → RESCUING → RESCUED).
 */
@Composable
private fun VictimMapCard(
    victim: DetectedVictim,
    onAdvanceStatus: () -> Unit
) {
    val priorityColor = when (victim.priority) {
        "RED"    -> BansheeRed
        "YELLOW" -> BansheeAmber
        "GREEN"  -> BansheeGreen
        "BLACK"  -> Color(0xFF8E8E93)
        else     -> BansheeAmber
    }

    BansheeCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = priorityColor.copy(alpha = 0.15f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                PriorityChip(priority = victim.priority)
                Spacer(Modifier.height(BansheeSpacing.xs))
                MetricRow(
                    label = stringResource(R.string.rescuer_metric_status),
                    value = if (victim.conscious) stringResource(R.string.rescuer_status_conscious)
                            else stringResource(R.string.rescuer_status_unresponsive)
                )
                MetricRow(
                    label = stringResource(R.string.rescuer_metric_snr),
                    value = "${"%.1f".format(victim.signalSnrDb)} dB"
                )
                victim.location?.let {
                    MetricRow(
                        label = stringResource(R.string.rescuer_metric_position),
                        value = "${"%.4f".format(it.latitude)}, ${"%.4f".format(it.longitude)}"
                    )
                }
            }

            Spacer(Modifier.width(BansheeSpacing.sm))

            // Estado + botón de avance
            RescueStatusControl(status = victim.status, onClick = onAdvanceStatus)
        }
    }
}

/**
 * Control de estado del rescate: chip final no clickeable en RESCUED, o botón
 * de avance en el resto de fases.
 */
@Composable
private fun RescueStatusControl(status: String, onClick: () -> Unit) {
    if (status == "RESCUED") {
        // Estado final — no clickeable
        RescueStatusChip(status = status)
    } else {
        val (label, color) = when (status) {
            "LOCATED"  -> stringResource(R.string.rescuer_action_located) to BansheeRed
            "RESCUING" -> stringResource(R.string.rescuer_action_rescuing) to BansheeAmber
            else       -> status to BansheeAmber
        }
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = color),
            contentPadding = PaddingValues(
                horizontal = BansheeSpacing.md,
                vertical = BansheeSpacing.xs
            ),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.height(36.dp)
        ) {
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Visualizador de osciloscopio sísmico — señal del acelerómetro en tiempo real.
 */
@Composable
fun SeismicSignalVisualizer(
    signalLevel: Float,
    isListening: Boolean,
    modifier: Modifier = Modifier
) {
    val color = if (isListening) BansheeAmber else Color.Gray.copy(alpha = 0.3f)

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val midY = height / 2f

        drawLine(
            color = color.copy(alpha = 0.3f),
            start = Offset(0f, midY),
            end = Offset(width, midY),
            strokeWidth = 1f
        )

        if (isListening && signalLevel > 0f) {
            val amplitude = (signalLevel * height * 0.4f).coerceAtMost(height * 0.45f)
            val segments = 60
            for (i in 0 until segments) {
                val x1 = (i.toFloat() / segments) * width
                val x2 = ((i + 1).toFloat() / segments) * width
                val phase = (i.toFloat() / segments) * Math.PI * 8
                val y1 = midY - amplitude * Math.sin(phase).toFloat()
                val y2 = midY - amplitude * Math.sin(phase + Math.PI / segments * 8).toFloat()
                drawLine(
                    color = color,
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = 2f
                )
            }
        }
    }
}
