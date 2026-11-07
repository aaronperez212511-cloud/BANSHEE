package com.banshee.android.core.seismic

import com.banshee.android.core.acoustic.BarkerCode
import com.banshee.android.core.acoustic.ChirpGenerator
import com.banshee.android.core.triage.TriageDecoder
import com.banshee.android.core.triage.TriageResult
import kotlin.math.PI
import kotlin.math.cos

/**
 * Simulador del pipeline DSP completo de BANSHEE, extremo a extremo.
 *
 * Valida toda la cadena sin hardware físico:
 *
 *   [TriageResult] → codificar (Barker-13 + CSS chirps)
 *                 → SeismicChannelSimulator (atenuación + multitrayecto + ruido)
 *                 → detectar Barker → filtro adaptado → demodular
 *                 → [TriageResult decodificado]
 *
 * Compara el resultado decodificado con el original para medir la tasa de
 * éxito del pipeline bajo distintas condiciones de escombros. Demuestra la
 * ventaja del CSS: recuperación correcta incluso con SNR negativo.
 */
class PipelineSimulator {

    private val chirpGen = ChirpGenerator()
    private val sampleRate = SeismicReceiver.SAMPLE_RATE

    /**
     * Ejecuta una simulación completa del pipeline.
     *
     * @param triage           Estado de triaje de la víctima a transmitir
     * @param rubbleDepthMeters Profundidad de escombros (m)
     * @param hasRebarMesh      Si hay malla de acero (jaula de Faraday)
     * @param noiseSnrDb        SNR del ruido de fondo (negativo = ruido domina)
     * @return Reporte con el resultado y las métricas del pipeline
     */
    fun simulate(
        triage: TriageResult,
        rubbleDepthMeters: Double = 5.0,
        hasRebarMesh: Boolean = false,
        noiseSnrDb: Double = -6.0,
        seed: Long = 42L
    ): PipelineReport {
        // 1. Codificar el paquete de triaje → señal transmitida
        val packet = triage.toBytes()
        val transmittedSignal = encodeToSignal(packet)

        // 2. Propagar por el canal sísmico simulado
        val channel = SeismicChannelSimulator(
            rubbleDepthMeters = rubbleDepthMeters,
            hasRebarMesh = hasRebarMesh,
            noiseSnrDb = noiseSnrDb,
            seed = seed
        )
        val simResult = channel.propagate(transmittedSignal, carrierFreqHz = 175.0)

        // 3. Detectar el preámbulo Barker en la señal degradada
        val barkerIdx = BarkerCode.detect(simResult.degradedSignal, threshold = 0.5)
        val barkerDetected = barkerIdx >= 0

        // 4. Demodular el payload con el filtro adaptado
        val decodedTriage: TriageResult? = if (barkerDetected) {
            demodulate(simResult.degradedSignal, barkerIdx, packet.size)
        } else null

        // 5. Comparar con el original
        val success = decodedTriage != null &&
                decodedTriage.priority == triage.priority &&
                decodedTriage.conscious == triage.conscious

        return PipelineReport(
            originalTriage = triage,
            decodedTriage = decodedTriage,
            barkerDetected = barkerDetected,
            success = success,
            attenuationDb = simResult.attenuationDb,
            snrDb = simResult.measuredSnrDb,
            rubbleDepthMeters = rubbleDepthMeters,
            hasRebarMesh = hasRebarMesh,
            bitErrorRate = computeBer(packet, decodedTriage?.toBytes())
        )
    }

    /**
     * Ejecuta un barrido de simulaciones a distintas profundidades para
     * generar una curva de rendimiento (útil para el demo visual).
     */
    fun sweepDepth(
        triage: TriageResult,
        maxDepthMeters: Int = 15,
        hasRebarMesh: Boolean = false
    ): List<PipelineReport> {
        return (1..maxDepthMeters).map { depth ->
            simulate(
                triage = triage,
                rubbleDepthMeters = depth.toDouble(),
                hasRebarMesh = hasRebarMesh,
                noiseSnrDb = -6.0,
                seed = depth.toLong() * 7
            )
        }
    }

