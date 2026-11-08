package com.banshee.android.ui.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.R
import com.banshee.android.ui.components.BansheeCard
import com.banshee.android.ui.components.BansheeIcons
import com.banshee.android.ui.components.PrimaryButton
import com.banshee.android.ui.components.SecondaryButton
import com.banshee.android.ui.theme.BansheeAmber
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeRed
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Pantalla de selección de modo al iniciar BANSHEE.
 *
 * Modo Baliza  → la víctima activa la baliza sísmica (LRA transmisor)
 * Modo Rescatista → el rescatista escucha via acelerómetro MEMS (geófono)
 *
 * Tono emocional: esta es la primera pantalla que ve una persona en peligro o
 * un familiar que instala la app; el lenguaje es humano y tranquilizador, con
 * micro-animaciones de entrada sobrias que dan calma en vez de urgencia visual.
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

    // Dispara la animación de entrada una sola vez al componer la pantalla
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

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
                .padding(BansheeSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Encabezado — entrada suave con desvanecido y deslizamiento sobrio
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(600)) +
                    slideInVertically(tween(600)) { -it / 4 }
            ) {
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
                    Spacer(modifier = Modifier.height(BansheeSpacing.sm))
                    Text(
                        text = stringResource(R.string.onboarding_subtitle),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }

            // Estado del registro en BANSHEE-OPS
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(600, delayMillis = 150))
            ) {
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
            }

            // Botones de modo
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(600, delayMillis = 300)) +
                    slideInVertically(tween(600, delayMillis = 300)) { it / 4 }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(BansheeSpacing.md)
                ) {
                    PrimaryButton(
                        text = stringResource(R.string.onboarding_mode_beacon),
                        onClick = onBeaconMode,
                        icon = BansheeIcons.Alarm,
                        containerColor = BansheeRed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                    )
                    Text(
                        stringResource(R.string.onboarding_mode_beacon_hint),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )

                    Spacer(Modifier.height(BansheeSpacing.xs))

                    SecondaryButton(
                        text = stringResource(R.string.onboarding_mode_rescuer),
                        onClick = onRescuerMode,
                        icon = BansheeIcons.Search,
                        contentColor = BansheeAmber,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                    )
                    Text(
                        stringResource(R.string.onboarding_mode_rescuer_hint),
                        fontSize = 12.sp,
                        color = BansheeAmber.copy(alpha = 0.7f)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = onSimulation) {
                    Icon(
                        imageVector = BansheeIcons.Science,
                        contentDescription = null,
                        tint = BansheeGreen.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(BansheeSpacing.sm))
                    Text(
                        stringResource(R.string.onboarding_simulation),
                        fontSize = 13.sp,
                        color = BansheeGreen.copy(alpha = 0.8f)
                    )
                }
                Text(
                    text = stringResource(R.string.onboarding_footer),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                    modifier = Modifier.padding(bottom = BansheeSpacing.md)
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
    BansheeCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (state.isRegistered)
            BansheeGreen.copy(alpha = 0.15f)
        else
            MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                state.isRegistered -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = BansheeIcons.Check,
                            contentDescription = null,
                            tint = BansheeGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(BansheeSpacing.sm))
                        Text(
                            stringResource(R.string.onboarding_registered_title),
                            color = BansheeGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(Modifier.height(BansheeSpacing.xs))
                    Text(
                        stringResource(R.string.onboarding_registered_body),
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
                    Spacer(Modifier.height(BansheeSpacing.sm))
                    Text(stringResource(R.string.onboarding_registering), fontSize = 12.sp)
                }
                else -> {
                    Text(
                        stringResource(R.string.onboarding_register_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        stringResource(R.string.onboarding_register_body),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(Modifier.height(BansheeSpacing.md))
                    PrimaryButton(
                        text = stringResource(R.string.onboarding_register_action),
                        onClick = onRegister,
                        containerColor = BansheeAmber
                    )
                }
            }
        }
    }
}
