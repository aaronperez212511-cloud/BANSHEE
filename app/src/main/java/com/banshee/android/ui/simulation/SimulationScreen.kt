package com.banshee.android.ui.simulation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.R
import com.banshee.android.core.seismic.PipelineReport
import com.banshee.android.ui.components.BansheeCard
import com.banshee.android.ui.components.BansheeIcons
import com.banshee.android.ui.components.MetricRow
import com.banshee.android.ui.components.PrimaryButton
import com.banshee.android.ui.components.SecondaryButton
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeRed
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Pantalla del modo simulación.
 *
 * Valida el pipeline DSP completo sin hardware, modelando la propagación
 * sísmica en una losa (dispersión geométrica, pérdida por material, multitrayecto,
 * ruido). Demuestra visualmente si el receptor OOK + Barker-13 + CRC-16 recupera
 * la señal y a qué distancia horizontal en la losa deja de hacerlo.
 *
 * Tono técnico: controles de canal, retícula de métricas monoespaciadas y
 * gráfica de rendimiento, para análisis de ingeniería.
 */
@Composable
fun SimulationScreen(
    onBack: () -> Unit,
    viewModel: SimulationViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    var distanceMeters by remember { mutableFloatStateOf(0f) }
    var hasRebarMesh by remember { mutableStateOf(false) }
    var thicknessCm by remember { mutableFloatStateOf(15f) }

    // Micro-animación de entrada sobria del encabezado técnico
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(BansheeSpacing.lg)
    ) {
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
                TextButton(onClick = onBack) {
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
                        imageVector = BansheeIcons.Science,
                        contentDescription = null,
                        tint = BansheeGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(BansheeSpacing.sm))
                    Text(stringResource(R.string.simulation_mode_title), fontWeight = FontWeight.Bold, color = BansheeGreen)
                }
            }
        }

        Spacer(Modifier.height(BansheeSpacing.md))

        // Controles de parámetros del canal
        BansheeCard(modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.simulation_distance_label, distanceMeters.toInt()), fontSize = 13.sp)
            Slider(
                value = distanceMeters,
                onValueChange = { distanceMeters = it },
                valueRange = 0f..15f,
                steps = 14,
                colors = SliderDefaults.colors(thumbColor = BansheeAmber, activeTrackColor = BansheeAmber)
            )

            Text(stringResource(R.string.simulation_thickness_label, thicknessCm.toInt()), fontSize = 13.sp)
            Slider(
                value = thicknessCm,
                onValueChange = { thicknessCm = it },
                valueRange = 10f..20f,
                steps = 1,
                colors = SliderDefaults.colors(thumbColor = BansheeAmber, activeTrackColor = BansheeAmber)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = hasRebarMesh,
                    onCheckedChange = { hasRebarMesh = it },
                    colors = CheckboxDefaults.colors(checkedColor = BansheeRed)
                )
                Text(stringResource(R.string.simulation_rebar_mesh), fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(BansheeSpacing.md))

        Row(horizontalArrangement = Arrangement.spacedBy(BansheeSpacing.sm)) {
            PrimaryButton(
                text = stringResource(R.string.simulation_button_run),
                onClick = { viewModel.runSimulation(distanceMeters.toDouble(), thicknessCm / 100.0, hasRebarMesh) },
                enabled = !state.isRunning,
                icon = BansheeIcons.Play,
                containerColor = BansheeGreen,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = stringResource(R.string.simulation_button_sweep),
                onClick = { viewModel.runDistanceSweep(thicknessCm / 100.0, hasRebarMesh) },
                enabled = !state.isRunning,
                icon = BansheeIcons.Chart,
                contentColor = BansheeGreen,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(BansheeSpacing.md))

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
            Spacer(Modifier.height(BansheeSpacing.md))
            Text(stringResource(R.string.simulation_performance_curve), fontWeight = FontWeight.Bold, color = BansheeGreen, fontSize = 13.sp)
            Spacer(Modifier.height(BansheeSpacing.sm))
            DepthSweepChart(state.sweepReports)
        }
    }
}

@Composable
private fun SimulationResultCard(report: PipelineReport) {
    val resultColor = if (report.success) BansheeGreen else BansheeRed

    BansheeCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = resultColor.copy(alpha = 0.12f)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (report.success) BansheeIcons.Check else BansheeIcons.Cross,
                contentDescription = null,
                tint = resultColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(BansheeSpacing.sm))
            Text(
                text = if (report.success) stringResource(R.string.simulation_result_recovered)
                       else stringResource(R.string.simulation_result_lost),
                color = resultColor,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
        Spacer(Modifier.height(BansheeSpacing.sm))
        MetricRow(
            label = stringResource(R.string.simulation_metric_barker),
            value = if (report.barkerDetected) stringResource(R.string.simulation_barker_detected)
                    else stringResource(R.string.simulation_barker_not_detected),
            valueIcon = if (report.barkerDetected) BansheeIcons.Check else BansheeIcons.Cross,
            valueIconTint = if (report.barkerDetected) BansheeGreen else BansheeRed
        )
        MetricRow(stringResource(R.string.simulation_metric_attenuation), "${"%.1f".format(report.attenuationDb)} dB")
        MetricRow(stringResource(R.string.simulation_metric_channel_snr), "${"%.1f".format(report.snrDb)} dB")
        MetricRow(stringResource(R.string.simulation_metric_ber), "${"%.1f".format(report.bitErrorRate * 100)}%")
        MetricRow(stringResource(R.string.simulation_metric_distance), "${report.horizontalDistanceMeters.toInt()} m" +
            if (report.hasRebarMesh) stringResource(R.string.simulation_depth_mesh_suffix) else "")
        report.decodedTriage?.let {
            MetricRow(stringResource(R.string.simulation_metric_decoded_triage), stringResource(it.priority.labelRes))
        }
    }
}

/**
 * Gráfica de la tasa de éxito vs profundidad de escombros.
 */
@Composable
private fun DepthSweepChart(reports: List<PipelineReport>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().height(200.dp)
    ) {
        Canvas(Modifier.fillMaxSize().padding(BansheeSpacing.md)) {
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
        stringResource(R.string.simulation_chart_legend),
        fontSize = 10.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
        modifier = Modifier.padding(top = BansheeSpacing.xs)
    )
}
