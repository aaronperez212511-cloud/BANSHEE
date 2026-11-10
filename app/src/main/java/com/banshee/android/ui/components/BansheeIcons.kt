package com.banshee.android.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.SignalCellularOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Mapeo central de iconografía vectorial de BANSHEE.
 *
 * Fundamento de diseño: la interfaz de una herramienta de rescate no puede
 * depender de emojis — su renderizado varía entre fabricantes y fuentes, y
 * carecen del peso visual sobrio que exige una situación de emergencia. Se usa
 * un conjunto curado de [ImageVector] de Material Icons, centralizado aquí para
 * garantizar consistencia semántica en las cuatro pantallas y el servicio.
 */
object BansheeIcons {
    /** Alerta/baliza — modo víctima transmitiendo. */
    val Alarm: ImageVector = Icons.Filled.Warning

    /** Reloj de alarma — botón del modo baliza en la pantalla de inicio. */
    val Beacon: ImageVector = Icons.Filled.Alarm

    /** Reloj de arena — registro en curso (fijo: la interfaz no se anima). */
    val Wait: ImageVector = Icons.Filled.HourglassTop

    /** Escudo — protección del dispositivo (registro de alertas). */
    val Shield: ImageVector = Icons.Filled.Security

    /** Llamado/difusión de emergencia — encabezado de baliza. */
    val Campaign: ImageVector = Icons.Filled.Campaign

    /** Antena de transmisión — LRA emitiendo energía mecánica. */
    val Antenna: ImageVector = Icons.Filled.SettingsInputAntenna

    /** Transmisión por radio/pulso — baliza activa. */
    val Transmit: ImageVector = Icons.Filled.Podcasts

    /** Sin señal — baliza inactiva. */
    val NoSignal: ImageVector = Icons.Filled.SignalCellularOff

    /** Búsqueda — modo rescatista. */
    val Search: ImageVector = Icons.Filled.Search

    /** Laboratorio/experimento — modo simulación DSP. */
    val Science: ImageVector = Icons.Filled.Science

    /** Gráfica/barrido — curva de rendimiento del canal. */
    val Chart: ImageVector = Icons.Filled.BarChart

    /** Confirmación/éxito — señal recuperada, estado positivo. */
    val Check: ImageVector = Icons.Filled.CheckCircle

    /** Fallo/negativo — señal perdida, estado negativo. */
    val Cross: ImageVector = Icons.Filled.Cancel

    /** Teléfono — dispositivo de la víctima/rescatista. */
    val Phone: ImageVector = Icons.Filled.Phone

    /** Altavoz/volumen — nivel de energía acústica. */
    val Volume: ImageVector = Icons.AutoMirrored.Filled.VolumeUp

    /** Reproducir — iniciar baliza/escucha/simulación. */
    val Play: ImageVector = Icons.Filled.PlayArrow

    /** Detener — parar baliza/escucha. */
    val Stop: ImageVector = Icons.Filled.Stop

    /** Volver — navegación hacia atrás. */
    val Back: ImageVector = Icons.AutoMirrored.Filled.ArrowBack

    /** Ubicación de la víctima en el mapa compartido. */
    val Location: ImageVector = Icons.Filled.MyLocation
}
