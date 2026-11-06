package com.banshee.android.ui.rescuer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.core.seismic.TriagePacketResult
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeRed

/**
 * Pantalla del modo rescatista.
 *
 * El rescatista presiona físicamente el teléfono contra los escombros —
 * el acelerómetro MEMS actúa como geófono de contacto. La UI muestra
 * el nivel de señal sísmica en tiempo real y los paquetes de triaje
 * demodulados de las víctimas detectadas.
 *
 * INSTRUCCIÓN DE USO:
 * "Apoya el teléfono sobre la estructura de concreto o varilla expuesta
 *  y mantén presionado con firmeza."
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
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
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
            Text(
                text = "🔍 MODO RESCATISTA",
                fontWeight = FontWeight.Bold,
                color = BansheeAmber
            )
        }

        // Visualizador de señal sísmica en tiempo real
        SeismicSignalVisualizer(
            signalLevel = uiState.currentSignalLevel,
            isListening = uiState.isListening,
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        )

        // Instrucción de uso
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (!uiState.isListening)
                    "Presiona INICIAR ESCUCHA\nluego apoya el teléfono firmemente\nsobre la estructura de escombros"
                else
                    "📱 Mantén el teléfono presionado\ncontra el concreto o varilla\nexpuesta",
                modifier = Modifier.padding(16.dp),
                textAlign = TextAlign.Center,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )
        }

        // Lista de víctimas detectadas
        if (uiState.detectedVictims.isNotEmpty()) {
            Text(
                text = "VÍCTIMAS DETECTADAS",
                fontWeight = FontWeight.Bold,
                color = BansheeRed,
                fontSize = 13.sp,
                letterSpacing = 2.sp
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.detectedVictims.takeLast(3).forEachIndexed { idx, packet ->
                    VictimCard(index = idx + 1, packet = packet)
                }
            }
        }

        // Botón de escucha
        Button(
            onClick = {
                if (uiState.isListening) viewModel.stopListening()
                else viewModel.startListening()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.isListening) MaterialTheme.colorScheme.surface
                                 else BansheeAmber
            )
        ) {
            Text(
                text = if (uiState.isListening) "■  DETENER GEÓFONO" else "▶  INICIAR ESCUCHA",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (uiState.isListening) BansheeAmber
                        else MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

/**
 * Visualizador de osciloscopio sísmico — muestra la señal del acelerómetro
 * en tiempo real como una forma de onda.
 */
@Composable
fun SeismicSignalVisualizer(
    signalLevel: Float,
    isListening: Boolean,
    modifier: Modifier = Modifier
) {
    val color = if (isListening) BansheeAmber else Color.Gray.copy(alpha = 0.3f)

    Canvas(modifier = modifier) {
        val width  = size.width
        val height = size.height
        val midY   = height / 2f

        // Línea base
        drawLine(
            color = color.copy(alpha = 0.3f),
            start = Offset(0f, midY),
            end   = Offset(width, midY),
            strokeWidth = 1f
        )

        if (isListening && signalLevel > 0f) {
            // Amplitud de la señal (escalada)
            val amplitude = (signalLevel * height * 0.4f).coerceAtMost(height * 0.45f)

            // Representación simplificada de la forma de onda del chirp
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
                    end   = Offset(x2, y2),
                    strokeWidth = 2f
                )
            }
        }
    }
}

/**
 * Tarjeta de víctima detectada con nivel de prioridad y estado de triaje.
 */
@Composable
fun VictimCard(index: Int, packet: TriagePacketResult) {
    val priorityColor = when {
        packet.signalStrength > 10 -> BansheeRed
        packet.signalStrength > 0  -> BansheeAmber
        else                       -> BansheeGreen
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = priorityColor.copy(alpha = 0.15f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "VÍCTIMA #$index",
                    fontWeight = FontWeight.Bold,
                    color = priorityColor,
                    fontSize = 13.sp
                )
                Text(
                    text = "SNR: ${"%.1f".format(packet.signalStrength)} dB",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Text(
                text = "${packet.rawBytes.size} bytes",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
            )
        }
    }
}
