package com.banshee.android

import com.banshee.android.core.triage.TapDetector
import com.banshee.android.core.triage.TapRejection
import com.banshee.android.core.triage.TriageEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Detector de golpes con señal sintetica a 200 Hz, por el mismo camino que
 * onSensorChanged. Los parametros de la señal NO son mediciones; los umbrales
 * del detector si (logcat del NOTE 60, ver TapDetector).
 *
 *  - D4: un segundo golpe a 200-400 ms cuenta (2 golpes = NO).
 *  - Ya no hay vibracion por golpe mientras se cuentan: el eco del motor se
 *    contaba como otro golpe y 1-2 golpes se leian como 3-4.
 *  - Pregunta nueva: el golpe de quien responde rapido cuenta (sin 1 s sordo).
 */
class TapDetectorTest {

    private val dtNs = 5_000_000L  // 200 Hz

    private val noiseMs2 = 0.03        // ruido por eje, telefono quieto
    private val tapPeakMs2 = 15.0      // golpe de nudillo ~1.5 g
    private val tapDecayMs = 10.0

    private class Run(val count: Int, val rejections: List<TapRejection>)

    /**
     * Corre el detector [durationMs] desde [startNs]. Golpes en [tapsMs] (ms
     * desde el inicio) de pico [peak]; [axisNoise] es el ruido por eje.
     */
    private fun run(
        det: TapDetector,
        startNs: Long,
        durationMs: Long,
        tapsMs: List<Long> = emptyList(),
        peak: Double = tapPeakMs2,
        decayMs: Double = tapDecayMs,
        ringHz: Double = 0.0,
        axisNoise: Double = noiseMs2,
        rng: java.util.Random = java.util.Random(7L)
    ): Run {
        var count = 0
        val rejections = mutableListOf<TapRejection>()
        var t = startNs
        val endNs = startNs + durationMs * 1_000_000L
        while (t < endNs) {
            var ax = axisNoise * rng.nextGaussian()
            val ay = axisNoise * rng.nextGaussian()
            val az = 9.81 + axisNoise * rng.nextGaussian()
            for (tap in tapsMs) {
                val dMs = (t - startNs - tap * 1_000_000L) / 1e6
                if (dMs >= 0 && dMs < 200) {
                    val ring = if (ringHz > 0) sin(2 * PI * ringHz * dMs / 1000.0) else 1.0
                    ax += peak * exp(-dMs / decayMs) * ring
                }
            }
            if (det.process(t, ax, ay, az)) count++
            det.lastRejection?.let { rejections += it.reason }
            t += dtNs
        }
        return Run(count, rejections)
    }

    /** 3 s quieto (fondo medido) y luego los golpes. */
    private fun countTaps(tapsMs: List<Long>): Int {
        val det = TapDetector()
        run(det, 0L, 3_000)
        return run(det, 3_000_000_000L, (tapsMs.maxOrNull() ?: 0L) + 1_500, tapsMs).count
    }

    @Test
    fun twoTapsAt200msIsNo() = assertDoubleTap(200)

    @Test
    fun twoTapsAt300msIsNo() = assertDoubleTap(300)

    @Test
    fun twoTapsAt400msIsNo() = assertDoubleTap(400)

    /** Un golpe es SÍ: su cola no cuenta como segundo. */
    @Test
    fun singleTapIsYes() {
        val count = countTaps(listOf(0L))
        assertEquals(1, count)
        assertEquals(true, TriageEngine.decideTaps(count))
    }

    /**
     * Golpe fuerte que sigue vibrando ~100 ms, como el del NOTE 60 sobre la
     * mesa (10 nov 2026 03:17:16: pico 8 m/s^2, > 1 m/s^2 durante ~100 ms).
     * Cuenta UNA vez: ni se rechaza por largo ni su cola cuenta como segundo.
     */
    @Test
    fun longRingingTapCountsOnce() {
        val det = TapDetector()
        run(det, 0L, 3_000)
        val r = run(det, 3_000_000_000L, 1_500, tapsMs = listOf(0L), peak = 8.0, decayMs = 40.0, ringHz = 60.0)
        assertEquals(1, r.count)
    }

