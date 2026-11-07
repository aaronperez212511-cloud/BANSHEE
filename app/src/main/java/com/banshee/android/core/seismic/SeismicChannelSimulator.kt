package com.banshee.android.core.seismic

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Simulador del canal de propagación sísmica en escombros.
 *
 * Modela los tres fenómenos físicos irrefutables que degradan las ondas
 * mecánicas al atravesar medios porosos y heterogéneos (concreto, varilla,
 * vacíos), permitiendo validar el pipeline DSP de BANSHEE sin hardware:
 *
 *   1. ATENUACIÓN DEPENDIENTE DE LA FRECUENCIA
 *      La atenuación en concreto crece casi exponencialmente con la frecuencia.
 *      A ~3 dB/m para las frecuencias bajas del LRA (100–250 Hz), mucho menor
 *      que los >30 dB/m que sufriría un tono de 3 kHz. Este modelo confirma
 *      por qué BANSHEE usa frecuencias bajas.
 *
 *   2. PROPAGACIÓN MULTITRAYECTO
 *      La pila de escombros genera miles de ecos solapados. Se modela como
 *      una respuesta al impulso con múltiples reflexiones atenuadas y
 *      retrasadas aleatoriamente.
 *
 *   3. RUIDO DE FONDO SÍSMICO
 *      Ruido gaussiano aditivo que simula la vibración ambiental de la zona
 *      de desastre (maquinaria, réplicas, movimiento de escombros).
 *
 * El objetivo es demostrar que el CSS + filtro adaptado recupera la señal
 * incluso con SNR negativo, donde FSK convencional fallaría por completo.
 */
class SeismicChannelSimulator(
    private val rubbleDepthMeters: Double = 5.0,
    private val hasRebarMesh: Boolean = false,
    private val noiseSnrDb: Double = -6.0,
    private val seed: Long = 42L
) {

    private val rng = Random(seed)

    /**
     * Procesa una señal transmitida a través del canal sísmico simulado.
     *
     * @param transmittedSignal  Muestras de la señal del LRA (chirps + Barker)
     * @param carrierFreqHz      Frecuencia central para el cálculo de atenuación
     * @return Señal degradada tal como la recibiría el acelerómetro
     */
    fun propagate(
        transmittedSignal: DoubleArray,
        carrierFreqHz: Double = 175.0
    ): SimulationResult {
        // 1. Atenuación dependiente de frecuencia y profundidad
        val attenuatedSignal = applyFrequencyAttenuation(transmittedSignal, carrierFreqHz)

        // 2. Propagación multitrayecto (ecos)
        val multipathSignal = applyMultipath(attenuatedSignal)

        // 3. Ruido de fondo sísmico aditivo
        val noisySignal = applyNoise(multipathSignal)

        // Calcular métricas del canal
        val signalPower = attenuatedSignal.map { it * it }.average()
        val noisePower = noisySignal.indices
            .map { (noisySignal[it] - (multipathSignal.getOrElse(it) { 0.0 })) }
            .map { it * it }
            .average()
        val measuredSnr = if (noisePower > 0) 10 * Math.log10(signalPower / noisePower) else 0.0

        return SimulationResult(
            degradedSignal = noisySignal,
            attenuationDb = computeAttenuationDb(carrierFreqHz),
            measuredSnrDb = measuredSnr,
            carrierFreqHz = carrierFreqHz
        )
    }

    /**
     * Aplica atenuación exponencial dependiente de la frecuencia.
     *
     * Coeficiente de atenuación α(f) ≈ α0 * (f / f_ref)
     * donde a 3 kHz α ≈ 3 dB/m, escalando linealmente con la frecuencia.
     * El factor de malla de acero añade pérdida adicional por jaula de Faraday
     * acústica (dispersión en las interfaces metal-concreto).
     */
    private fun applyFrequencyAttenuation(signal: DoubleArray, freqHz: Double): DoubleArray {
        val attenuationDb = computeAttenuationDb(freqHz)
        val linearGain = exp(-attenuationDb / 8.686)  // dB → factor lineal (20*log10 → neper)
        return DoubleArray(signal.size) { signal[it] * linearGain }
    }

    /**
     * Calcula la atenuación total en dB según frecuencia, profundidad y malla.
     */
    private fun computeAttenuationDb(freqHz: Double): Double {
        // Coeficiente base: ~1 dB/m por cada 100 Hz en concreto denso
        val alphaPerMeter = (freqHz / 100.0) * 1.0
        var totalDb = alphaPerMeter * rubbleDepthMeters

        // La malla de acero añade pérdida por dispersión en interfaces
        if (hasRebarMesh) {
            totalDb += 6.0  // ~6 dB adicionales por jaula de Faraday acústica
        }

        return totalDb
    }

    /**
     * Simula la propagación multitrayecto: la señal llega como múltiples
     * ecos solapados, retrasados y atenuados. El CSS es resiliente a esto
     * porque el filtro adaptado colapsa la energía dispersa en un pico.
     */
    private fun applyMultipath(signal: DoubleArray): DoubleArray {
        val numEchoes = 8
        val output = signal.copyOf()

        for (echo in 1..numEchoes) {
            val delay = rng.nextInt(1, 20)              // retraso en muestras
            val gain = 0.6 / echo * rng.nextDouble(0.5, 1.0)  // atenuación del eco
            for (i in signal.indices) {
                if (i + delay < output.size) {
                    output[i + delay] += signal[i] * gain
                }
            }
        }

        return output
    }

    /**
     * Añade ruido gaussiano de fondo para alcanzar el SNR objetivo.
     */
    private fun applyNoise(signal: DoubleArray): DoubleArray {
        val signalPower = signal.map { it * it }.average().coerceAtLeast(1e-12)
        val targetNoisePower = signalPower / Math.pow(10.0, noiseSnrDb / 10.0)
        val noiseStdDev = sqrt(targetNoisePower)

        return DoubleArray(signal.size) {
            signal[it] + gaussianNoise() * noiseStdDev
        }
    }

    /**
     * Genera ruido gaussiano via transformada Box-Muller.
     */
    private fun gaussianNoise(): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-12)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * Math.cos(2.0 * Math.PI * u2)
    }
}

/**
 * Resultado de una simulación de propagación sísmica.
 */
data class SimulationResult(
    val degradedSignal: DoubleArray,
    val attenuationDb: Double,
    val measuredSnrDb: Double,
    val carrierFreqHz: Double
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SimulationResult) return false
        return degradedSignal.contentEquals(other.degradedSignal)
    }

    override fun hashCode(): Int = degradedSignal.contentHashCode()
}
