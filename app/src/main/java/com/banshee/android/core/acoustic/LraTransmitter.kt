package com.banshee.android.core.acoustic

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.VibratorManager
import android.os.Vibrator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Transmisor sismico via Actuador Resonante Lineal (LRA).
 *
 * PRINCIPIO DE OPERACION:
 * En lugar de usar el altavoz (que emite ondas de presion aerea con una
 * perdida de transmision del 99.9% en la interfaz aire-concreto), BANSHEE
 * utiliza el motor LRA del smartphone como bocina sismica.
 *
 * El LRA es un sistema masa-resorte electromagnetico con frecuencia de
 * resonancia natural entre 150-250 Hz. Cuando el telefono esta apoyado
 * sobre el escombro, la masa oscilante inyecta energia mecanica directamente
 * en la estructura: acoplamiento estructural en vez de acoplamiento aereo.
 *
 * MODULACION: OOK sobre la resonancia del LRA (ver [SeismicFrame]).
 * Cada simbolo "1" es UN createOneShot de SYMBOL_ON_MS a amplitud maxima; cada
 * "0" es silencio. createWaveform se ignora en silencio en chips sin control
 * de amplitud (Unisoc/MediaTek, incidente 2), por eso no se usa.
 *
 * TEMPORIZACION: cada slot se programa contra el reloj monotono desde el inicio
 * de la trama. Encadenar delay() relativos acumula retraso (~1-2 ms por slot,
 * ~90-180 ms en 93 slots) y desalinea los ultimos bits en el receptor.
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

    private val txScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var txJob: Job? = null
    private var hardwareLogged = false

    /**
     * Transmite una trama BANSHEE completa: Barker-13 + 3 bytes + CRC-16, en OOK.
     *
     * @param triagePacket  Los 3 bytes de TriageResult.toBytes()
     */
    fun transmitPacket(triagePacket: ByteArray) {
        if (!vibrator.hasVibrator()) {
            Timber.w("LRA no disponible en este dispositivo")
            return
        }
        logHardwareOnce()

        val symbols = SeismicFrame.symbols(triagePacket)
        Timber.d("LRA: transmitiendo trama OOK de ${symbols.size} slots (~${symbols.size * SeismicFrame.SLOT_MS} ms)")
        // Evidencia para comparar con el receptor: bits del payload (datos + CRC)
        Timber.d("LRA: payloadTx=${SeismicFrame.payloadBits(triagePacket).joinToString("")}")

        txJob?.cancel()
        txJob = txScope.launch {
            val startNs = System.nanoTime()
            for (i in symbols.indices) {
                waitUntil(startNs + i * SeismicFrame.SLOT_MS * 1_000_000L)
                if (symbols[i] == 1) {
                    vibrateCompat(VibrationEffect.createOneShot(SeismicFrame.SYMBOL_ON_MS, ON_AMPLITUDE))
                }
            }
            waitUntil(startNs + symbols.size * SeismicFrame.SLOT_MS * 1_000_000L)
            Timber.i("LRA: trama completada en ${(System.nanoTime() - startNs) / 1_000_000} ms")
        }
    }

    private suspend fun waitUntil(targetNs: Long) {
        val remainingMs = (targetNs - System.nanoTime()) / 1_000_000L
        if (remainingMs > 0) delay(remainingMs)
    }

    /**
     * Registra en el log la resonancia real del LRA y si tiene control de
     * amplitud. Es la evidencia para saber a que frecuencia aliasa la senal en
     * el receptor de 200 Hz (si f_r ~ 200 Hz, el alias cae en DC y se pierde).
     */
    private fun logHardwareOnce() {
        if (hardwareLogged) return
        hardwareLogged = true
        // getResonantFrequency() existe desde API 34 (Android 14); antes no hay como leerla y queda NaN.
        val resonance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            vibrator.resonantFrequency  // NaN si el fabricante no lo reporta
        } else Float.NaN
        Timber.i("LRA: resonancia=${resonance} Hz, controlAmplitud=${vibrator.hasAmplitudeControl()}")
    }

    /**
     * Vibra por el canal de ALARMA en API 33+.
     *
     * La "vibracion haptica" (canal por defecto de Vibrator) suele estar
     * desactivada por el usuario en ajustes del sistema, lo que SILENCIABA la
     * transmision en dispositivos reales. El canal de alarma casi nunca se
     * desactiva, por lo que la senal sismica del LRA se percibe siempre.
     */
    private fun vibrateCompat(effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= 33) {
            val attrs = android.os.VibrationAttributes.createForUsage(
                android.os.VibrationAttributes.USAGE_ALARM
            )
            vibrator.vibrate(effect, attrs)
        } else {
            vibrator.vibrate(effect)
        }
    }

    /**
     * Detiene la transmision activa del LRA.
     */
    fun stopTransmission() {
        txJob?.cancel()
        vibrator.cancel()
        Timber.i("LRA: transmision detenida")
    }

    companion object {
        const val BEACON_INTERVAL_MS = 30_000L  // Transmite cada 30 segundos
        private const val ON_AMPLITUDE = 255    // Maxima energia por simbolo
    }
}
