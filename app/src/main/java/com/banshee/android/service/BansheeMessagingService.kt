package com.banshee.android.service

import android.content.Intent
import com.banshee.android.data.firebase.DeviceRegistrationRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Receptor FCM — punto de entrada del push de alta prioridad desde BANSHEE-OPS.
 *
 * FLUJO CRÍTICO:
 *   USGS GeoJSON detecta sismo → BANSHEE-OPS backend → FCM data message (priority=HIGH)
 *   → Este servicio despierta → inicia BansheeBeaconService como ForegroundService
 *   → ANTES de que colapse la red LTE/5G
 *
 * FCM Data Messages con priority=HIGH despiertan apps incluso en Doze mode
 * (con cuota limitada de "high priority" por día — suficiente para emergencias).
 */
@AndroidEntryPoint
class BansheeMessagingService : FirebaseMessagingService() {

    @Inject lateinit var registrationRepo: DeviceRegistrationRepository

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        Timber.i("FCM: mensaje recibido desde ${remoteMessage.from}")

        val data = remoteMessage.data

        // Verificar que es una alerta sísmica de BANSHEE-OPS
        if (data["type"] != "SEISMIC_ALERT") return

        // La baliza arranca con cualquier SEISMIC_ALERT, aunque falten datos:
        // lo que no llego queda como desconocido ("?"), nunca como 0.0 o "MODERATE".
        val alert = SeismicAlertData.from(data)

        Timber.w("FCM: ALERTA SÍSMICA — M${alert.magnitude ?: "?"} profundidad ${alert.depthKm ?: "?"} km " +
            "lat=${alert.lat ?: "?"} lon=${alert.lon ?: "?"} nivel=${alert.alertLevel ?: "?"}")

        // Iniciar BansheeBeaconService inmediatamente como ForegroundService
        val beaconIntent = Intent(applicationContext, BansheeBeaconService::class.java).apply {
            action = BansheeBeaconService.ACTION_START_BEACON
            alert.magnitude?.let { putExtra("magnitude", it) }
            alert.alertLevel?.let { putExtra("alert_level", it) }
        }

        // startForegroundService garantiza que el servicio se inicia incluso en background
        applicationContext.startForegroundService(beaconIntent)

        Timber.i("FCM: BansheeBeaconService iniciado via FCM push")
    }

    override fun onNewToken(token: String) {
        Timber.d("FCM: nuevo token de dispositivo generado")
        // Actualizar el token en BANSHEE-OPS solo si el dispositivo ya está registrado
        if (registrationRepo.isRegistered()) {
            serviceScope.launch {
                registrationRepo.updateFcmToken(token)
            }
        }
    }
}

/**
 * Datos de una alerta SEISMIC_ALERT de BANSHEE-OPS, tal como llegaron en el FCM.
 * Cada campo es null si no vino o no se pudo leer: un dato sísmico que no se
 * recibió no se reemplaza por un valor supuesto.
 */
data class SeismicAlertData(
    val magnitude: Double?,
    val depthKm: Double?,
    val lat: Double?,
    val lon: Double?,
    val alertLevel: String?
) {
    companion object {
        fun from(data: Map<String, String>) = SeismicAlertData(
            magnitude = data["magnitude"]?.toDoubleOrNull(),
            depthKm = data["depth"]?.toDoubleOrNull(),
            lat = data["epicenter_lat"]?.toDoubleOrNull(),
            lon = data["epicenter_lon"]?.toDoubleOrNull(),
            alertLevel = data["alert_level"]?.takeIf { it.isNotBlank() }
        )
    }
}