    /**
     * Codifica un paquete de bytes en la señal completa: Barker-13 + payload CSS.
     */
    private fun encodeToSignal(packet: ByteArray): DoubleArray {
        val samplesPerChirp = (sampleRate * ChirpGenerator.CHIRP_DURATION_MS / 1000).toInt()
        val chirpTemplate = chirpGen.generateReferenceTemplate(sampleRate)
        val signal = mutableListOf<Double>()

        // Preámbulo Barker-13: bit +1 = chirp, bit -1 = silencio
        for (bit in BarkerCode.BARKER_13) {
            if (bit == 1) signal.addAll(chirpTemplate.toList())
            else signal.addAll(List(samplesPerChirp) { 0.0 })
        }

        // Payload: cada bit = chirp (1) o silencio (0)
        for (byte in packet) {
            for (b in 7 downTo 0) {
                val isOne = (byte.toInt() ushr b) and 1 == 1
                if (isOne) signal.addAll(chirpTemplate.toList())
                else signal.addAll(List(samplesPerChirp) { 0.0 })
            }
        }

        return signal.toDoubleArray()
    }

    /**
     * Demodula el payload aplicando el filtro adaptado (cross-correlación)
     * con la plantilla del chirp en cada posición de bit.
     */
    private fun demodulate(signal: DoubleArray, barkerIdx: Int, numBytes: Int): TriageResult? {
        val samplesPerChirp = (sampleRate * ChirpGenerator.CHIRP_DURATION_MS / 1000).toInt()
        val chirpTemplate = chirpGen.generateReferenceTemplate(sampleRate)

        // El payload empieza después del preámbulo Barker
        val payloadStart = barkerIdx + BarkerCode.BARKER_13.size * samplesPerChirp
        val bytes = mutableListOf<Byte>()
        var currentByte = 0
        var bitCount = 0

        var pos = payloadStart
        repeat(numBytes * 8) {
            if (pos + samplesPerChirp > signal.size) return@repeat
            val segment = signal.copyOfRange(pos, pos + samplesPerChirp)
            val corr = crossCorrelate(segment, chirpTemplate)
            val isOne = corr > 0.3  // umbral de decisión

            currentByte = (currentByte shl 1) or (if (isOne) 1 else 0)
            bitCount++
            if (bitCount == 8) {
                bytes.add(currentByte.toByte())
                currentByte = 0
                bitCount = 0
            }
            pos += samplesPerChirp
        }

        return if (bytes.size >= 3) TriageDecoder.decode(bytes.toByteArray()) else null
    }

    private fun crossCorrelate(signal: DoubleArray, template: DoubleArray): Double {
        val len = minOf(signal.size, template.size)
        var sum = 0.0
        var sigPow = 0.0
        var tmpPow = 0.0
        for (i in 0 until len) {
            sum += signal[i] * template[i]
            sigPow += signal[i] * signal[i]
            tmpPow += template[i] * template[i]
        }
        val denom = Math.sqrt(sigPow * tmpPow)
        return if (denom > 0) sum / denom else 0.0
    }

    /**
     * Tasa de error de bits entre el paquete original y el decodificado.
     */
    private fun computeBer(original: ByteArray, decoded: ByteArray?): Double {
        if (decoded == null) return 1.0
        val n = minOf(original.size, decoded.size)
        if (n == 0) return 1.0
        var errorBits = 0
        for (i in 0 until n) {
            val xor = original[i].toInt() xor decoded[i].toInt()
            errorBits += Integer.bitCount(xor and 0xFF)
        }
        return errorBits.toDouble() / (n * 8)
    }
}

/**
 * Reporte de una simulación del pipeline.
 */
data class PipelineReport(
    val originalTriage: TriageResult,
    val decodedTriage: TriageResult?,
    val barkerDetected: Boolean,
    val success: Boolean,
    val attenuationDb: Double,
    val snrDb: Double,
    val rubbleDepthMeters: Double,
    val hasRebarMesh: Boolean,
    val bitErrorRate: Double
)
