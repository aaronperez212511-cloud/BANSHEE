package com.banshee.android.ui.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.banshee.android.R
import com.banshee.android.ui.components.BansheeCard
import com.banshee.android.ui.components.PrimaryButton
import com.banshee.android.ui.theme.BansheeRed
import com.banshee.android.ui.theme.BansheeSpacing

/**
 * Pantalla de política de privacidad y consentimiento de BANSHEE.
 *
 * Fundamento de diseño: por ser una app de emergencia que puede usarse sin
 * conexión bajo escombros, la política se renderiza in-app desde recursos de
 * strings (offline-friendly) en vez de abrir un navegador. El texto detalla
 * qué datos recopila BANSHEE y por qué, para que el usuario dé un
 * consentimiento informado antes de activar la protección (que pide ubicación).
 *
 * Dos modos según [requireAction]:
 *   - requireAction=true  → flujo de consentimiento: muestra el botón
 *     "Aceptar y continuar" que invoca [onAccept].
 *   - requireAction=false → solo lectura: muestra el botón "Volver" que
 *     invoca [onBack].
 */
@Composable
fun PrivacyConsentScreen(
    requireAction: Boolean,
    onAccept: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        // Transparente: se ve el fondo de marca (colores y niebla) que pone BansheeNavHost
        containerColor = Color.Transparent
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(BansheeSpacing.xl)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(BansheeSpacing.md)
        ) {
            Text(
                text = stringResource(R.string.privacy_title),
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                color = BansheeRed
            )

            if (requireAction) {
                Text(
                    text = stringResource(R.string.consent_body),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }

            BansheeCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.privacy_body),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
            }

            Spacer(Modifier.height(BansheeSpacing.sm))

            if (requireAction) {
                PrimaryButton(
                    text = stringResource(R.string.consent_accept),
                    onClick = onAccept,
                    containerColor = BansheeRed,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                PrimaryButton(
                    text = stringResource(R.string.nav_back),
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
