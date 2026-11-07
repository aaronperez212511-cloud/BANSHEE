package com.banshee.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.banshee.android.ui.theme.BansheeTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Actividad principal de BANSHEE.
 * Punto de entrada de la UI — delega toda la navegación a Compose.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Instalar la splash del sistema antes de super.onCreate() (requisito de la API).
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BansheeTheme {
                BansheeNavHost()
            }
        }
    }
}
