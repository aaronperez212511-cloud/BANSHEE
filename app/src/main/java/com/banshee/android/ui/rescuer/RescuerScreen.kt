package com.banshee.android.ui.rescuer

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.data.firebase.DetectedVictim
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeRed

/**
 * Pantalla del modo rescatista con mapa compartido de víctimas.
 *
 * El rescatista presiona el teléfono contra los escombros (acelerómetro =
 * geófono de contacto). Las víctimas detectadas se decodifican y suben a
 * Firestore, visibles en tiempo real para todos los equipos de rescate,
 * ordenadas por prioridad de triaje.
 */
@Composable
fun RescuerScreen(
    onBack: () -> Unit,
    viewModel: RescuerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp)
    ) {
        // Encabezado
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                viewModel.stopListening()
                onBack()
            }) {
                Text("← Volver", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
            Text("🔍 MODO RESCATISTA", fontWeight = FontWeight.Bold, color = BansheeAmber)
        }

        Spacer(Modifier.height(12.dp))

        // Visualizador de señal sísmica
        SeismicSignalVisualizer(
            signalLevel = uiState.currentSignalLevel,
            isListening = uiState.isListening,
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
        )

        Spacer(Modifier.height(8.dp))

        // Botón de escucha
        Button(
            onClick = {
                if (uiState.isListening) viewModel.stopListening()
                else viewModel.startListening()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.isListening) MaterialTheme.colorScheme.surface
                                 else BansheeAmber
            )
        ) {
            Text(
                text = if (uiState.isListening) "■  DETENER GEÓFONO" else "▶  INICIAR ESCUCHA",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (uiState.isListening) BansheeAmber
                        else MaterialTheme.colorScheme.onPrimary
            )
        }

        Spacer(Modifier.height(16.dp))

        // Encabezado del mapa compartido
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MAPA DE VÍCTIMAS",
                fontWeight = FontWeight.Bold,
                color = BansheeRed,
                fontSize = 13.sp,
                letterSpacing = 2.sp
            )
            Text(
                text = "${uiState.sharedVictims.size} detectadas",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }

        Spacer(Modifier.height(8.dp))

        // Lista priorizada de víctimas del mapa compartido
        if (uiState.sharedVictims.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (uiState.isListening)
                        "Escuchando...\nApoya el teléfono contra los escombros"
                    else
                        "Sin víctimas detectadas todavía",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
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

    Card(
        colors = CardDefaults.cardColors(
            containerColor = priorityColor.copy(alpha = 0.15f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .padding(end = 0.dp)
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(color = priorityColor)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = victim.priority,
                        fontWeight = FontWeight.Bold,
                        color = priorityColor,
                        fontSize = 15.sp
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (victim.conscious) "Consciente" else "Sin respuesta",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Text(
                    text = "SNR ${"%.1f".format(victim.signalSnrDb)} dB" +
                        (victim.location?.let { " · ${"%.4f".format(it.latitude)}, ${"%.4f".format(it.longitude)}" } ?: ""),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }

            // Estado + botón de avance
            StatusChip(status = victim.status, onClick = onAdvanceStatus)
        }
    }
}

/**
 * Chip de estado del rescate con acción de avance.
 */
@Composable
private fun StatusChip(status: String, onClick: () -> Unit) {
    val (label, color) = when (status) {
        "LOCATED"  -> "LOCALIZADA" to BansheeRed
        "RESCUING" -> "EN RESCATE" to BansheeAmber
        "RESCUED"  -> "RESCATADA" to BansheeGreen
        else       -> status to BansheeAmber
    }

    if (status == "RESCUED") {
        // Estado final — no clickeable
        Surface(
            color = color.copy(alpha = 0.2f),
            shape = MaterialTheme.shapes.small
        ) {
            Text(
                "✓ $label",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                color = color,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = color),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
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
