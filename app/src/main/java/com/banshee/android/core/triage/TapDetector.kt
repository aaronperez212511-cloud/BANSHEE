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
 *     sensor y todo movimiento por debajo de su frecuencia de corte.
 *  2. STA/LTA: el golpe se detecta por su contraste con el ruido de fondo, no
 *     por un umbral fijo en g. Un golpe = un evento STA/LTA cuyo pico supera
 *     el piso absoluto [minDynamicMs2].
 *  3. Rearme: tras contar un golpe, en cuanto la senal vuelve bajo el piso
 *     [REARM_SAMPLES] muestras seguidas, el STA/LTA se reanuda desde el fondo
 *     de antes del golpe. Un segundo golpe a 200-400 ms dispara su propio
 *     evento (D4). [debounceMs] evita contar dos veces el mismo golpe.
 *
 * Sin ventana ciega: el motor ya NO vibra por cada golpe mientras se cuentan.
 * La vibracion por golpe llegaba ~100-150 ms despues (latencia del vibrador
 * del NOTE 60), caia al terminar la ventana ciega de 160 ms y se contaba como
 * otro golpe, que vibraba otra vez: 1-2 golpes reales se leian como 3-4
 * ("ambiguo, se repite"; logcat 10 nov 2026 02:13:20). La confirmacion ahora
 * se da una vez, ya decidida la respuesta y con la escucha cerrada.
 *
 * Sin filtro de "telefono en movimiento": un intento (10 nov 2026) rechazo
 * golpes reales. Un golpe fuerte del NOTE 60 sobre la mesa quedo > 1 m/s^2
 * ~100 ms (03:17:16). Separar un golpe de mover el telefono necesita una
 * prueba etiquetada (golpes y movimientos grabados por separado): no se ha hecho.
 *
 * El tiempo es el timestamp del sensor (ns, monotono). El reloj de pared
 * (System.currentTimeMillis) puede saltar hacia atras con una sincronia de
 * red y dejaba el detector sordo.
 */
class TapDetector(
    sampleRateHz: Double = 200.0,
    highPassHz: Double = TriageEngine.TAP_HIGH_PASS_HZ,
    private val minDynamicMs2: Double = TriageEngine.TAP_MIN_DYNAMIC_MS2,
    private val debounceMs: Long = TriageEngine.TAP_DEBOUNCE_MS
) {
    // Ventanas STA/LTA y razones de disparo: valores heredados del commit 53b87eb (7 nov 2026,
    // "STA/LTA recursive detector"). No hay medicion documentada que los respalde; se conservan
    // sin cambio hasta medirlos con muestras crudas de golpes (ver REARM_SAMPLES).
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

    private var eventOpen = false           // hay un evento STA/LTA en curso
    private var eventCounted = false        // el evento actual ya conto su golpe
    private var eventPeak = 0.0
    private var eventBackground = 0.0       // fondo medido justo antes del evento
    private var belowFloorRun = 0           // muestras seguidas bajo el piso tras un golpe
    private var warmupTriggerSeen = false
    private var lastTapNs = Long.MIN_VALUE
    private var quietLta = 0.0              // ruido de fondo de la ultima muestra fuera de evento
    private val recent = DoubleArray(RECENT_SAMPLES)   // ultimas muestras de la senal (ventana de ~60 ms)
    private var recentIdx = 0
    private var recentPeak = 0.0            // mayor valor de esa ventana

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
     * @return true si esta muestra completa un golpe nuevo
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

        // El STA/LTA dispara unas decenas de ms DESPUES de que empieza un golpe suave, cuando la
        // senal ya bajo. Se recuerda el mayor valor de los ultimos ~60 ms para juzgar el golpe
        // completo y no solo la cola que queda al disparar (un golpe de 0.6 m/s2 no se contaba).
        recent[recentIdx] = dynamic
        recentIdx = (recentIdx + 1) % RECENT_SAMPLES
        var windowMax = 0.0
        for (v in recent) if (v > windowMax) windowMax = v
        recentPeak = windowMax

        // Rearme tras un golpe contado: la senal ya volvio bajo el piso.
        if (eventOpen && eventCounted) {
            belowFloorRun = if (dynamic < minDynamicMs2) belowFloorRun + 1 else 0
            if (belowFloorRun >= REARM_SAMPLES) {
                staLta.restartFrom(eventBackground)
                clearEvent()
            }
        }

        val sample = staLta.process(dynamic)
        lastSample = sample

        if (!sample.isInEvent) {
            if (eventOpen && !eventCounted) {
                lastRejection = TapRejectionEvent(TapRejection.BELOW_FLOOR, eventPeak, eventBackground)
            }
            if (!staLta.isWarmedUp && sample.ratio >= triggerRatio && !warmupTriggerSeen) {
                warmupTriggerSeen = true
                lastRejection = TapRejectionEvent(TapRejection.WARMUP, dynamic, sample.lta)
            }
            if (eventOpen) clearEvent()
            quietLta = sample.lta
            return false
        }

        if (!eventOpen) {
            eventOpen = true
            eventBackground = quietLta
        }
        eventPeak = max(eventPeak, recentPeak)

        if (!eventCounted && recentPeak >= minDynamicMs2 &&
            (lastTapNs == Long.MIN_VALUE || timestampNs - lastTapNs > debounceMs * NS_PER_MS)
        ) {
            eventCounted = true
            belowFloorRun = 0
            lastTapNs = timestampNs
            return true
        }
        return false
    }

    private fun clearEvent() {
        eventOpen = false
        eventCounted = false
        eventPeak = 0.0
        belowFloorRun = 0
        // Que el golpe que acaba de terminar no cuente para el siguiente
        recent.fill(0.0)
        recentPeak = 0.0
    }

    companion object {
        private const val NS_PER_MS = 1_000_000L

        // PARAMETROS DE DISENO, NO MEDIDOS. Ningun registro del acelerometro a 200 Hz con
        // golpes reales respalda estos dos numeros; se fijaron al escribir el detector.
        // Medicion pendiente: grabar muestras crudas durante golpes sobre la mesa y sobre el
        // telefono, y fijarlos con ellas (docs/investigacion-vibracion.md, paso 8 del §9).

        /** Muestras seguidas bajo el piso para rearmar tras un golpe (4 a 200 Hz = 20 ms). */
        const val REARM_SAMPLES = 4
        /** Muestras de memoria del pico para juzgar un golpe suave (12 a 200 Hz = 60 ms). */
        const val RECENT_SAMPLES = 12
    }
}
