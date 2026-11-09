package com.banshee.android.core.seismic

import com.banshee.android.core.acoustic.SeismicFrame
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Simulador del canal sismico: lo que el acelerometro del rescatista mide
 * cuando el LRA de la victima transmite una trama OOK a traves de escombros.
 *
 * Modela la senal REAL del hardware, no una idealizada:
 *   - El LRA vibra a su resonancia [lraResonanceHz] durante cada simbolo "1".
 *   - El acelerometro muestrea a [sampleRate]. Se muestrea la senal tal cual,
 *     asi que el aliasing ocurre igual que en el telefono.
 *   - El LRA vibra en el plano del telefono (eje X); la gravedad esta en Z.
 *
 * Canal:
 *   1. ATENUACION: coeficiente alpha(f) = f/100 dB/m. La malla de acero no suma
 *      perdida (sin fuente para hacerlo; ver attenuationDb).
 *      Son coeficientes de MODELO pendientes de calibrar con la prueba fisica
 *      (madera -> concreto -> concreto con malla). No son datos medidos.
 *   2. MULTITRAYECTO: 8 ecos retrasados 1-20 muestras con ganancia decreciente.
 *   3. RUIDO: piso ABSOLUTO por eje (sensor + vibracion ambiental). No depende
 *      de la profundidad. [sourceSnrDb] es el SNR por muestra en contacto
 *      directo (0 m); a mayor profundidad la senal baja y el ruido no.
 */
class SeismicChannelSimulator(
    private val rubbleDepthMeters: Double = 5.0,
    private val hasRebarMesh: Boolean = false,
    private val sourceSnrDb: Double = -6.0,
    private val lraResonanceHz: Double = DEFAULT_LRA_RESONANCE_HZ,
    private val sampleRate: Double = SeismicReceiver.SAMPLE_RATE,
    private val echoCount: Int = 8,
    private val seed: Long = 42L
) {

    companion object {
        // Valor de modelo para el simulador. La resonancia real se registra en
        // el log del transmisor (Vibrator.getResonantFrequency) y varia por modelo.
        const val DEFAULT_LRA_RESONANCE_HZ = 175.0
        const val GRAVITY = 9.81
        private const val SOURCE_AMPLITUDE = 1.0
    }

    private val rng = Random(seed)

    val attenuationDb: Double
        get() {
            // Malla de acero: 0 dB extra. Fuente: tesis (https://d-nb.info/1286979579/34),
            // la varilla REDUCE el amortiguamiento del concreto sin grietas y no se
            // hallo relacion con la cuantia. Los +6 dB anteriores no tenian fuente.
            return (lraResonanceHz / 100.0) * rubbleDepthMeters
        }

    /** SNR por muestra que llega al receptor por el camino directo. */
    val receivedSnrDb: Double get() = sourceSnrDb - attenuationDb

    /**
     * Genera la grabacion del acelerometro para una trama.
     *
     * @param symbols Simbolos OOK de [SeismicFrame.symbols]
     * @param leadInMs Silencio antes de la trama (el receptor ya escuchaba)
     * @param tailMs   Silencio despues de la trama
     */
    fun propagate(symbols: IntArray, leadInMs: Long = 2_000L, tailMs: Long = 2_000L): ChannelRecording {
        val totalMs = leadInMs + symbols.size * SeismicFrame.SLOT_MS + tailMs
        val n = (totalMs * sampleRate / 1000.0).toInt()
        val phase = rng.nextDouble(0.0, 2 * PI)

        // 1. Senal del LRA en la fuente, muestreada (con aliasing real)
        val source = DoubleArray(n) { i ->
            val tMs = i * 1000.0 / sampleRate
            val rel = tMs - leadInMs
            if (rel < 0) return@DoubleArray 0.0
            val slot = (rel / SeismicFrame.SLOT_MS).toInt()
            if (slot >= symbols.size || symbols[slot] != 1) return@DoubleArray 0.0
            val local = rel - slot * SeismicFrame.SLOT_MS
            if (local >= SeismicFrame.SYMBOL_ON_MS) return@DoubleArray 0.0
            SOURCE_AMPLITUDE * sin(2 * PI * lraResonanceHz * (tMs / 1000.0) + phase)
        }

        // 2. Atenuacion
        val gain = 10.0.pow(-attenuationDb / 20.0)
        val attenuated = DoubleArray(n) { source[it] * gain }

        // 3. Multitrayecto
        val received = attenuated.copyOf()
        for (echo in 1..echoCount) {
            val delay = rng.nextInt(1, 20)
            val g = 0.6 / echo * rng.nextDouble(0.5, 1.0)
            for (i in 0 until n - delay) received[i + delay] += attenuated[i] * g
        }

        // 4. Ruido absoluto por eje, referido a la potencia en la fuente
        val sourcePower = SOURCE_AMPLITUDE * SOURCE_AMPLITUDE / 2.0
        val sigma = sqrt(sourcePower / 10.0.pow(sourceSnrDb / 10.0))

        val dtNs = (1e9 / sampleRate).toLong()
        return ChannelRecording(
            timestampsNs = LongArray(n) { it * dtNs },
            ax = DoubleArray(n) { received[it] + gaussian() * sigma },
            ay = DoubleArray(n) { gaussian() * sigma },
            az = DoubleArray(n) { GRAVITY + gaussian() * sigma },
            frameStartNs = leadInMs * 1_000_000L,
            attenuationDb = attenuationDb,
            receivedSnrDb = receivedSnrDb
        )
    }

    /** Ruido gaussiano via Box-Muller. */
    private fun gaussian(): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-12)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * kotlin.math.cos(2.0 * PI * u2)
    }
}

/** Muestras del acelerometro simulado (mismas unidades que SensorEvent.values). */
class ChannelRecording(
    val timestampsNs: LongArray,
    val ax: DoubleArray,
    val ay: DoubleArray,
    val az: DoubleArray,
    val frameStartNs: Long,
    val attenuationDb: Double,
    val receivedSnrDb: Double
)
