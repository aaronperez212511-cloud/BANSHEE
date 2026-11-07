package com.banshee.android.data.firebase

import android.annotation.SuppressLint
import android.content.Context
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repositorio de registro de dispositivo BANSHEE.
 *
 * Orquesta el flujo completo de alta de un dispositivo en el backend BANSHEE-OPS:
 *   1. Autenticación anónima con Firebase Auth (sin fricción para el usuario)
 *   2. Obtención del token FCM del dispositivo
 *   3. Captura de la ubicación geográfica de referencia del usuario
 *   4. Llamada a la Cloud Function registerDevice con todos los datos
 *
 * Una vez registrado, BANSHEE-OPS puede enviar alertas FCM a este dispositivo
 * cuando detecta un sismo que intersecta su zona geográfica.
 */
@Singleton
class DeviceRegistrationRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: FirebaseAuth,
    private val functions: FirebaseFunctions,
    private val messaging: FirebaseMessaging
) {

    /**
     * Ejecuta el registro completo del dispositivo.
     *
     * @param alertRadiusKm Radio de alerta en km (default 300 km)
     * @return Result con el userId si fue exitoso, o la excepción si falló
     */
    @SuppressLint("MissingPermission")
    suspend fun registerDevice(alertRadiusKm: Int = DEFAULT_ALERT_RADIUS_KM): Result<String> {
        return try {
            // 1. Autenticación anónima
            val user = auth.currentUser ?: auth.signInAnonymously().await().user
            ?: return Result.failure(IllegalStateException("No se pudo autenticar el dispositivo"))

            Timber.i("DeviceRegistration: autenticado uid=${user.uid}")

            // 2. Token FCM
            val fcmToken = messaging.token.await()
            Timber.i("DeviceRegistration: token FCM obtenido")

            // 3. Ubicación del dispositivo
            val location = getCurrentLocation()
                ?: return Result.failure(IllegalStateException("No se pudo obtener la ubicación"))

            Timber.i("DeviceRegistration: ubicación lat=${location.first} lon=${location.second}")

            // 4. Llamada a la Cloud Function registerDevice
            val data = hashMapOf(
                "fcmToken" to fcmToken,
                "lat" to location.first,
                "lon" to location.second,
                "alertRadiusKm" to alertRadiusKm,
                "appVersion" to APP_VERSION
            )

            functions
                .getHttpsCallable("registerDevice")
                .call(data)
                .await()

            Timber.i("DeviceRegistration: dispositivo registrado exitosamente en BANSHEE-OPS")
            Result.success(user.uid)

        } catch (e: Exception) {
            Timber.e(e, "DeviceRegistration: fallo en el registro")
            Result.failure(e)
        }
    }

    /**
     * Obtiene la última ubicación conocida del dispositivo.
     * Requiere permiso de ubicación ya otorgado por el usuario.
     *
     * @return Par (lat, lon) o null si no hay ubicación disponible
     */
    @SuppressLint("MissingPermission")
    private suspend fun getCurrentLocation(): Pair<Double, Double>? {
        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        return try {
            val location = fusedClient.lastLocation.await()
            if (location != null) {
                Pair(location.latitude, location.longitude)
            } else {
                null
            }
        } catch (e: Exception) {
            Timber.e(e, "DeviceRegistration: error al obtener ubicación")
            null
        }
    }

    /**
     * Actualiza el token FCM cuando Firebase genera uno nuevo.
     */
    suspend fun updateFcmToken(newToken: String): Result<Unit> {
        return try {
            auth.currentUser ?: auth.signInAnonymously().await()
            functions
                .getHttpsCallable("updateDeviceToken")
                .call(hashMapOf("newToken" to newToken))
                .await()
            Timber.i("DeviceRegistration: token FCM actualizado")
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "DeviceRegistration: fallo al actualizar token")
            Result.failure(e)
        }
    }

    /**
     * Indica si el dispositivo ya está registrado (hay sesión activa).
     */
    fun isRegistered(): Boolean = auth.currentUser != null

    companion object {
        const val DEFAULT_ALERT_RADIUS_KM = 300
        const val APP_VERSION = "0.1.0-alpha"
    }
}
