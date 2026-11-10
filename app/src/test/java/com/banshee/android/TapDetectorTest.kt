package com.banshee.android

import com.banshee.android.core.triage.TapDetector
import com.banshee.android.core.triage.TriageEngine
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * D4: tras la ventana ciega de la vibracion de confirmacion, un segundo golpe
 * a 200-400 ms debe contar. Antes el STA/LTA quedaba congelado en el nivel del
 * primer golpe y el segundo caia "dentro" del mismo evento: NO se leia como SÍ.
 *
 * Señal sintetica a 200 Hz por el mismo camino que onSensorChanged:
 * ruido del sensor + golpe (impulso que decae) + la vibracion de confirmacion
 * que el telefono emite justo despues de cada golpe contado.
 */
class TapDetectorTest {

    private val dtNs = 5_000_000L  // 200 Hz
    private val blindMs = TriageEngine.TAP_FEEDBACK_MS + TriageEngine.FEEDBACK_SETTLE_MS

    // Parametros de la señal sintetica (no son mediciones del telefono)
    private val noiseMs2 = 0.03        // ruido por eje
    private val tapPeakMs2 = 15.0      // golpe de nudillo ~1.5 g
    private val tapDecayMs = 10.0
    private val feedbackMs2 = 3.0      // vibracion de confirmacion, alias a 30 Hz
    private val feedbackHz = 30.0
    private val feedbackDecayMs = 15.0 // decaimiento del LRA al apagarse

    /** Golpes en [tapsMs] (ms desde que empieza la escucha); devuelve cuantos contó el detector. */
    private fun countTaps(tapsMs: List<Long>, seed: Long = 7L): Int {
        val det = TapDetector(blindWindowMs = blindMs)
        val rng = java.util.Random(seed)
        val feedbackStartsNs = mutableListOf<Long>()
        val startNs = 3_000_000_000L  // 3 s de reposo: warmup y LTA asentada
        val endNs = startNs + (tapsMs.maxOrNull() ?: 0L) * 1_000_000L + 1_500_000_000L
        var count = 0
        var t = 0L
        while (t < endNs) {
            var ax = noiseMs2 * rng.nextGaussian()
            var ay = noiseMs2 * rng.nextGaussian()
            val az = 9.81 + noiseMs2 * rng.nextGaussian()
            for (tap in tapsMs) {
                val dMs = (t - startNs - tap * 1_000_000L) / 1e6
                if (dMs >= 0 && dMs < 100) ax += tapPeakMs2 * exp(-dMs / tapDecayMs)
            }
            for (f in feedbackStartsNs) {
                val dMs = (t - f) / 1e6
                if (dMs < 0 || dMs >= 200) continue
                val env = if (dMs < TriageEngine.TAP_FEEDBACK_MS) 1.0
                          else exp(-(dMs - TriageEngine.TAP_FEEDBACK_MS) / feedbackDecayMs)
                ay += feedbackMs2 * env * sin(2 * PI * feedbackHz * dMs / 1000.0)
            }
            if (det.process(t, ax, ay, az)) {
                count++
                feedbackStartsNs += t
            }
            t += dtNs
        }
        return count
    }

    @Test
    fun twoTapsAt200msIsNo() = assertDoubleTap(200)

    @Test
    fun twoTapsAt300msIsNo() = assertDoubleTap(300)

    @Test
    fun twoTapsAt400msIsNo() = assertDoubleTap(400)

    /** Un golpe es SÍ: ni su cola ni la vibracion de confirmacion cuentan como segundo. */
    @Test
    fun singleTapIsYes() {
        val count = countTaps(listOf(0L))
        assertEquals(1, count)
        assertEquals(true, TriageEngine.decideTaps(count))
    }

    private fun assertDoubleTap(gapMs: Long) {
        val count = countTaps(listOf(0L, gapMs))
        assertEquals("golpes a $gapMs ms", 2, count)
        assertEquals("golpes a $gapMs ms", false, TriageEngine.decideTaps(count))
    }
}
