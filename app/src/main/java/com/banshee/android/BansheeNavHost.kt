package com.banshee.android

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavBackStackEntry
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
 * Las transiciones usan fundidos y deslizamientos sobrios para dar continuidad
 * sin distraer en una situación de emergencia.
 */
@Composable
fun BansheeNavHost() {
    val navController = rememberNavController()

    // Duración común de las transiciones entre destinos.
    val transitionDuration = 300

    NavHost(
        navController = navController,
        startDestination = "splash",
        enterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(transitionDuration)
            ) + fadeIn(animationSpec = tween(transitionDuration))
        },
        exitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(transitionDuration)
            ) + fadeOut(animationSpec = tween(transitionDuration))
        },
        popEnterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(transitionDuration)
            ) + fadeIn(animationSpec = tween(transitionDuration))
        },
        popExitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(transitionDuration)
            ) + fadeOut(animationSpec = tween(transitionDuration))
        }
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
