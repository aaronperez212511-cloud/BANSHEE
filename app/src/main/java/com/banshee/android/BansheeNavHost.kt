package com.banshee.android

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.banshee.android.ui.onboarding.OnboardingScreen
import com.banshee.android.ui.beacon.BeaconScreen
import com.banshee.android.ui.rescuer.RescuerScreen
import com.banshee.android.ui.simulation.SimulationScreen

/**
 * Grafo de navegación principal de BANSHEE.
 * Una sola APK con tres pantallas:
 *   - Onboarding: selección de modo (baliza / rescatista) + registro
 *   - Beacon: modo víctima — triaje + transmisión LRA activa
 *   - Rescuer: modo rescatista — escucha sísmica + mapa de víctimas
 */
@Composable
fun BansheeNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "onboarding"
    ) {
        composable("onboarding") {
            OnboardingScreen(
                onBeaconMode   = { navController.navigate("beacon") },
                onRescuerMode  = { navController.navigate("rescuer") },
                onSimulation   = { navController.navigate("simulation") }
            )
        }
        composable("beacon") {
            BeaconScreen(
                onBack = { navController.popBackStack() }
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
