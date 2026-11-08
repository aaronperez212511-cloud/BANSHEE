package com.banshee.android.ui.beacon

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.R
import com.banshee.android.ui.components.BansheeCard
import com.banshee.android.ui.components.BansheeIcons
import com.banshee.android.ui.components.PrimaryButton
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeRed
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Pantalla del modo baliza (víctima bajo escombros).
 *
 * Observa [BeaconViewModel], que refleja el estado REAL del motor de triaje y
 * del ForegroundService de transmisión LRA. Las fases (READY / TRIAGE /
 * TRANSMITTING) avanzan solas conforme el sistema progresa; la pantalla no
 * mantiene estado falso local.
 *
 * Tono emocional: acompaña a una persona atrapada, con iconografía clara y
 * una animación de pulso que transmite "te estamos buscando" sin recargar la
 * pantalla.
 *
 * @param demo si es true, el botón principal lanza el triaje guionizado que
 *   recorre el árbol existente y dispara la transmisión LRA real.
 */
@Composable
fun BeaconScreen(
    onBack: () -> Unit,
    demo: Boolean = false,
    viewModel: BeaconViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val active = uiState.active

    // Animación del pulso de transmisión
    val pulseAnim = rememberInfiniteTransition(label = "pulse")
    val pulseRadius by pulseAnim.animateFloat(
        initialValue = 80f,
        targetValue  = 160f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = EaseOutCubic),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseRadius"
    )
    val pulseAlpha by pulseAnim.animateFloat(
        initialValue = 0.6f,
        targetValue  = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(BansheeSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Encabezado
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
            // Long-press en el título: dispara el modo demo guionizado.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.pointerInput(active) {
                    detectTapGestures(
                        onLongPress = { if (!active) viewModel.startDemo() }
                    )
                }
            ) {
                Icon(
                    imageVector = BansheeIcons.Campaign,
                    contentDescription = null,
                    tint = BansheeRed,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(BansheeSpacing.sm))
                Text(
                    text = stringResource(R.string.beacon_mode_title),
                    fontWeight = FontWeight.Bold,
                    color = BansheeRed
                )
            }
        }

        // Animación de pulso sísmico
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(280.dp)
        ) {
            if (active) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, size.height / 2)
                    drawCircle(
                        color = BansheeRed.copy(alpha = pulseAlpha),
                        radius = pulseRadius,
                        center = center,
                        style = Stroke(width = 4f)
                    )
                    drawCircle(
                        color = BansheeRed.copy(alpha = pulseAlpha * 0.5f),
                        radius = pulseRadius * 1.4f,
                        center = center,
                        style = Stroke(width = 2f)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (active) BansheeIcons.Transmit else BansheeIcons.NoSignal,
                    contentDescription = null,
                    tint = if (active) BansheeRed else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(BansheeSpacing.sm))
                Text(
                    text = when (uiState.phase) {
                        BeaconPhase.READY        -> stringResource(R.string.beacon_phase_ready)
                        BeaconPhase.TRIAGE       ->
                            uiState.currentQuestionPromptRes?.let { stringResource(it) }
                                ?: stringResource(R.string.beacon_phase_triage_default)
                        BeaconPhase.TRANSMITTING -> stringResource(R.string.beacon_phase_transmitting)
                    },
                    textAlign = TextAlign.Center,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (active) BansheeRed else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Info técnica
        AnimatedVisibility(
            visible = active,
            enter = fadeIn(tween(400)),
            exit = fadeOut(tween(200))
        ) {
            BansheeCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BansheeSpacing.xs)) {
                    Text(stringResource(R.string.beacon_tech_modulation), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text(stringResource(R.string.beacon_tech_preamble), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text(stringResource(R.string.beacon_tech_interval), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text(stringResource(R.string.beacon_tech_wakelock), fontSize = 12.sp,
                        color = BansheeGreen)
                }
            }
        }

        // Botón principal de activación
        PrimaryButton(
            text = if (active) stringResource(R.string.beacon_button_stop)
                   else stringResource(R.string.beacon_button_start),
            onClick = {
                if (!active) {
                    if (demo) viewModel.startDemo() else viewModel.startBeacon()
                } else {
                    viewModel.stop()
                }
            },
            icon = if (active) BansheeIcons.Stop else BansheeIcons.Play,
            containerColor = if (active) MaterialTheme.colorScheme.surface else BansheeRed,
            contentColor = if (active) BansheeRed else MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        )
    }
}

/** Fases reales de la baliza, derivadas del estado del motor y del servicio. */
enum class BeaconPhase { READY, TRIAGE, TRANSMITTING }
