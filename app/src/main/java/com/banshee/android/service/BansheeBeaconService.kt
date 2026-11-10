package com.banshee.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.banshee.android.R
import com.banshee.android.core.acoustic.LraTransmitter
import com.banshee.android.core.triage.NoResponsePacket
import com.banshee.android.core.triage.SilenceAlert
import com.banshee.android.core.triage.TriageEngine
import com.banshee.android.core.triage.TriageResult
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject

/**
 * ForegroundService del modo baliza (víctima bajo escombros).
 *
 * CICLO DE VIDA CRÍTICO:
 * Al recibir el FCM push de BANSHEE-OPS (sismo detectado), este servicio
 * se inicia como ForegroundService con una notificación visible de emergencia.
 *
 * Esta "legitimidad operativa" ante el OS de Android permite:
 *   1. Adquirir un WakeLock PARTIAL para mantener la CPU activa
 *   2. Mantener el acelerómetro activo en segundo plano
 *   3. Operar el LRA en modo de transmisión periódica
 *   4. Sobrevivir la muerte del proceso por restricciones de batería
 *
 * Todo esto ANTES de que colapse la infraestructura LTE/5G.
 */
@AndroidEntryPoint
class BansheeBeaconService : Service() {

    @Inject lateinit var triageEngine: TriageEngine
    @Inject lateinit var lraTransmitter: LraTransmitter

    private var wakeLock: PowerManager.WakeLock? = null
    private var serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private var triageResult: TriageResult? = null
    private var isTransmitting = false
    private var transmissionJob: Job? = null  // bucle de repeticion cada 30 s
    // Lo que manda el bucle de transmision. El bucle (hilo IO) lo LEE en cada
    // vuelta; solo lo escriben los callbacks del triaje y los comandos del
    // servicio (hilo principal). Un solo escritor: el bucle nunca pisa un cambio.
    // null = nada que mandar.
    @Volatile private var currentPacket: OutgoingPacket? = null
    // Inicio de la alerta: reloj monotono para medir los minutos "sin respuesta"
    // y hora de pared para los 14 bits que identifican a esta baliza.
    private var alertStartElapsedMs = 0L
    private var alertStartWallMs = 0L
    // Modo con el que arranco esta instancia. Un segundo START del MISMO modo
    // (otro FCM, doble toque) no crea otro WakeLock, otro TTS ni otro triaje.
    // Un START real con un demo corriendo NO se ignora: reemplaza al demo.
    private var mode = BeaconMode.NONE
    private var notificationText: String? = null  // texto de la notificacion visible

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        Timber.i("BansheeBeaconService: onCreate")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_BEACON

