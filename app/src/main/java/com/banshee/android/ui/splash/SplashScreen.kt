package com.banshee.android.ui.splash

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.banshee.android.ui.theme.BansheeRed
import kotlinx.coroutines.delay

/**
 * Pantalla de arranque de BANSHEE.
 *
 * Fundamento de diseño: una identidad de marca sobria sobre fondo negro que
 * refuerza la seriedad del sistema de rescate. El logotipo pulsa suavemente
 * para transmitir que el equipo está "vivo" y listo, y tras un breve intervalo
 * cede el paso al onboarding mediante [onFinished].
 *
 * @param onFinished se invoca cuando la animación de marca concluye.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    // Latido sobrio del logotipo: opacidad oscilante en bucle.
    val transition = rememberInfiniteTransition(label = "splashPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splashPulseAlpha"
    )

    // Auto-avance tras ~1200 ms para no retener al usuario en una emergencia.
    LaunchedEffect(Unit) {
        delay(1200L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "BANSHEE",
            color = BansheeRed,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.alpha(pulse)
        )
    }
}
