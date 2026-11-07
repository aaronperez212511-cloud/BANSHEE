package com.banshee.android.ui.beacon

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.banshee.android.service.BansheeBeaconService
import com.banshee.android.ui.components.BansheeCard
import com.banshee.android.ui.components.BansheeIcons
import com.banshee.android.ui.components.PrimaryButton
import com.banshee.android.ui.theme.BansheeRed
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Pantalla del modo baliza (víctima bajo escombros).
 *
 * Muestra el estado del ForegroundService de transmisión LRA y el
 * resultado del triaje. Diseño de máximo contraste para condiciones
 * de visibilidad extremadamente reducida.
 *
 * Tono emocional: acompaña a una persona atrapada, con iconografía clara y
 * una animación de pulso que transmite "te estamos buscando" sin recargar la
 * pantalla.
 */
@Composable
fun BeaconScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    // Estado de la UI
    var beaconActive by remember { mutableStateOf(false) }
    var triagePhase by remember { mutableStateOf(BeaconPhase.READY) }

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
                    contentDescription = "Volver",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(BansheeSpacing.xs))
                Text("Volver", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = BansheeIcons.Campaign,
                    contentDescription = null,
                    tint = BansheeRed,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(BansheeSpacing.sm))
                Text(
                    text = "MODO BALIZA",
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
            if (beaconActive) {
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
                    imageVector = if (beaconActive) BansheeIcons.Transmit else BansheeIcons.NoSignal,
                    contentDescription = null,
                    tint = if (beaconActive) BansheeRed else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(BansheeSpacing.sm))
                Text(
                    text = when (triagePhase) {
                        BeaconPhase.READY      -> "Listo para activar"
                        BeaconPhase.TRIAGE     -> "Evaluando estado..."
                        BeaconPhase.TRANSMITTING -> "Transmitiendo\nvía LRA"
                    },
                    textAlign = TextAlign.Center,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (beaconActive) BansheeRed else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Info técnica
        AnimatedVisibility(
            visible = beaconActive,
            enter = fadeIn(tween(400)),
            exit = fadeOut(tween(200))
        ) {
            BansheeCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BansheeSpacing.xs)) {
                    Text("Modulación: CSS Chirp 100→250 Hz", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text("Preámbulo: Barker-13", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text("Intervalo: cada 30 segundos", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text("WakeLock: PARTIAL activo", fontSize = 12.sp,
                        color = BansheeGreen)
                }
            }
        }

        // Botón principal de activación
        PrimaryButton(
            text = if (beaconActive) "DETENER BALIZA" else "ACTIVAR BALIZA",
            onClick = {
                if (!beaconActive) {
                    // Iniciar ForegroundService via startForegroundService()
                    val intent = Intent(context, BansheeBeaconService::class.java).apply {
                        action = BansheeBeaconService.ACTION_START_BEACON
                    }
                    context.startForegroundService(intent)
                    beaconActive = true
                    triagePhase = BeaconPhase.TRIAGE
                } else {
                    val intent = Intent(context, BansheeBeaconService::class.java).apply {
                        action = BansheeBeaconService.ACTION_STOP_BEACON
                    }
                    context.startService(intent)
                    beaconActive = false
                    triagePhase = BeaconPhase.READY
                }
            },
            icon = if (beaconActive) BansheeIcons.Stop else BansheeIcons.Play,
            containerColor = if (beaconActive) MaterialTheme.colorScheme.surface else BansheeRed,
            contentColor = if (beaconActive) BansheeRed else MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        )
    }
}

enum class BeaconPhase { READY, TRIAGE, TRANSMITTING }
