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
 *  - Telefono en la mano: un pico NO es un golpe.
 *  - Pregunta nueva: el golpe de quien responde rapido cuenta (sin 1 s sordo).
 */
class TapDetectorTest {

    private val dtNs = 5_000_000L  // 200 Hz

    private val noiseMs2 = 0.03        // ruido por eje, telefono quieto
    private val handMs2 = 0.8          // sacudida de la mano por eje, telefono en la mano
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
     * Telefono en la mano: el fondo sube y un choque fuerte (~6 g, que SI
     * dispara el STA/LTA) no avanza la pregunta.
     */
    @Test
    fun peakWhileHandlingIsNotATap() {
        val det = TapDetector()
        run(det, 0L, 3_000)
        val r = run(det, 3_000_000_000L, 8_000, tapsMs = listOf(5_000L), peak = 60.0, axisNoise = handMs2)
        assertEquals("golpes con el telefono en la mano", 0, r.count)
        assertTrue("motivo registrado: ${r.rejections}", TapRejection.MOTION in r.rejections)
    }

    /** Tras soltarlo y dejarlo quieto, los golpes vuelven a contar. */
    @Test
    fun tapsCountAgainOnceStill() {
        val det = TapDetector()
        run(det, 0L, 3_000, axisNoise = handMs2)
        run(det, 3_000_000_000L, 7_990)
        val r = run(det, 10_990_000_000L, 1_010, tapsMs = listOf(10L))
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

    /** Un golpe bajo el piso no cuenta y queda registrado con su motivo. */
    @Test
    fun weakTapIsReportedBelowFloor() {
        val det = TapDetector()
        run(det, 0L, 3_000)
        // Golpe suave que vibra a 80 Hz: dispara el STA/LTA pero no llega al piso
        val r = run(det, 3_000_000_000L, 2_000, tapsMs = listOf(0L), peak = 1.8, decayMs = 30.0, ringHz = 80.0)
        assertEquals(0, r.count)
        assertTrue("motivo registrado: ${r.rejections}", TapRejection.BELOW_FLOOR in r.rejections)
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
