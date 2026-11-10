package com.banshee.android.core.triage

import com.banshee.android.core.seismic.StaLtaDetector
import com.banshee.android.core.seismic.StaLtaSample
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Por que un evento del acelerometro no se conto como golpe. Sirve para el
 * diagnostico en campo: cada rechazo queda en logcat con su pico y su fondo.
 */
enum class TapRejection {
    /** El telefono se estaba moviendo, o el "golpe" duro mas que un golpe. */
    MOTION,
    /** El pico no alcanzo el piso absoluto minDynamicMs2. */
    BELOW_FLOOR,
    /** Disparo durante el warmup del STA/LTA (primera pregunta, sin fondo medido). */
    WARMUP
}

/** Evento rechazado: motivo, pico (m/s^2) y fondo antes del evento (m/s^2). */
data class TapRejectionEvent(val reason: TapRejection, val peakMs2: Double, val backgroundMs2: Double)

/**
 * Detector de golpes de la victima sobre el acelerometro. Kotlin puro, sin
 * Android: [TriageEngine] le pasa cada SensorEvent y las pruebas JVM le pasan
 * muestras sinteticas por el mismo camino.
 *
 * FUNDAMENTO FISICO:
 *  1. Pasa-altos de 1 polo por eje ([highPassHz]): quita gravedad, offset del
 *     sensor y el movimiento lento de la mano (< 10 Hz).
 *  2. STA/LTA: el golpe se detecta por su contraste con el ruido de fondo, no
 *     por un umbral fijo en g. Candidato = evento STA/LTA cuyo pico supera el
 *     piso absoluto [minDynamicMs2].
 *  3. Telefono quieto ANTES del golpe: el fondo largo (LTA) y el corto (ultimos
 *     ~50 ms) deben ser <= [stillMaxLtaMs2]. Bajo escombros el telefono esta
 *     quieto; con fondo alto alguien lo mueve y un pico no es un golpe.
 *  4. Un golpe es CORTO: el candidato se confirma cuando la senal vuelve bajo
 *     [TAIL_QUIET_MS2] [REARM_SAMPLES] muestras seguidas, y solo si eso pasa
 *     antes de [MAX_IMPULSE_MS]. Mover el telefono deja la senal arriba mas
 *     tiempo y no se confirma.
 *  5. Rearme: al confirmar, el STA/LTA se reanuda desde el fondo de antes del
 *     golpe. Un segundo golpe a 200-400 ms dispara su propio evento (D4).
 *
 * Evidencia (NOTE 60, logcat del 10 nov 2026 02:13-02:14):
 *   - Golpes reales: fondo 0.04-0.14 m/s^2, razon 6-11, y > 1 m/s^2 solo
 *     25-40 ms (5-8 muestras).
 *   - Telefono en la mano: fondo 0.30-3.9 m/s^2; tres "golpes" a razon 4.0-4.1
 *     avanzaron preguntas solos. Sus picos duraron 74-140+ ms.
 *
 * Sin ventana ciega: el motor ya NO vibra por cada golpe mientras se cuentan.
 * La vibracion por golpe llegaba ~100-150 ms despues (latencia del vibrador
 * del NOTE 60), caia al terminar la ventana ciega de 160 ms y se contaba como
 * otro golpe, que vibraba otra vez: 1-2 golpes reales se leian como 3-4
 * ("ambiguo, se repite"). La confirmacion ahora se da una vez, ya decidida la
 * respuesta y con la escucha cerrada.
 *
 * El tiempo es el timestamp del sensor (ns, monotono). El reloj de pared
 * (System.currentTimeMillis) puede saltar hacia atras con una sincronia de
 * red y dejaba el detector sordo.
 */
