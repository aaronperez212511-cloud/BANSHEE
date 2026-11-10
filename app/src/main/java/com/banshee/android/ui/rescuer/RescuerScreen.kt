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
import com.banshee.android.core.triage.DecodedPacket
import com.banshee.android.core.triage.NoResponsePacket
import com.banshee.android.core.triage.TriageQuestion
import com.banshee.android.data.firebase.DetectedVictim
import com.banshee.android.ui.components.BansheeCard
import com.banshee.android.ui.components.BansheeIcons
import com.banshee.android.ui.components.EmptyState
import com.banshee.android.ui.components.MetricRow
import com.banshee.android.ui.components.PriorityChip
import com.banshee.android.ui.components.PrimaryButton
import com.banshee.android.ui.components.RescueStatusChip
import com.banshee.android.ui.components.StatusChip
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeNoResponse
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
    // Victimas decodificadas aqui primero (funcionan sin red); del mapa compartido
    // solo las que no subio este mismo telefono, para no duplicarlas.
    val localDocIds = uiState.localVictims.mapNotNull { it.sharedDocId }.toSet()
    val remoteVictims = uiState.sharedVictims.filter { it.id !in localDocIds }
    val totalVictims = uiState.localVictims.size + remoteVictims.size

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
            history = uiState.signalHistory,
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
                text = stringResource(R.string.rescuer_detected_count, totalVictims),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }

        Spacer(Modifier.height(BansheeSpacing.sm))

        // Lista priorizada de víctimas del mapa compartido
        if (totalVictims == 0) {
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
                // Mismo orden que el mapa compartido (priorityCode descendente):
                // "sin respuesta" y "dejó de responder" (4) quedan arriba de todo. Orden estable:
                // dentro de cada código, la más reciente primero.
                items(uiState.localVictims.sortedByDescending { it.packet.priorityCode }, key = { it.key }) { local ->
                    LocalVictimCard(local)
                }
                items(remoteVictims, key = { it.id }) { victim ->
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
        NoResponsePacket.PRIORITY_NAME -> BansheeNoResponse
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
                if (victim.stoppedResponding) {
                    // D1b en el mapa compartido: Firestore no guarda los minutos.
                    StatusChip(
                        label = stringResource(R.string.priority_stopped_responding_chip),
                        color = BansheeNoResponse,
                        icon = BansheeIcons.Alarm
                    )
                } else {
                    PriorityChip(priority = victim.priority)
                }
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
 * Nivel sismico en vivo: energia REAL del acelerometro en dB sobre el piso de
 * ruido, un punto cada 25 ms (ultimos 4 s). Cada simbolo OOK de una baliza
 * aparece como un escalon de 200 ms. No se dibuja ninguna onda sintetica.
 */
@Composable
fun SeismicSignalVisualizer(
    history: List<Float>,
    isListening: Boolean,
    modifier: Modifier = Modifier
) {
    val color = if (isListening) BansheeAmber else Color.Gray.copy(alpha = 0.3f)

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val baseY = height * 0.95f

        drawLine(
            color = color.copy(alpha = 0.3f),
            start = Offset(0f, baseY),
            end = Offset(width, baseY),
            strokeWidth = 1f
        )

        if (isListening && history.isNotEmpty()) {
            val n = com.banshee.android.core.seismic.SeismicReceiver.HISTORY_BINS
            val step = width / n
            val offset = n - history.size
            for (i in history.indices) {
                val x = (offset + i) * step
                val top = baseY - history[i] * height * 0.9f
                drawLine(
                    color = color,
                    start = Offset(x, baseY),
                    end = Offset(x, top),
                    strokeWidth = step.coerceAtLeast(1f)
                )
            }
        }
    }
}
/**
 * Victima decodificada por el geofono de ESTE telefono (CRC-16 valido).
 * Se muestra aunque no haya red; indica si ya se compartio en el mapa.
 */
@Composable
private fun LocalVictimCard(local: LocalVictim) {
    val packet = local.packet
    val priorityColor = when (packet) {
        is DecodedPacket.NoResponse, is DecodedPacket.StoppedResponding -> BansheeNoResponse
        is DecodedPacket.Triage -> when (packet.result.priority.name) {
            "RED"    -> BansheeRed
            "YELLOW" -> BansheeAmber
            "GREEN"  -> BansheeGreen
            "BLACK"  -> Color(0xFF8E8E93)
            else     -> BansheeAmber
        }
    }
    BansheeCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = priorityColor.copy(alpha = 0.15f)
    ) {
        when (packet) {
            is DecodedPacket.NoResponse -> {
                // Minutos medidos por la baliza; 31 es el tope de 5 bits.
                val minutes = if (packet.minutes >= NoResponsePacket.MAX_MINUTES) "${packet.minutes}+"
                              else packet.minutes.toString()
                StatusChip(
                    label = stringResource(R.string.rescuer_no_response_minutes, minutes),
                    color = BansheeNoResponse,
                    icon = BansheeIcons.Alarm
                )
                // Sin respuesta no hay estado que mostrar: no se inventa.
            }
            is DecodedPacket.StoppedResponding -> {
                // Minutos medidos desde el último golpe; 31 es el tope de 5 bits.
                val minutes = if (packet.minutes >= NoResponsePacket.MAX_MINUTES) "${packet.minutes}+"
                              else packet.minutes.toString()
                StatusChip(
                    label = stringResource(R.string.rescuer_stopped_responding_minutes, minutes),
                    color = BansheeNoResponse,
                    icon = BansheeIcons.Alarm
                )
                Spacer(Modifier.height(BansheeSpacing.xs))
                // Solo cuántas contestó: las respuestas no viajan en el paquete.
                MetricRow(
                    label = stringResource(R.string.rescuer_answered_label),
                    value = stringResource(R.string.rescuer_answered_value,
                        packet.answered, TriageQuestion.entries.size)
                )
            }
            is DecodedPacket.Triage -> {
                PriorityChip(priority = packet.result.priority.name)
                Spacer(Modifier.height(BansheeSpacing.xs))
                MetricRow(
                    label = stringResource(R.string.rescuer_metric_status),
                    value = if (packet.result.conscious) stringResource(R.string.rescuer_status_conscious)
                            else stringResource(R.string.rescuer_status_unresponsive)
                )
            }
        }
        MetricRow(
            label = stringResource(R.string.rescuer_metric_snr),
            value = if (local.snrDb.isNaN()) "-" else "${"%.1f".format(local.snrDb)} dB"
        )
        MetricRow(
            label = stringResource(R.string.rescuer_local_heard_label),
            value = stringResource(R.string.rescuer_local_heard_value, local.timesHeard)
        )
        Text(
            text = stringResource(
                when (local.sync) {
                    SyncState.PENDING     -> R.string.rescuer_local_sync_pending
                    SyncState.SYNCED      -> R.string.rescuer_local_sync_done
                    SyncState.FAILED      -> R.string.rescuer_local_sync_failed
                    SyncState.NO_LOCATION -> R.string.rescuer_local_sync_no_location
                }
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}