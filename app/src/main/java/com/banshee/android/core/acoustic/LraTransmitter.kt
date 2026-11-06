package com.banshee.android.core.acoustic

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.VibratorManager
import android.os.Vibrator
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Transmisor sísmico via Actuador Resonante Lineal (LRA).
 *
 * PRINCIPIO DE OPERACIÓN:
 * En lugar de usar el altavoz (que emite ondas de presión aérea con una
 * pérdida de transmisión del 99.9% en la interfaz aire-concreto), BANSHEE
 * utiliza el motor LRA del smartphone como bocina sísmica.
 *
 * El LRA es un sistema masa-resorte electromagnético con frecuencia de
 * resonancia natural entre 150–250 Hz. Cuando el teléfono está apoyado
 * sobre el escombro, la masa oscilante inyecta energía mecánica directamente
 * en la estructura — acoplamiento estructural vs. acoplamiento aéreo.
 *
 * Ventajas físicas:
 *   - Frecuencias bajas → atenuación sísmica exponencialmente menor que 3 kHz
 *   - Acoplamiento directo → evita la pérdida de impedancia aire/concreto
 *   - API 26+ permite modulación PWM via VibrationEffect.createWaveform()
 */
@Singleton
class LraTransmitter @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val vibrator: Vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    private val chirpGen = ChirpGenerator()

    /**
     * Transmite un paquete BANSHEE completo:
     *   1. Preámbulo Barker-13 (sincronización del receptor)
     *   2. Payload de triaje codificado en CSS chirps
     *
     * @param triagePacket  Bytes del paquete de triaje (máx 8 bytes)
     */
    fun transmitPacket(triagePacket: ByteArray) {
        if (!vibrator.hasVibrator()) {
            Timber.w("LRA no disponible en este dispositivo")
            return
        }

        Timber.d("LRA: iniciando transmisión de paquete de ${triagePacket.size} bytes")

        // 1. Construir secuencia Barker (preámbulo de sincronización)
        val (barkerTimings, barkerAmplitudes) = BarkerCode.toVibrationSequence()

        // 2. Codificar payload en bits → chirps CSS
        val (payloadTimings, payloadAmplitudes) = encodePayload(triagePacket)

        // 3. Concatenar: [Barker preámbulo] + [gap] + [payload]
        val gapTimings    = longArrayOf(100L)
        val gapAmplitudes = intArrayOf(0)

        val allTimings = barkerTimings + gapTimings + payloadTimings
        val allAmplitudes = barkerAmplitudes + gapAmplitudes + payloadAmplitudes

        // 4. Crear y disparar VibrationEffect
        val effect = VibrationEffect.createWaveform(allTimings, allAmplitudes, -1)
        vibrator.vibrate(effect)

        Timber.i("LRA: transmisión completada — ${allTimings.size} segmentos, duración ~${allTimings.sum()} ms")
    }

    /**
     * Transmisión de beacon periódico: repite el paquete cada [intervalMs].
     * Continúa hasta que se llame a [stopTransmission].
     *
     * El bucle de repetición es gestionado por BansheeBeaconService
     * con una coroutine en el scope del ForegroundService.
     *
     * @param triagePacket  Paquete de triaje a transmitir
     * @param repeatCount   Número de transmisiones (-1 = indefinido)
     * @param intervalMs    Intervalo entre transmisiones en ms
     */
    fun transmitBeacon(
        triagePacket: ByteArray,
        repeatCount: Int = -1,
        intervalMs: Long = BEACON_INTERVAL_MS
    ) {
        val (barkerTimings, barkerAmplitudes) = BarkerCode.toVibrationSequence()
        val (payloadTimings, payloadAmplitudes) = encodePayload(triagePacket)

        val allTimings    = barkerTimings + longArrayOf(100L) + payloadTimings + longArrayOf(intervalMs)
        val allAmplitudes = barkerAmplitudes + intArrayOf(0) + payloadAmplitudes + intArrayOf(0)

        // repeat = número de repeticiones, -1 = loop indefinido
        val effect = VibrationEffect.createWaveform(allTimings, allAmplitudes, 0)
        vibrator.vibrate(effect)
    }

    /**
     * Detiene la transmisión activa del LRA.
     */
    fun stopTransmission() {
        vibrator.cancel()
        Timber.i("LRA: transmisión detenida")
    }

    /**
     * Codifica un array de bytes en una secuencia de vibraciones CSS.
     * Cada bit se representa con un chirp (1) o silencio (0).
     */
    private fun encodePayload(data: ByteArray): Pair<LongArray, IntArray> {
        val (chirpTimings, chirpAmplitudes) = chirpGen.generateWaveform()
        val chirpDurationMs = ChirpGenerator.CHIRP_DURATION_MS
        val timings    = mutableListOf<Long>()
        val amplitudes = mutableListOf<Int>()

        for (byte in data) {
            for (bit in 7 downTo 0) {
                val isOne = (byte.toInt() ushr bit) and 1 == 1
                if (isOne) {
                    timings.addAll(chirpTimings.toList())
                    amplitudes.addAll(chirpAmplitudes.toList())
                } else {
                    timings.add(chirpDurationMs)
                    amplitudes.add(0)
                }
                // Gap entre bits
                timings.add(BIT_GAP_MS)
                amplitudes.add(0)
            }
        }

        return Pair(timings.toLongArray(), amplitudes.toIntArray())
    }

    companion object {
        const val BEACON_INTERVAL_MS = 30_000L  // Transmite cada 30 segundos
        const val BIT_GAP_MS         = 50L      // Gap entre bits en ms
    }
}
