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
 * onSensorChanged. La señal es SINTETICA: ruido gaussiano, picos, decaimientos y tonos de
 * resonancia puestos a mano, ninguno medido (salvo donde un comentario cite un valor del
 * registro). Estas pruebas dicen que el codigo hace lo que se diseno, no que detecte golpes
 * reales: eso solo lo prueba una captura de campo. De los umbrales del detector, solo
 * TAP_MIN_DYNAMIC_MS2 sale de un analisis de logcat (ver TriageEngine); los demas son de
 * diseno o heredados.
 *
 *  - D4: un segundo golpe a 200-400 ms cuenta (2 golpes = NO).
 *  - Ya no hay vibracion por golpe mientras se cuentan: el eco del motor se
 *    contaba como otro golpe y 1-2 golpes se leian como 3-4.
 *  - Pregunta nueva: el golpe de quien responde rapido cuenta (sin 1 s sordo).
 */
class TapDetectorTest {

    private val dtNs = 5_000_000L  // 200 Hz

    // Ruido de reposo MEDIDO en el NOTE 60 (sigma por eje en m/s2; docs/evidencia/2026-11-10-mediciones.md).
    // Es cota superior: el volcado de dumpsys redondea a 0.01. Sustituye al 0.03 que habia aqui, sin medida.
    private val noiseX = 0.0056
    private val noiseY = 0.0058
    private val noiseZ = 0.0269
    // Golpe SINTETICO: 15 m/s2 y 10 ms de decaimiento puestos a mano; no es un golpe medido.
    private val tapPeakMs2 = 15.0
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
        axisNoise: Double? = null,   // null = el ruido medido por eje (noiseX/Y/Z)
        rng: java.util.Random = java.util.Random(7L)
    ): Run {
        var count = 0
        val rejections = mutableListOf<TapRejection>()
        var t = startNs
        val endNs = startNs + durationMs * 1_000_000L
        while (t < endNs) {
            var ax = (axisNoise ?: noiseX) * rng.nextGaussian()
            val ay = (axisNoise ?: noiseY) * rng.nextGaussian()
            val az = 9.81 + (axisNoise ?: noiseZ) * rng.nextGaussian()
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
     * Un golpe sintetico de pico 0.2 m/s2, bajo el piso de 0.25, no cuenta y queda registrado
     * con su motivo. El fondo es el sigma medido del eje X del NOTE 60 aplicado a los tres ejes
     * (el caso mas tranquilo de los medidos): con el sigma real del eje Z (0.0269) el STA/LTA ni
     * siquiera dispara con un pico tan chico y no hay rechazo que registrar. El pico (0.2), el
     * decaimiento (60 ms) y el tono (60 Hz) del golpe son inventados.
     */
    @Test
    fun weakTapIsReportedBelowFloor() {
        val det = TapDetector()
        run(det, 0L, 3_000, axisNoise = noiseX)
        val r = run(det, 3_000_000_000L, 2_000, tapsMs = listOf(0L), peak = 0.2, decayMs = 60.0, ringHz = 60.0, axisNoise = noiseX)
        assertEquals(0, r.count)
        assertTrue("motivo registrado: ${r.rejections}", TapRejection.BELOW_FLOOR in r.rejections)
    }

    /**
     * Golpe suave sintetico de pico 1.5 m/s2, dentro del rango de picos de los eventos que el
     * analisis del 10 nov 2026 encontro bajo el piso de 2.0 en el NOTE 60 (0.13 a 1.28; esos
     * registros no se conservaron). La forma (decaimiento 40 ms, tono de 60 Hz) es inventada y
     * el fondo es el ruido medido del NOTE 60. Con el piso anterior (2.0) no contaba.
     *
     * Por que 1.5 y no 0.6: con el ruido medido del eje Z (sigma 0.0269) el STA/LTA deja pasar
     * pocos golpes suaves de forma sintetica: 0.6 -> 2 de 20 semillas, 1.0 -> 14 de 20, 1.5 -> 19
     * de 20, 2.0 -> 20 de 20 (sonda del 10 nov 2026, 20 semillas por pico). Con ruido de Z 5 veces
     * menor, 0.6 contaba 20 de 20. El limite lo pone el disparo del STA/LTA, no el piso de 0.25.
     */
    @Test
    fun softTableTapCounts() {
        val det = TapDetector()
        run(det, 0L, 3_000)
        val r = run(det, 3_000_000_000L, 1_500, tapsMs = listOf(0L), peak = 1.5, decayMs = 40.0, ringHz = 60.0)
        assertEquals(1, r.count)
    }

    /**
     * Reproduce la captura REAL de reposo del NOTE 60 (60 s, 12 015 muestras cada 5.005 ms; archivo
     * en docs/evidencia) por el mismo camino que el sensor, con los timestamps del propio sensor:
     * el detector no debe contar ningun golpe. Cubre solo reposo sobre una mesa; no hay golpes
     * ni mano. No sustituye la medicion de falsos golpes en campo.
     */
    @Test
    fun realRestCaptureNeverCountsATap() {
        val file = java.io.File("../docs/evidencia/2026-11-10-note60-reposo-60s.csv")
        assertTrue("falta la captura real: ${file.absolutePath}", file.exists())
        val det = TapDetector()
        var count = 0
        var samples = 0
        file.useLines { lines ->
            lines.drop(1).forEach { line ->
                val p = line.split(',')
                val tNs = (p[0].toDouble() * 1e9).toLong()
                if (det.process(tNs, p[1].toDouble(), p[2].toDouble(), p[3].toDouble())) count++
                samples++
            }
        }
        assertEquals("muestras reproducidas", 12_015, samples)
        assertEquals("golpes contados en reposo real", 0, count)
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