        return when (action) {
            ACTION_START_BEACON -> {
                val decision = decideStart(mode, BeaconMode.REAL)
                // startForeground va primero siempre: Android lo exige tras
                // startForegroundService(). Un duplicado conserva el texto actual;
                // si arranca (o reemplaza al demo) el texto es el de alerta real.
                val alertText = getString(R.string.notification_alert_active)
                startForeground(NOTIFICATION_ID, buildNotification(
                    if (decision == StartDecision.IGNORE) notificationText ?: alertText else alertText))
                if (decision == StartDecision.IGNORE) return START_STICKY
                if (decision == StartDecision.PREEMPT_DEMO) stopDemo()
                mode = BeaconMode.REAL
                acquireWakeLock()
                initializeBeacon()
                START_STICKY  // El OS reinicia el servicio si lo mata
            }
            ACTION_START_DEMO -> {
                val decision = decideStart(mode, BeaconMode.DEMO)
                // Arranque idéntico a la baliza real: ForegroundService + WakeLock.
                // Si ya corre algo (demo o alerta real) se conserva su texto.
                val demoText = getString(R.string.notification_demo_mode_active)
                startForeground(NOTIFICATION_ID, buildNotification(
                    if (decision == StartDecision.IGNORE) notificationText ?: demoText else demoText))
                if (decision == StartDecision.IGNORE) return START_STICKY
                mode = BeaconMode.DEMO
                acquireWakeLock()
                initializeDemo()
                START_STICKY
            }
            ACTION_START_TRANSMISSION -> {
                triageResult?.let { if (!isTransmitting) transmit(OutgoingPacket.Triage(it.toBytes())) }
                START_STICKY
            }
            ACTION_STOP_BEACON -> {
                shutdown()
                START_NOT_STICKY
            }
            else -> START_STICKY
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Inicializa el motor de triaje y comienza la evaluación de la víctima.
     * Una vez completado, inicia la transmisión periódica LRA.
     */
    private fun initializeBeacon() {
        Timber.i("BansheeBeaconService: inicializando baliza sísmica")
        alertStartElapsedMs = SystemClock.elapsedRealtime()
        alertStartWallMs = System.currentTimeMillis()

        triageEngine.initializeTts {
            // Pequeña pausa para asegurar que TTS está listo
            serviceScope.launch {
                delay(1000)
                triageEngine.startTriageSequence(
                    onSilenceChanged = { alert ->
                        // D1/D1b: una pregunta lleva 3 rondas sin golpes -> transmitir
                        // el aviso mientras se sigue preguntando la misma. Si responde,
                        // se calla hasta el siguiente silencio o el triaje real.
                        transmit(alert?.let { OutgoingPacket.Silence(it) })
                    }
                ) { result ->
                    triageResult = result
                    val priorityLabel = getString(result.priority.labelRes)
                    Timber.i("BansheeBeaconService: triaje completado — prioridad $priorityLabel")
                    transmit(OutgoingPacket.Triage(result.toBytes()))
                    updateNotification(getString(R.string.notification_beacon_active, priorityLabel))
                }
            }
        }
    }

    /**
     * Inicializa el triaje en modo demostración guionizada.
     *
     * Reutiliza el mismo motor de triaje y el mismo árbol de decisiones, pero
     * alimenta las respuestas desde [DEMO_SCRIPT] en vez de esperar golpes
     * físicos. Al completar (prioridad ROJA), dispara la transmisión LRA REAL
     * via [transmit] — no hay simulación del actuador.
     */
    private fun initializeDemo() {
        Timber.i("BansheeBeaconService: inicializando demostración guionizada")

        triageEngine.initializeTts {
            triageEngine.startScriptedTriage(DEMO_SCRIPT) { result ->
                triageResult = result
                val priorityLabel = getString(result.priority.labelRes)
                Timber.i("BansheeBeaconService: demo completada — prioridad $priorityLabel")
                transmit(OutgoingPacket.Triage(result.toBytes()))
                updateNotification(getString(R.string.notification_demo_active, priorityLabel))
            }
        }
    }

    /**
     * Transmisión periódica via LRA de [packet]. Intervalo: cada 30 segundos
     * (conserva batería). Un paquete nuevo reinicia el bucle para salir de
     * inmediato; null lo detiene.
     *
     * El bucle lee [currentPacket] en cada vuelta. Los avisos de silencio se
     * arman en cada vuelta con los minutos medidos en ese momento: desde la
     * alerta ("sin respuesta") o desde el último golpe ("dejó de responder").
     */
    private fun transmit(packet: OutgoingPacket?) {
        currentPacket = packet
        transmissionJob?.cancel()
        transmissionJob = null

        if (packet == null) {
            isTransmitting = false
            _transmittingState.value = false
            lraTransmitter.stopTransmission()
            Timber.i("BansheeBeaconService: transmisión detenida (nada que mandar)")
            return
        }

        isTransmitting = true
        _transmittingState.value = true
        Timber.i("BansheeBeaconService: iniciando transmisión periódica (${packet::class.simpleName})")

        transmissionJob = serviceScope.launch {
            while (isActive && isTransmitting) {
                val now = SystemClock.elapsedRealtime()
                val bytes = when (val p = currentPacket) {
                    is OutgoingPacket.Triage -> p.bytes
                    is OutgoingPacket.Silence -> when (val alert = p.alert) {
                        SilenceAlert.NoResponse -> NoResponsePacket.toBytes(
                            NoResponsePacket.minutesSince(alertStartElapsedMs, now),
                            alertStartWallMs
                        )
                        is SilenceAlert.StoppedResponding -> NoResponsePacket.stoppedRespondingBytes(
                            NoResponsePacket.minutesSince(triageEngine.lastTapElapsedMs, now),
                            alert.answered,
                            alertStartWallMs
                        )
                    }
                    null -> break
                }
                lraTransmitter.transmitPacket(bytes)
                Timber.d("BansheeBeaconService: paquete transmitido — ${System.currentTimeMillis()}")
                delay(LraTransmitter.BEACON_INTERVAL_MS)
            }
        }
    }

    /**
     * Detiene el demo para que una alerta real tome su lugar: corta el bucle de
     * repeticion y el LRA, y cancela el triaje guionizado (si no, su resultado
     * ROJO de guion podria llegar despues y transmitirse como si fuera real).
     * El WakeLock y el ForegroundService se conservan: la alerta los necesita.
     */
    private fun stopDemo() {
        Timber.i("BansheeBeaconService: alerta real reemplaza al demo")
        currentPacket = null
        isTransmitting = false
        transmissionJob?.cancel()
        transmissionJob = null
        _transmittingState.value = false
        lraTransmitter.stopTransmission()
        triageEngine.shutdown()  // initializeBeacon() vuelve a crear TTS y acelerometro
        triageResult = null
    }

    /**
     * Adquiere WakeLock PARTIAL — mantiene la CPU activa sin encender la pantalla.
     * Esto es crítico para operar bajo escombros con la pantalla destruida.
     */
    private fun acquireWakeLock() {
        // Un lock ya tomado se conserva: reemplazarlo dejaba el primero huerfano hasta 72 h
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "BANSHEE:BeaconWakeLock"
        ).apply {
            acquire(WAKELOCK_TIMEOUT_MS)
        }
        Timber.i("BansheeBeaconService: WakeLock adquirido (${WAKELOCK_TIMEOUT_MS / 3600000}h timeout)")
    }

