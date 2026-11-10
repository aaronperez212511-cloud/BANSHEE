package com.banshee.android

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavBackStackEntry
import com.banshee.android.ui.components.BrandBackdrop
import com.banshee.android.ui.consent.PrivacyConsentScreen
import com.banshee.android.ui.onboarding.OnboardingScreen
import com.banshee.android.ui.beacon.BeaconScreen
import com.banshee.android.ui.rescuer.RescuerScreen
import com.banshee.android.ui.simulation.SimulationScreen
import com.banshee.android.ui.splash.SplashScreen

/**
 * Grafo de navegación principal de BANSHEE.
 * Una sola APK con las pantallas:
 *   - Splash: identidad de marca al arrancar, auto-avanza a onboarding
 *   - Onboarding: selección de modo (baliza / rescatista) + registro
 *   - Beacon: modo víctima — triaje + transmisión LRA activa
 *   - Rescuer: modo rescatista — escucha sísmica + mapa de víctimas
 *   - Simulation: modo simulación guionizado
 *
 * Fondo: todas las pantallas llevan los colores de fondo y la niebla de la marca
 * (BrandBackdrop sin decorar: sin telarañas ni globo). Splash y onboarding ponen
 * encima su fondo completo con el cartel.
 *
 * Sin transiciones entre pantallas: el cambio es inmediato. Lo único que se
 * anima en la interfaz son las ondas que salen del teléfono del cartel.
 */
@Composable
fun BansheeNavHost() {
    val navController = rememberNavController()

    Box(Modifier.fillMaxSize()) {
        BrandBackdrop(decorated = false)
        NavHost(
            navController = navController,
            startDestination = "splash",
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None }
        ) {
            composable("splash") {
                SplashScreen(
                    onFinished = {
                        navController.navigate("onboarding") {
                            // Eliminar splash del back stack: no debe reaparecer.
                            popUpTo("splash") { inclusive = true }
                        }
                    }
                )
            }
            composable("onboarding") { entry ->
                // Observa la señal de aceptación devuelta por la pantalla de
                // consentimiento vía savedStateHandle del propio destino onboarding.
                val privacyAccepted by entry.savedStateHandle
                    .getStateFlow("privacy_accepted", false)
                    .collectAsStateWithLifecycle()
                OnboardingScreen(
                    onBeaconMode   = { navController.navigate("beacon") },
                    onRescuerMode  = { navController.navigate("rescuer") },
                    onSimulation   = { navController.navigate("simulation") },
                    onOpenConsent  = { mode -> navController.navigate("consent?mode=$mode") },
                    privacyJustAccepted = privacyAccepted,
                    onPrivacyAcceptConsumed = {
                        entry.savedStateHandle["privacy_accepted"] = false
                    }
                )
            }
            composable(
                route = "consent?mode={mode}",
                arguments = listOf(
                    navArgument("mode") {
                        type = NavType.StringType
                        defaultValue = "read"
                    }
                )
            ) { backStackEntry: NavBackStackEntry ->
                val mode = backStackEntry.arguments?.getString("mode") ?: "read"
                PrivacyConsentScreen(
                    requireAction = mode == "action",
                    onAccept = {
                        // Señala la aceptación al onboarding vía savedStateHandle del
                        // destino previo y vuelve atrás para continuar el registro.
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set("privacy_accepted", true)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = "beacon?demo={demo}",
                arguments = listOf(
                    navArgument("demo") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { backStackEntry ->
                val demo = backStackEntry.arguments?.getBoolean("demo") ?: false
                BeaconScreen(
                    onBack = { navController.popBackStack() },
                    demo = demo
                )
            }
            composable("rescuer") {
                RescuerScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable("simulation") {
                SimulationScreen(
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
