package com.banshee.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.banshee.android.R
import com.banshee.android.core.seismic.SeismicReceiver
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ForegroundService del modo rescatista: mantiene vivo el geofono de contacto.
 *
 * POR QUE EXISTE:
 * Android 9 limita a las apps en segundo plano: "Sensors that use the continuous reporting
 * mode, such as accelerometers and gyroscopes, don't receive events", y para detectar
 * eventos de sensores indica usar un servicio en primer plano
 * (https://developer.android.com/about/versions/pie/android-9.0-changes-all).
 * El rescatista apoya el telefono contra los escombros y la pantalla se apaga o cambia de
 * app. Sin primer plano, el geofono se queda mudo y la trama (93 slots, 23.25 s) se pierde
 * sin avisar.
 *
 * EVIDENCIA (docs/evidencia/2026-11-10-mediciones.md, sección 4), Realme RMX2195,
 * Android 11, pantalla apagada con KEYCODE_SLEEP durante 120 s:
 *   - Sin este servicio: el receptor dejo de producir lecturas 35 s despues de apagar la
 *     pantalla; hueco maximo entre lecturas 87.1 s.
 *   - Con este servicio: 66 lecturas; hueco maximo 2.0 s (la cadencia normal).
 * Solo se probo en ese telefono y con 120 s: Doze y fabricantes que matan procesos en
 * segundo plano quedan sin medir.
 *
 * QUE HACE:
 *   1. startForeground() con una notificacion visible; Android lo exige tras
 *      startForegroundService().
 *   2. WakeLock PARTIAL (PowerManager: la CPU sigue activa y la pantalla puede apagarse).
 *   3. Se queda mientras [SeismicReceiver] escuche. El receptor es el unico dueno del
 *      sensor y de su estado ([SeismicReceiver.isListening]); este servicio solo sostiene
 *      el primer plano. Si la escucha termina por cualquier camino, el servicio se va con
 *      ella: una notificacion "escuchando" sin sensor activo seria falsa.
 *
 * PRIVACIDAD:
 * El estado de salud de una persona solo debe verlo quien tenga cuenta de rescatista, para
 * no revelarlo sin consentimiento. Este servicio no recibe, decodifica ni muestra ningun
 * paquete de triaje, prioridad ni posicion: la notificacion es generica y no debe llevar
 * esos datos nunca (se ve en la pantalla de bloqueo).
 *
 * START_NOT_STICKY a proposito: si el sistema mata el proceso, la pantalla del rescatista
 * ya no existe para recibir lo que se oiga. Reiniciar a ciegas dejaria una escucha sin
 * nadie mirando y una notificacion que aparenta cubrirla.
 */
@AndroidEntryPoint
class BansheeRescuerService : Service() {

    @Inject lateinit var seismicReceiver: SeismicReceiver

    private var wakeLock: PowerManager.WakeLock? = null
    // Main: shutdown() toca la API de Service, que va en el hilo principal.
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var sessionActive = false
    // shutdown() se invoca desde el boton de la notificacion, desde el observador y luego
    // desde onDestroy(): sin guardia, la segunda llamada liberaria recursos ya liberados.
    private var isShutdown = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        Timber.i("BansheeRescuerService: onCreate")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_LISTENING) {
            // Boton "Detener" de la notificacion
            shutdown()
            return START_NOT_STICKY
        }

        // startForeground va primero siempre: Android lo exige tras startForegroundService().
        startForeground(NOTIFICATION_ID, buildNotification())

        if (decideStart(sessionActive) == StartDecision.IGNORE) return START_NOT_STICKY
        sessionActive = true

        acquireWakeLock()
        // La pantalla suele haber iniciado ya la escucha. Si no, se inicia aqui; con la
        // escucha activa el receptor ignora el segundo inicio.
        seismicReceiver.startListening()
        if (!seismicReceiver.isListening.value) {
            Timber.e("BansheeRescuerService: el acelerometro no arranco; no hay nada que sostener")
            shutdown()
            return START_NOT_STICKY
        }

        serviceScope.launch {
            seismicReceiver.isListening.first { listening -> !listening }
            Timber.i("BansheeRescuerService: la escucha termino, el servicio se detiene")
            shutdown()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Adquiere WakeLock PARTIAL: mantiene la CPU activa sin encender la pantalla.
     * El tope es el mismo de la baliza; el lock se libera al detener la escucha y el tope
     * solo protege si el servicio quedara huerfano.
     */
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "BANSHEE:RescuerWakeLock"
        ).apply {
            acquire(WAKELOCK_TIMEOUT_MS)
        }
        Timber.i("BansheeRescuerService: WakeLock adquirido (${WAKELOCK_TIMEOUT_MS / 3600000} h de tope)")
    }

    /**
     * Notificacion fija y generica. NO agregar aqui triaje, prioridad, conteo de victimas ni
     * ubicacion: es visible con el telefono bloqueado.
     */
    private fun buildNotification(): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val openApp = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, flags)
        }
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, BansheeRescuerService::class.java).setAction(ACTION_STOP_LISTENING),
            flags
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_rescuer_title))
            .setContentText(getString(R.string.notification_rescuer_listening))
            .setSmallIcon(R.drawable.ic_rescuer_listening)
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.notification_rescuer_stop), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun createNotificationChannel() {
        // Importancia baja: es un indicador permanente, no una alerta; sin sonido ni vibracion.
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_rescuer_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_rescuer_channel_desc)
            setShowBadge(false)
        }
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    private fun shutdown() {
        if (isShutdown) return
        isShutdown = true
        sessionActive = false

        serviceScope.cancel()
        // Idempotente: si la escucha ya se detuvo no hace nada. Si el sistema destruye el
        // servicio con la escucha activa, se detiene tambien para que la pantalla no
        // afirme que escucha.
        seismicReceiver.stopListening()

        // Liberar el WakeLock SOLO si sigue activo: release() sobre un lock ya liberado o
        // expirado lanza "WakeLock under-locked".
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        Timber.i("BansheeRescuerService: servicio detenido")
    }

    override fun onDestroy() {
        super.onDestroy()
        shutdown()
    }

    /** Que hacer con un START segun lo que ya corre. */
    enum class StartDecision { START, IGNORE }

    companion object {
        /**
         * Decide un START. Funcion pura para poder probarla sin Android.
         * Un segundo START con la sesion activa (doble toque) se ignora: no toma otro
         * WakeLock ni reinicia la escucha.
         */
        fun decideStart(sessionActive: Boolean): StartDecision =
            if (sessionActive) StartDecision.IGNORE else StartDecision.START

        const val ACTION_START_LISTENING = "com.banshee.android.START_RESCUER_LISTENING"
        const val ACTION_STOP_LISTENING  = "com.banshee.android.STOP_RESCUER_LISTENING"

        const val CHANNEL_ID      = "banshee_rescuer_channel"
        const val NOTIFICATION_ID = 912  // la baliza usa 911: pueden convivir

        const val WAKELOCK_TIMEOUT_MS = BansheeBeaconService.WAKELOCK_TIMEOUT_MS
    }
}
