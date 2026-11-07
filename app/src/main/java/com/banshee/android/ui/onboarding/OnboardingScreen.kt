package com.banshee.android.ui.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeRed

/**
 * Pantalla de selección de modo al iniciar BANSHEE.
 *
 * Modo Baliza  → la víctima activa la baliza sísmica (LRA transmisor)
 * Modo Rescatista → el rescatista escucha via acelerómetro MEMS (geófono)
 *
 * Incluye el registro del dispositivo en BANSHEE-OPS para recibir alertas
 * FCM automáticas cuando se detecta un sismo en la zona del usuario.
 */
@Composable
fun OnboardingScreen(
    onBeaconMode: () -> Unit,
    onRescuerMode: () -> Unit,
    onSimulation: () -> Unit = {},
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }

    // Launcher para solicitar permisos de ubicación y notificaciones
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locationGranted) {
            viewModel.registerDevice()
        }
    }

    // Mostrar errores en snackbar
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHost.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Encabezado
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 48.dp)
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

            // Estado del registro en BANSHEE-OPS
            RegistrationStatusCard(
                state = state,
                onRegister = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.POST_NOTIFICATIONS
                        )
                    )
                }
            )

            // Botones de modo
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Button(
                    onClick = onBeaconMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BansheeRed)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🚨  MODO BALIZA", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Estoy atrapado — activar transmisión",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onRescuerMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BansheeAmber)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🔍  MODO RESCATISTA", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Buscar víctimas con el geófono",
                            fontSize = 12.sp,
                            color = BansheeAmber.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = onSimulation) {
                    Text(
                        "🧪 Modo simulación DSP",
                        fontSize = 13.sp,
                        color = BansheeGreen.copy(alpha = 0.8f)
                    )
                }
                Text(
                    text = "Kiroween 2026 · Resurrection Category",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
        }
    }
}

/**
 * Tarjeta que muestra el estado del registro del dispositivo en BANSHEE-OPS.
 */
@Composable
private fun RegistrationStatusCard(
    state: OnboardingState,
    onRegister: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (state.isRegistered)
                BansheeGreen.copy(alpha = 0.15f)
            else
                MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                state.isRegistered -> {
                    Text(
                        "✅ Dispositivo protegido",
                        color = BansheeGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        "Recibirás alertas automáticas si se detecta un sismo en tu zona",
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
                state.isRegistering -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = BansheeAmber
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Registrando dispositivo...", fontSize = 12.sp)
                }
                else -> {
                    Text(
                        "Protege tu dispositivo",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        "Regístrate para recibir alertas sísmicas automáticas",
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onRegister,
                        colors = ButtonDefaults.buttonColors(containerColor = BansheeAmber)
                    ) {
                        Text("Activar protección", color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }
    }
}
