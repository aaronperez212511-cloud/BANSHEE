package com.banshee.android.core.triage

import com.banshee.android.core.seismic.StaLtaDetector
import com.banshee.android.core.seismic.StaLtaSample
import kotlin.math.sqrt

/**
 * Detector de golpes de la victima sobre el acelerometro. Kotlin puro, sin
 * Android: [TriageEngine] le pasa cada SensorEvent y las pruebas JVM le pasan
 * muestras sinteticas por el mismo camino.
 *
 * FUNDAMENTO FISICO:
 *  1. Pasa-altos de 1 polo por eje ([highPassHz]): quita gravedad, offset del
 *     sensor y el movimiento lento de la mano (< 10 Hz). El golpe es un
 *     impulso de pocos ms y pasa entero.
 *  2. STA/LTA: el golpe se detecta por su contraste con el ruido de fondo, no
 *     por un umbral fijo en g. Un golpe = un evento STA/LTA cuyo pico supera
 *     el piso absoluto [minDynamicMs2].
 *  3. Ventana ciega de [blindWindowMs] tras cada golpe contado: la vibracion de
 *     confirmacion sacude el mismo acelerometro y no debe contarse como golpe.
 *     Al terminar, el STA/LTA se reanuda desde el ruido de fondo medido ANTES
 *     del golpe. Sin eso el STA quedaba congelado en el nivel del golpe, el
 *     detector seguia "dentro" del primer evento 150-400 ms mas y un segundo
 *     golpe a 200-400 ms no contaba: un NO se leia como SÍ.
 *
 * El tiempo es el timestamp del sensor (ns, monotono). El reloj de pared
 * (System.currentTimeMillis) puede saltar hacia atras con una sincronia de
 * red y dejaba el detector sordo.
 *
 * @param blindWindowMs ms sin escuchar tras cada golpe contado (0 si no hay vibrador)
 */
class TapDetector(
    private val blindWindowMs: Long,
    sampleRateHz: Double = 200.0,
    highPassHz: Double = TriageEngine.TAP_HIGH_PASS_HZ,
    private val minDynamicMs2: Double = TriageEngine.TAP_MIN_DYNAMIC_MS2,
    private val debounceMs: Long = TriageEngine.TAP_DEBOUNCE_MS
) {
    private val staLta = StaLtaDetector(
        sampleRateHz = sampleRateHz,
        staWindowSec = 0.15,
        ltaWindowSec = 3.0,
        triggerRatio = 4.0,
        detriggerRatio = 1.5
    )

    // Pasa-altos de 1 polo por eje
    private var hpLastTs = Long.MIN_VALUE
    private val hpPrevIn = DoubleArray(3)
    private val hpPrevOut = DoubleArray(3)
    private val hpRc = 1.0 / (2.0 * Math.PI * highPassHz)

    private var eventCounted = false        // el evento STA/LTA actual ya conto su golpe
    private var lastTapNs = Long.MIN_VALUE
    private var blindUntilNs = Long.MIN_VALUE  // fin de la ventana ciega en curso
    private var quietLta = 0.0              // ruido de fondo de la ultima muestra fuera de evento

    /** Ultima magnitud dinamica (m/s^2) y ultima muestra STA/LTA, para diagnostico. */
    var lastDynamic = 0.0
        private set
    var lastSample: StaLtaSample? = null
        private set

    /** Estado limpio al empezar cada pregunta: recalibra el ruido de fondo. */
    fun reset() {
        staLta.reset()
        hpLastTs = Long.MIN_VALUE
        eventCounted = false
        lastTapNs = Long.MIN_VALUE
        blindUntilNs = Long.MIN_VALUE
        quietLta = 0.0
        lastSample = null
    }

    /**
     * Procesa una muestra del acelerometro.
     *
     * @param timestampNs SensorEvent.timestamp (ns)
     * @return true si esta muestra completa un golpe nuevo
     */
    fun process(timestampNs: Long, ax: Double, ay: Double, az: Double): Boolean {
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

        // Ventana ciega: el pasa-altos ya se actualizo (sigue al dia); el
        // STA/LTA no recibe estas muestras.
        if (blindUntilNs != Long.MIN_VALUE) {
            if (timestampNs < blindUntilNs) return false
            blindUntilNs = Long.MIN_VALUE
            staLta.restartFrom(quietLta)
            eventCounted = false
        }

        val sample = staLta.process(dynamic)
        lastSample = sample
        if (!sample.isInEvent) {
            eventCounted = false
            quietLta = sample.lta
        }
        if (sample.isInEvent && !eventCounted && dynamic >= minDynamicMs2 &&
            (lastTapNs == Long.MIN_VALUE || timestampNs - lastTapNs > debounceMs * NS_PER_MS)
        ) {
            eventCounted = true
            lastTapNs = timestampNs
            if (blindWindowMs > 0) blindUntilNs = timestampNs + blindWindowMs * NS_PER_MS
            return true
        }
        return false
    }

    private companion object {
        const val NS_PER_MS = 1_000_000L
    }
}
