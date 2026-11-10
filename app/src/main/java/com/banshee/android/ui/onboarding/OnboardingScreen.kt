package com.banshee.android.ui.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.banshee.android.R
import com.banshee.android.ui.components.BansheeIcons
import com.banshee.android.ui.components.BrandBackdrop
import com.banshee.android.ui.components.BrandHero
import com.banshee.android.ui.components.BrandSubtitle
import com.banshee.android.ui.components.ModeButton
import com.banshee.android.ui.components.ModeButtonStyle
import com.banshee.android.ui.theme.BansheeGreen
import com.banshee.android.ui.theme.BansheeInk
import com.banshee.android.ui.theme.BansheeMuted
import com.banshee.android.ui.theme.BansheeMutedDim
import com.banshee.android.ui.theme.BansheeNight
import com.banshee.android.ui.theme.BansheeOrange
import com.banshee.android.ui.theme.BansheeOrangeHi
import com.banshee.android.ui.theme.BansheeTheme
import com.banshee.android.ui.theme.BansheeViolet
import com.banshee.android.ui.theme.BansheeVioletHi
import com.banshee.android.ui.theme.RajdhaniFamily

/**
 * Pantalla de inicio de BANSHEE (opción A "Cartel" de docs/diseno/): el cartel de
 * la marca, el subtítulo y, debajo, el registro de protección y los dos modos.
 *
 * Modo Baliza  → la víctima activa la baliza sísmica (LRA transmisor)
 * Modo Rescatista → el rescatista escucha via acelerómetro MEMS (geófono)
 *
 * Tono emocional: esta es la primera pantalla que ve una persona en peligro o
 * un familiar que instala la app; el lenguaje es humano y tranquilizador. Toda la
 * pantalla es fija: no hay entradas animadas, anillos que laten ni indicador
 * giratorio (el registro en curso se dice con un ícono y texto).
 *
 * Incluye el registro del dispositivo en BANSHEE-OPS para recibir alertas
 * FCM automáticas cuando se detecta un sismo en la zona del usuario.
 */
@Composable
fun OnboardingScreen(
    onBeaconMode: () -> Unit,
    onRescuerMode: () -> Unit,
    onSimulation: () -> Unit = {},
    onOpenConsent: (mode: String) -> Unit = {},
    // Señal de aceptación devuelta por la pantalla de consentimiento.
    privacyJustAccepted: Boolean = false,
    // Consumidor de la señal anterior, para que no se vuelva a disparar.
    onPrivacyAcceptConsumed: () -> Unit = {},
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

    // Lanza el flujo de permisos + registro. El registro pide ubicación, así
    // que solo se invoca una vez aceptada la política de privacidad.
    val launchRegistration = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS
            )
        )
    }

    // Al volver de la pantalla de consentimiento con aceptación: persistirla y
    // continuar con el flujo de permisos + registro que quedó bloqueado.
    LaunchedEffect(privacyJustAccepted) {
        if (privacyJustAccepted) {
            viewModel.markPrivacyAccepted()
            onPrivacyAcceptConsumed()
            launchRegistration()
        }
    }

    // Mostrar errores en snackbar
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHost.showSnackbar(it)
            viewModel.clearError()
        }
    }

    OnboardingContent(
        state = state,
        snackbarHost = snackbarHost,
        // Bloquea el registro (que pide ubicación) hasta que el usuario acepte la
        // política. Si aún no la aceptó, abre la pantalla de consentimiento en modo
        // acción; al volver con aceptación se reanuda el registro.
        onRegister = {
            if (state.hasAcceptedPrivacy) launchRegistration() else onOpenConsent("action")
        },
        onOpenPolicy = { onOpenConsent("read") },
        onBeaconMode = onBeaconMode,
        onRescuerMode = onRescuerMode,
        onSimulation = onSimulation
    )
}

/** Contenido sin ViewModel ni permisos: es lo que se ve en las vistas previas. */
@Composable
internal fun OnboardingContent(
    state: OnboardingState,
    snackbarHost: SnackbarHostState,
    onRegister: () -> Unit,
    onOpenPolicy: () -> Unit,
    onBeaconMode: () -> Unit,
    onRescuerMode: () -> Unit,
    onSimulation: () -> Unit
) {
    Box(Modifier.fillMaxSize().background(BansheeNight)) {
        BrandBackdrop()
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHost) },
            containerColor = Color.Transparent
        ) { padding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                // En pantallas altas el espacio sobrante se reparte entre los tres grupos;
                // en las bajas el contenido se desplaza para que los botones sigan al alcance.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // 1. Marca: cartel (globo, teléfono, título) y subtítulo
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BrandHero()
                        BrandSubtitle(
                            text = stringResource(R.string.onboarding_subtitle),
                            modifier = Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp)
                        )
                    }

                    // 2. Registro de protección y modos
                    Column(
                        modifier = Modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RegistrationRow(state = state, onRegister = onRegister)
                        ModeButton(
                            title = stringResource(R.string.onboarding_mode_beacon),
                            hint = stringResource(R.string.onboarding_mode_beacon_hint),
                            icon = BansheeIcons.Beacon,
                            style = ModeButtonStyle.Filled,
                            onClick = onBeaconMode
                        )
                        ModeButton(
                            title = stringResource(R.string.onboarding_mode_rescuer),
                            hint = stringResource(R.string.onboarding_mode_rescuer_hint),
                            icon = BansheeIcons.Search,
                            style = ModeButtonStyle.Outlined,
                            onClick = onRescuerMode
                        )
                    }

                    // 3. Simulación, privacidad y créditos
                    HomeFooter(onSimulation = onSimulation, onOpenPolicy = onOpenPolicy)
                }
            }
        }
    }
}

