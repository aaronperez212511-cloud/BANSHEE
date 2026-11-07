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

        val magnitude  = data["magnitude"]?.toDoubleOrNull() ?: 0.0
        val depth      = data["depth"]?.toDoubleOrNull() ?: 0.0
        val lat        = data["epicenter_lat"]?.toDoubleOrNull() ?: 0.0
        val lon        = data["epicenter_lon"]?.toDoubleOrNull() ?: 0.0
        val alertLevel = data["alert_level"] ?: "MODERATE"

        Timber.w("FCM: ALERTA SÍSMICA — M${magnitude} profundidad ${depth}km lat=$lat lon=$lon nivel=$alertLevel")

        // Iniciar BansheeBeaconService inmediatamente como ForegroundService
        val beaconIntent = Intent(applicationContext, BansheeBeaconService::class.java).apply {
            action = BansheeBeaconService.ACTION_START_BEACON
            putExtra("magnitude", magnitude)
            putExtra("alert_level", alertLevel)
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
