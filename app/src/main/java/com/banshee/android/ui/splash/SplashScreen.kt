package com.banshee.android.ui.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.banshee.android.R
import com.banshee.android.ui.components.BrandBackdrop
import com.banshee.android.ui.components.BrandHero
import com.banshee.android.ui.components.BrandSubtitle
import com.banshee.android.ui.theme.BansheeNight
import kotlinx.coroutines.delay

/**
 * Pantalla de arranque de BANSHEE.
 *
 * Fundamento de diseño: es la misma marca de la pantalla de inicio (el cartel y el
 * subtítulo) sobre el mismo fondo y en el mismo lugar, sin los controles. Así el paso
 * al inicio solo suma los botones y no hay un salto de estilo. No lleva animación:
 * la interfaz no se anima. Tras un breve intervalo cede el paso mediante [onFinished].
 *
 * @param onFinished se invoca cuando termina el tiempo de marca.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    // Auto-avance tras ~1200 ms para no retener al usuario en una emergencia.
    LaunchedEffect(Unit) {
        delay(1200L)
        onFinished()
    }

    Box(Modifier.fillMaxSize().background(BansheeNight)) {
        BrandBackdrop()
        Column(
            modifier = Modifier.statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandHero()
            BrandSubtitle(
                text = stringResource(R.string.onboarding_subtitle),
                modifier = Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp)
            )
        }
    }
}
