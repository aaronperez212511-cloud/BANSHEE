package com.banshee.android.ui.beacon

import android.content.Intent
import androidx.compose.animation.core.*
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
import com.banshee.android.ui.theme.BansheeRed
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.core.triage.TriagePriority

/**
 * Pantalla del modo baliza (víctima bajo escombros).
 *
 * Muestra el estado del ForegroundService de transmisión LRA y el
 * resultado del triaje. Diseño de máximo contraste para condiciones
 * de visibilidad extremadamente reducida.
 */
@Composable
fun BeaconScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    // Estado de la UI
    var beaconActive by remember { mutableStateOf(false) }
    var triagePhase by remember { mutableStateOf(BeaconPhase.READY) }
    var priorityColor by remember { mutableStateOf(BansheeAmber) }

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
            TextButton(onClick = onBack) {
                Text("← Volver", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
            Text(
                text = "🚨 MODO BALIZA",
                fontWeight = FontWeight.Bold,
                color = BansheeRed
            )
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
                Text(text = if (beaconActive) "📡" else "📵", fontSize = 64.sp)
                Spacer(modifier = Modifier.height(8.dp))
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
        if (beaconActive) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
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
        Button(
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
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (beaconActive) MaterialTheme.colorScheme.surface else BansheeRed
            )
        ) {
            Text(
                text = if (beaconActive) "■  DETENER BALIZA" else "▶  ACTIVAR BALIZA",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (beaconActive) BansheeRed else MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

enum class BeaconPhase { READY, TRIAGE, TRANSMITTING }