/**
 * Estado del registro del dispositivo en BANSHEE-OPS, en una fila compacta:
 * sin registrar (con botón), registrando o protegido.
 */
@Composable
private fun RegistrationRow(
    state: OnboardingState,
    onRegister: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    val registered = state.isRegistered
    val border = if (registered) BansheeGreen.copy(alpha = 0.55f) else BansheeViolet.copy(alpha = 0.5f)
    val fill = if (registered) BansheeGreen.copy(alpha = 0.12f) else Color(0xFF180830).copy(alpha = 0.62f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .background(fill, shape)
            .border(1.dp, border, shape)
            .padding(start = 12.dp, top = 6.dp, end = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when {
            registered -> {
                Icon(BansheeIcons.Check, contentDescription = null, tint = BansheeGreen, modifier = Modifier.size(24.dp))
                RegistrationText(
                    title = stringResource(R.string.onboarding_registered_title),
                    body = stringResource(R.string.onboarding_registered_body),
                    titleColor = BansheeGreen,
                    modifier = Modifier.weight(1f)
                )
            }
            state.isRegistering -> {
                // Ícono fijo: sin indicador giratorio, la interfaz no se anima
                Icon(BansheeIcons.Wait, contentDescription = null, tint = BansheeOrange, modifier = Modifier.size(24.dp))
                Text(
                    text = stringResource(R.string.onboarding_registering),
                    style = TextStyle(fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 14.5.sp),
                    color = BansheeInk,
                    modifier = Modifier.weight(1f)
                )
            }
            else -> {
                Icon(BansheeIcons.Shield, contentDescription = null, tint = BansheeVioletHi, modifier = Modifier.size(24.dp))
                RegistrationText(
                    title = stringResource(R.string.onboarding_register_title),
                    body = stringResource(R.string.onboarding_register_body),
                    titleColor = BansheeInk,
                    modifier = Modifier.weight(1f)
                )
                PillButton(text = stringResource(R.string.onboarding_register_action), onClick = onRegister)
            }
        }
    }
}

@Composable
private fun RegistrationText(title: String, body: String, titleColor: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = title,
            style = TextStyle(fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 16.sp),
            color = titleColor
        )
        Text(
            text = body,
            style = TextStyle(fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, lineHeight = 13.sp),
            color = BansheeMuted
        )
    }
}

/** Botón en forma de píldora con contorno naranja. Mide al menos 48 dp de alto para el dedo. */
@Composable
private fun PillButton(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(percent = 50),
        color = BansheeOrange.copy(alpha = 0.08f),
        border = BorderStroke(1.3.dp, BansheeOrange)
    ) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text.uppercase(),
                textAlign = TextAlign.Center,
                color = BansheeOrangeHi,
                style = TextStyle(
                    fontFamily = RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.08.em
                )
            )
        }
    }
}

@Composable
private fun HomeFooter(onSimulation: () -> Unit, onOpenPolicy: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp)
    ) {
        TextButton(onClick = onSimulation) {
            Icon(BansheeIcons.Science, contentDescription = null, tint = BansheeVioletHi, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.onboarding_simulation).uppercase(),
                color = BansheeVioletHi,
                style = TextStyle(fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.12.em)
            )
        }
        TextButton(onClick = onOpenPolicy) {
            Text(
                text = stringResource(R.string.consent_onboarding_link),
                color = BansheeMuted,
                style = TextStyle(
                    fontFamily = RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.06.em,
                    textDecoration = TextDecoration.Underline
                )
            )
        }
        Text(
            text = stringResource(R.string.onboarding_footer),
            color = BansheeMutedDim,
            textAlign = TextAlign.Center,
            style = TextStyle(fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.06.em)
        )
    }
}

// ── Vistas previas (Android Studio) ──

@Preview(name = "Inicio · sin registrar", widthDp = 360, heightDp = 780)
@Composable
private fun OnboardingPreview() = PreviewOf(OnboardingState())

@Preview(name = "Inicio · registrando", widthDp = 360, heightDp = 780)
@Composable
private fun OnboardingRegisteringPreview() = PreviewOf(OnboardingState(isRegistering = true))

@Preview(name = "Inicio · protegido", widthDp = 360, heightDp = 780)
@Composable
private fun OnboardingRegisteredPreview() = PreviewOf(OnboardingState(isRegistered = true))

@Composable
private fun PreviewOf(state: OnboardingState) = BansheeTheme {
    OnboardingContent(
        state = state,
        snackbarHost = remember { SnackbarHostState() },
        onRegister = {}, onOpenPolicy = {}, onBeaconMode = {}, onRescuerMode = {}, onSimulation = {}
    )
}
