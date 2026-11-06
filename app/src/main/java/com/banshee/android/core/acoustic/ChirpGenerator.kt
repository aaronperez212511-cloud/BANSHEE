package com.banshee.android.core.acoustic

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Generador de señales Chirp Spread Spectrum (CSS) para transmisión sísmica.
 *
 * FUNDAMENTO FÍSICO:
 * Un chirp lineal es un barrido continuo de frecuencia f(t) = f0 + k*t donde:
 *   - f0 = frecuencia inicial (Hz)
 *   - k  = tasa de barrido (Hz/s)
 *   - t  = tiempo (s)
 *
 * Ventajas sobre FSK convencional en escombros:
 *   1. Resiliencia al desvanecimiento multitrayecto — la energía está dispersa
 *      en frecuencia, por lo que un eco destructivo afecta solo una fracción
 *      de la duración del pulso
 *   2. Ganancia de procesamiento via filtro adaptado — la cross-correlación
 *      colapsa toda la energía del pulso largo en un pico único
 *   3. Compatible con la banda de resonancia del LRA (150–250 Hz)
 *
 * @param sampleRate  Tasa de muestreo para el VibrationEffect (Hz). Nota: el
 *                    LRA de Android acepta patrones de amplitud, no muestras PCM;
 *                    aquí generamos la secuencia de on/off en ms.
 */
class ChirpGenerator(
    private val startFreqHz: Double = FREQ_START_HZ,
    private val endFreqHz: Double   = FREQ_END_HZ,
    private val durationMs: Long    = CHIRP_DURATION_MS
) {

    companion object {
        // Banda de resonancia del LRA en smartphones modernos
        const val FREQ_START_HZ    = 100.0
        const val FREQ_END_HZ      = 250.0
        const val CHIRP_DURATION_MS = 200L   // 200 ms por chirp

        // Resolución temporal de los pulsos VibrationEffect
        private const val PULSE_RESOLUTION_MS = 1L
    }

    /**
     * Genera la secuencia de tiempos [off, on, off, on, ...] en milisegundos
     * para VibrationEffect.createWaveform(), modulando el LRA con el perfil
     * de amplitud del chirp lineal.
     *
     * La amplitud del LRA no es PCM continuo — se codifica como PWM:
     * el ancho del pulso ON en cada ciclo representa la amplitud instantánea.
     *
     * @return Par de (timings: LongArray, amplitudes: IntArray) para createWaveform
     */
    fun generateWaveform(): Pair<LongArray, IntArray> {
        val k = (endFreqHz - startFreqHz) / (durationMs / 1000.0)  // tasa de barrido Hz/s

        val timings    = mutableListOf<Long>()
        val amplitudes = mutableListOf<Int>()

        var t = 0.0
        val dt = PULSE_RESOLUTION_MS / 1000.0  // Δt en segundos

        while (t < durationMs / 1000.0) {
            // Frecuencia instantánea del chirp
            val freq = startFreqHz + k * t

            // Período del ciclo actual en ms
            val periodMs = (1000.0 / freq).coerceAtLeast(PULSE_RESOLUTION_MS.toDouble())

            // Amplitud del chirp lineal: envolvente plana (puede modificarse a Gaussian)
            val amplitude = 255

            // Tiempo ON = mitad del período (duty cycle 50%)
            val onTimeMs  = (periodMs / 2).roundToInt().toLong().coerceAtLeast(1L)
            val offTimeMs = (periodMs / 2).roundToInt().toLong().coerceAtLeast(1L)

            timings.add(offTimeMs)
            amplitudes.add(0)
            timings.add(onTimeMs)
            amplitudes.add(amplitude)

            t += periodMs / 1000.0
        }

        return Pair(timings.toLongArray(), amplitudes.toIntArray())
    }

    /**
     * Genera la plantilla matemática del chirp como array de muestras PCM
     * normalizadas [-1.0, 1.0], usada por el filtro adaptado en el receptor
     * para la correlación cruzada.
     *
     * @param sampleRate Tasa de muestreo del acelerómetro receptor (Hz)
     * @return Array de muestras del chirp de referencia
     */
    fun generateReferenceTemplate(sampleRate: Double = 200.0): DoubleArray {
        val numSamples = (sampleRate * durationMs / 1000.0).toInt()
        val k = (endFreqHz - startFreqHz) / (durationMs / 1000.0)
        val template = DoubleArray(numSamples)

        for (i in 0 until numSamples) {
            val t = i / sampleRate
            val phase = 2.0 * PI * (startFreqHz * t + 0.5 * k * t * t)
            template[i] = cos(phase)
        }

        return template
    }
}
