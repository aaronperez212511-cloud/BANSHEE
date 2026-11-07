package com.banshee.android.ui.simulation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.core.seismic.PipelineReport
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeRed

/**
 * Pantalla del modo simulación.
 *
 * Valida el pipeline DSP completo sin hardware, modelando la propagación
 * sísmica en escombros (atenuación por frecuencia, multitrayecto, ruido).
 * Demuestra visualmente que el CSS + filtro adaptado recupera la señal
 * incluso con SNR negativo, donde FSK convencional fallaría.
 */
@Composable
fun SimulationScreen(
    onBack: () -> Unit,
    viewModel: SimulationViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    var depthMeters by remember { mutableFloatStateOf(5f) }
    var hasRebarMesh by remember { mutableStateOf(false) }
    var noiseSnrDb by remember { mutableFloatStateOf(-6f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("← Volver", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
            Text("🧪 SIMULACIÓN DSP", fontWeight = FontWeight.Bold, color = BansheeGreen)
        }

        Spacer(Modifier.height(16.dp))

        // Controles de parámetros del canal
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Profundidad de escombros: ${depthMeters.toInt()} m", fontSize = 13.sp)
                Slider(
                    value = depthMeters,
                    onValueChange = { depthMeters = it },
                    valueRange = 1f..15f,
                    colors = SliderDefaults.colors(thumbColor = BansheeAmber, activeTrackColor = BansheeAmber)
                )

                Text("Ruido de fondo: ${noiseSnrDb.toInt()} dB SNR", fontSize = 13.sp)
                Slider(
                    value = noiseSnrDb,
                    onValueChange = { noiseSnrDb = it },
                    valueRange = -15f..6f,
                    colors = SliderDefaults.colors(thumbColor = BansheeAmber, activeTrackColor = BansheeAmber)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = hasRebarMesh,
                        onCheckedChange = { hasRebarMesh = it },
                        colors = CheckboxDefaults.colors(checkedColor = BansheeRed)
                    )
                    Text("Malla de acero (jaula de Faraday)", fontSize = 13.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { viewModel.runSimulation(depthMeters.toDouble(), hasRebarMesh, noiseSnrDb.toDouble()) },
                enabled = !state.isRunning,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = BansheeGreen)
            ) {
                Text("▶ Simular", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { viewModel.runDepthSweep(hasRebarMesh) },
                enabled = !state.isRunning,
                modifier = Modifier.weight(1f)
            ) {
                Text("📊 Barrido")
            }
        }

        Spacer(Modifier.height(16.dp))

        if (state.isRunning) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BansheeGreen)
            }
        }

        // Resultado de simulación individual
        state.lastReport?.let { report ->
            SimulationResultCard(report)
        }

        // Curva de barrido de profundidad
        if (state.sweepReports.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("CURVA DE RENDIMIENTO", fontWeight = FontWeight.Bold, color = BansheeGreen, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            DepthSweepChart(state.sweepReports)
        }
    }
}

@Composable
private fun SimulationResultCard(report: PipelineReport) {
    val resultColor = if (report.success) BansheeGreen else BansheeRed

    Card(
        colors = CardDefaults.cardColors(containerColor = resultColor.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = if (report.success) "✅ SEÑAL RECUPERADA" else "❌ SEÑAL PERDIDA",
                color = resultColor,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(8.dp))
            MetricRow("Preámbulo Barker", if (report.barkerDetected) "Detectado ✓" else "No detectado ✗")
            MetricRow("Atenuación", "${"%.1f".format(report.attenuationDb)} dB")
            MetricRow("SNR del canal", "${"%.1f".format(report.snrDb)} dB")
            MetricRow("Tasa error de bits", "${"%.1f".format(report.bitErrorRate * 100)}%")
            MetricRow("Profundidad", "${report.rubbleDepthMeters.toInt()} m" +
                if (report.hasRebarMesh) " + malla" else "")
            report.decodedTriage?.let {
                MetricRow("Triaje decodificado", it.priority.label)
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Gráfica de la tasa de éxito vs profundidad de escombros.
 */
@Composable
private fun DepthSweepChart(reports: List<PipelineReport>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().height(200.dp)
    ) {
        Canvas(Modifier.fillMaxSize().padding(16.dp)) {
            val w = size.width
            val h = size.height
            val maxDepth = reports.size.toFloat()

            // Eje
            drawLine(BansheeGreen.copy(alpha = 0.3f), Offset(0f, h), Offset(w, h), 1f)
            drawLine(BansheeGreen.copy(alpha = 0.3f), Offset(0f, 0f), Offset(0f, h), 1f)

            // Barras de éxito/fallo por profundidad
            val barWidth = w / maxDepth
            reports.forEachIndexed { i, report ->
                val x = i * barWidth
                val color = if (report.success) BansheeGreen else BansheeRed
                // Altura proporcional al SNR (normalizado para visualización)
                val normHeight = ((report.snrDb.toFloat() + 20f) / 30f).coerceIn(0.1f, 1f)
                drawRect(
                    color = color.copy(alpha = 0.7f),
                    topLeft = Offset(x + barWidth * 0.15f, h - h * normHeight),
                    size = androidx.compose.ui.geometry.Size(barWidth * 0.7f, h * normHeight)
                )
            }
        }
    }
    Text(
        "Verde = recuperada · Rojo = perdida · Altura = SNR · Eje X = profundidad (1–15 m)",
        fontSize = 10.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
        modifier = Modifier.padding(top = 4.dp)
    )
}