    private fun buildNotification(text: String): Notification {
        notificationText = text
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_beacon_active)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setBypassDnd(true)
        }
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    // Bandera de idempotencia: shutdown() se invoca desde ACTION_STOP_BEACON
    // y luego desde onDestroy() — sin guardia, la segunda llamada intenta
    // liberar recursos ya liberados.
    private var isShutdown = false

    private fun shutdown() {
        if (isShutdown) return
        isShutdown = true

        currentPacket = null
        isTransmitting = false
        _transmittingState.value = false
        lraTransmitter.stopTransmission()
        triageEngine.shutdown()

        // Liberar el WakeLock SOLO si sigue activo: release() sobre un lock
        // ya liberado o expirado lanza "WakeLock under-locked".
        // (El steering prohíbe liberarlo con alerta activa; aquí la baliza se
        // está deteniendo, que es el único momento correcto para liberarlo.)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null

        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        Timber.i("BansheeBeaconService: servicio detenido")
    }

    override fun onDestroy() {
        super.onDestroy()
        shutdown()
    }

    /** Qué manda el bucle de transmisión: el triaje real ya empaquetado, o un aviso de silencio (D1/D1b). */
    private sealed interface OutgoingPacket {
        class Triage(val bytes: ByteArray) : OutgoingPacket
        class Silence(val alert: SilenceAlert) : OutgoingPacket
    }

    /** Con que se arranco la baliza: nada, el demo guionizado o una alerta real (FCM). */
    enum class BeaconMode { NONE, DEMO, REAL }

    /** Que hacer con un START segun lo que ya corre. */
    enum class StartDecision { START, IGNORE, PREEMPT_DEMO }

    companion object {
        /**
         * Decide un START. Funcion pura para poder probarla sin Android.
         *  - Mismo modo que el actual: duplicado, se ignora.
         *  - Nada corriendo: arranca.
         *  - Demo corriendo y llega una alerta real: la real reemplaza al demo.
         *  - Alerta real corriendo y llega un demo: se ignora; un demo jamas
         *    tapa una alerta real.
         */
        fun decideStart(current: BeaconMode, requested: BeaconMode): StartDecision = when {
            current == requested -> StartDecision.IGNORE
            current == BeaconMode.NONE -> StartDecision.START
            current == BeaconMode.DEMO && requested == BeaconMode.REAL -> StartDecision.PREEMPT_DEMO
            else -> StartDecision.IGNORE
        }

        const val ACTION_START_BEACON       = "com.banshee.android.START_BEACON"
        const val ACTION_START_TRANSMISSION = "com.banshee.android.START_TRANSMISSION"
        const val ACTION_START_DEMO         = "com.banshee.android.START_DEMO"
        const val ACTION_STOP_BEACON        = "com.banshee.android.STOP_BEACON"

        const val CHANNEL_ID              = "banshee_emergency_channel"
        const val NOTIFICATION_ID         = 911

        // WakeLock de 72 horas — ventana de supervivencia típica en escombros
        const val WAKELOCK_TIMEOUT_MS = 72L * 60 * 60 * 1000

        // Guion del modo demo: recorre el árbol EXISTENTE con respuestas fijas.
        // consciente SÍ, respira SÍ, dolor de pecho SÍ, puede moverse NO,
        // otros cerca SÍ => prioridad ROJA (trauma torácico posible).
        val DEMO_SCRIPT = listOf(true, true, true, false, true)

        // Estado observable de la transmisión LRA, expuesto a la UI. true mientras
        // la baliza emite paquetes periódicos; false al detenerse el servicio.
        private val _transmittingState = MutableStateFlow(false)
        val transmittingState: StateFlow<Boolean> = _transmittingState.asStateFlow()
    }
}
