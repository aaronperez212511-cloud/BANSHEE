package com.banshee.android.ui.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeRed

/**
 * Pantalla de selección de modo al iniciar BANSHEE.
 *
 * Modo Baliza  → la víctima activa la baliza sísmica (LRA transmisor)
 * Modo Rescatista → el rescatista escucha via acelerómetro MEMS (geófono)
 *
 * Diseño minimalista de alto contraste — operación bajo condiciones extremas.
 */
@Composable
fun OnboardingScreen(
    onBeaconMode: () -> Unit,
    onRescuerMode: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Encabezado
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 64.dp)
        ) {
            Text(
                text = "BANSHEE",
                fontSize = 48.sp,
                fontWeight = FontWeight.Black,
                color = BansheeRed,
                letterSpacing = 8.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Sistema de Baliza Sísmica de Rescate",
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }

        // Botones de modo
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Modo Baliza — víctima atrapada
            Button(
                onClick = onBeaconMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BansheeRed
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "🚨  MODO BALIZA",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Estoy atrapado — activar transmisión",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                }
            }

            // Modo Rescatista — equipo de búsqueda
            OutlinedButton(
                onClick = onRescuerMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = BansheeAmber
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "🔍  MODO RESCATISTA",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Buscar víctimas con el geófono",
                        fontSize = 12.sp,
                        color = BansheeAmber.copy(alpha = 0.8f)
                    )
                }
            }
        }

        // Pie de página
        Text(
            text = "Kiroween 2026 · Resurrection Category",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
            modifier = Modifier.padding(bottom = 16.dp)
        )
    }
}