    /** Pregunta nueva: un golpe 100 ms despues de abrir la escucha cuenta. */
    @Test
    fun quickAnswerAfterNewQuestionCounts() {
        val det = TapDetector()
        run(det, 0L, 3_000)
        det.reset()  // lo que hace awaitTapResponse en cada pregunta
        val r = run(det, 10_000_000_000L, 1_500, tapsMs = listOf(100L))
        assertEquals(1, r.count)
    }

    /** Triaje nuevo sin fondo medido: el warmup sigue y el rechazo queda registrado. */
    @Test
    fun tapDuringFirstWarmupIsReported() {
        val det = TapDetector()
        det.resetBaseline()
        val r = run(det, 0L, 1_500, tapsMs = listOf(300L))
        assertEquals(0, r.count)
        assertTrue("motivo registrado: ${r.rejections}", TapRejection.WARMUP in r.rejections)
    }

    /**
     * Un golpe bajo el piso (0.25 m/s2) no cuenta y queda registrado con su motivo. Fondo
     * muy quieto para que el STA/LTA si dispare con un pico de solo 0.2.
     */
    @Test
    fun weakTapIsReportedBelowFloor() {
        val det = TapDetector()
        run(det, 0L, 3_000, axisNoise = 0.005)
        val r = run(det, 3_000_000_000L, 2_000, tapsMs = listOf(0L), peak = 0.2, decayMs = 60.0, ringHz = 60.0, axisNoise = 0.005)
        assertEquals(0, r.count)
        assertTrue("motivo registrado: ${r.rejections}", TapRejection.BELOW_FLOOR in r.rejections)
    }

    /**
     * Golpe suave sobre la mesa: 0.6 m/s2, dentro de lo medido en el NOTE 60 (0.27 a 1.28).
     * Con el piso anterior (2.0) no contaba.
     */
    @Test
    fun softTableTapCounts() {
        val det = TapDetector()
        run(det, 0L, 3_000, axisNoise = 0.01)
        val r = run(det, 3_000_000_000L, 1_500, tapsMs = listOf(0L), peak = 0.6, decayMs = 40.0, ringHz = 60.0, axisNoise = 0.01)
        assertEquals(1, r.count)
    }

    /**
     * El ruido del sensor en reposo no cuenta como golpe. En el NOTE 60 la señal con el
     * telefono quieto tuvo mediana 0.012 y percentil 90 de 0.056 m/s2 (253 muestras). Aqui
     * el ruido es gaussiano de 0.04 por eje (magnitud con mediana cercana a 0.06), mayor que
     * lo medido, durante 10 minutos. No sustituye la medida de campo.
     */
    @Test
    fun restNoiseNeverCountsATap() {
        val det = TapDetector()
        val r = run(det, 0L, 600_000, axisNoise = 0.04)
        assertEquals("golpes falsos en 10 min de reposo", 0, r.count)
    }

    @Test
    fun feedbackPatternsTellAnswersApart() {
        assertEquals(1, TriageEngine.feedbackTimings(true).filterIndexed { i, _ -> i % 2 == 1 }.size)
        assertEquals(2, TriageEngine.feedbackTimings(false).filterIndexed { i, _ -> i % 2 == 1 }.size)
        assertTrue(TriageEngine.feedbackTimings(null)[1] > TriageEngine.TAP_FEEDBACK_MS)
    }

    private fun assertDoubleTap(gapMs: Long) {
        val count = countTaps(listOf(0L, gapMs))
        assertEquals("golpes a $gapMs ms", 2, count)
        assertEquals("golpes a $gapMs ms", false, TriageEngine.decideTaps(count))
    }
}