class TapDetector(
    sampleRateHz: Double = 200.0,
    highPassHz: Double = TriageEngine.TAP_HIGH_PASS_HZ,
    private val minDynamicMs2: Double = TriageEngine.TAP_MIN_DYNAMIC_MS2,
    private val stillMaxLtaMs2: Double = TriageEngine.TAP_STILL_MAX_LTA_MS2,
    private val debounceMs: Long = TriageEngine.TAP_DEBOUNCE_MS
) {
    private val triggerRatio = 4.0
    private val staLta = StaLtaDetector(
        sampleRateHz = sampleRateHz,
        staWindowSec = 0.15,
        ltaWindowSec = 3.0,
        triggerRatio = triggerRatio,
        detriggerRatio = 1.5
    )

    // Pasa-altos de 1 polo por eje
    private var hpLastTs = Long.MIN_VALUE
    private val hpPrevIn = DoubleArray(3)
    private val hpPrevOut = DoubleArray(3)
    private val hpRc = 1.0 / (2.0 * Math.PI * highPassHz)

    // Fondo corto: promedio exponencial de |dinamica| de ~PRE_WINDOW_SAMPLES muestras
    private var preLevel = 0.0
    private var preInitialized = false
    private var onsetPre = 0.0              // fondo corto justo antes de la ultima subida
    private var prevDynamic = 0.0

    private var eventOpen = false           // hay un evento STA/LTA en curso
    private var eventDone = false           // el evento ya conto o ya se rechazo
    private var eventPeak = 0.0
    private var eventBackground = 0.0       // fondo medido justo antes del evento
    private var pending = false             // candidato esperando confirmar que fue corto
    private var pendingStartNs = 0L
    private var lowRun = 0                  // muestras seguidas bajo TAIL_QUIET_MS2
    private var warmupTriggerSeen = false
    private var lastTapNs = Long.MIN_VALUE
    private var quietLta = 0.0              // ruido de fondo de la ultima muestra fuera de evento

    /** Ultima magnitud dinamica (m/s^2) y ultima muestra STA/LTA, para diagnostico. */
    var lastDynamic = 0.0
        private set
    var lastSample: StaLtaSample? = null
        private set

    /** Rechazo registrado en la ultima llamada a [process], o null. */
    var lastRejection: TapRejectionEvent? = null
        private set

    /**
     * Estado limpio al empezar cada pregunta. Si ya hay un fondo medido (de la
     * pregunta anterior), el STA/LTA se reanuda desde el sin warmup: antes cada
     * pregunta tenia 1 s sordo tras la voz y el golpe de quien responde rapido
     * no contaba (NOTE 60, 02:14:27: razon 4.3-11.6 sin contar).
     */
    fun reset() {
        if (quietLta > 0.0) staLta.restartFrom(quietLta) else staLta.reset()
        hpLastTs = Long.MIN_VALUE
        preLevel = quietLta
        preInitialized = quietLta > 0.0
        onsetPre = quietLta
        prevDynamic = 0.0
        clearEvent()
        warmupTriggerSeen = false
        lastTapNs = Long.MIN_VALUE
        lastSample = null
        lastRejection = null
    }

    /** Olvida tambien el fondo medido. Al empezar un triaje nuevo. */
    fun resetBaseline() {
        quietLta = 0.0
        staLta.reset()
        reset()
    }

    /**
     * Procesa una muestra del acelerometro.
     *
     * @param timestampNs SensorEvent.timestamp (ns)
     * @return true si esta muestra confirma un golpe nuevo
     */
    fun process(timestampNs: Long, ax: Double, ay: Double, az: Double): Boolean {
        lastRejection = null
        val x = doubleArrayOf(ax, ay, az)
        if (hpLastTs == Long.MIN_VALUE || timestampNs <= hpLastTs) {
            for (i in 0..2) { hpPrevIn[i] = x[i]; hpPrevOut[i] = 0.0 }
            hpLastTs = timestampNs
            return false
        }
        val dt = (timestampNs - hpLastTs) / 1e9
        hpLastTs = timestampNs
        val alpha = hpRc / (hpRc + dt)
        var sumSq = 0.0
        for (i in 0..2) {
            val y = alpha * (hpPrevOut[i] + x[i] - hpPrevIn[i])
            hpPrevIn[i] = x[i]; hpPrevOut[i] = y
            sumSq += y * y
        }
        val dynamic = sqrt(sumSq)
        lastDynamic = dynamic

        // Fondo corto ANTES de que empiece la subida: el STA/LTA dispara 1-3
        // muestras despues del inicio del golpe, y para entonces el promedio
        // corto ya incluye el propio golpe. Se congela al cruzar TAIL_QUIET_MS2.
        val preBefore = if (preInitialized) preLevel else dynamic
        if (dynamic >= TAIL_QUIET_MS2 && prevDynamic < TAIL_QUIET_MS2) onsetPre = preBefore
        prevDynamic = dynamic
        preLevel = if (preInitialized) preLevel + (dynamic - preLevel) / PRE_WINDOW_SAMPLES else dynamic
        preInitialized = true

        // Candidato pendiente: ¿fue corto, como un golpe?
        if (pending) {
            lowRun = if (dynamic < TAIL_QUIET_MS2) lowRun + 1 else 0
            if (lowRun >= REARM_SAMPLES) {
                // El golpe ya decayo: se cuenta y el detector se rearma
                staLta.restartFrom(eventBackground)
                clearEvent()
                return true
            }
            if (timestampNs - pendingStartNs > (MAX_IMPULSE_MS + REARM_SAMPLES * 5) * NS_PER_MS) {
                pending = false
                eventDone = true
                lastRejection = TapRejectionEvent(TapRejection.MOTION, max(eventPeak, dynamic), eventBackground)
            }
        }

        val sample = staLta.process(dynamic)
        lastSample = sample

        if (!sample.isInEvent) {
            if (eventOpen && !eventDone && !pending && lastRejection == null) {
                lastRejection = TapRejectionEvent(TapRejection.BELOW_FLOOR, eventPeak, eventBackground)
            }
            if (!staLta.isWarmedUp && sample.ratio >= triggerRatio && !warmupTriggerSeen) {
                warmupTriggerSeen = true
                lastRejection = TapRejectionEvent(TapRejection.WARMUP, dynamic, sample.lta)
            }
            if (eventOpen && !pending) clearEvent()
            if (!pending) quietLta = sample.lta
            return false
        }

        if (!eventOpen) {
            eventOpen = true
            eventBackground = quietLta
        }
        eventPeak = max(eventPeak, dynamic)

        if (!eventDone && !pending && dynamic >= minDynamicMs2 &&
            (lastTapNs == Long.MIN_VALUE || timestampNs - lastTapNs > debounceMs * NS_PER_MS)
        ) {
            if (eventBackground > stillMaxLtaMs2 || onsetPre > stillMaxLtaMs2) {
                eventDone = true
                lastRejection = TapRejectionEvent(TapRejection.MOTION, dynamic, max(eventBackground, onsetPre))
            } else {
                pending = true
                pendingStartNs = timestampNs
                lowRun = 0
                lastTapNs = timestampNs
            }
        }
        return false
    }

    private fun clearEvent() {
        eventOpen = false
        eventDone = false
        eventPeak = 0.0
        pending = false
        lowRun = 0
    }

    companion object {
        private const val NS_PER_MS = 1_000_000L
        /** 4 muestras a 200 Hz = 20 ms bajo [TAIL_QUIET_MS2]: el golpe ya decayo. */
        const val REARM_SAMPLES = 4
        /** Nivel de "ya paso el golpe" (m/s^2). NOTE 60: la cola baja de 1 m/s^2 en 25-40 ms. */
        const val TAIL_QUIET_MS2 = 1.0
        /** Lo mas que dura un golpe sobre [TAIL_QUIET_MS2]: 2x lo medido (40 ms). */
        const val MAX_IMPULSE_MS = 80L
        /** Fondo corto: ~10 muestras = 50 ms a 200 Hz antes del golpe. */
        const val PRE_WINDOW_SAMPLES = 10.0
    }
}
