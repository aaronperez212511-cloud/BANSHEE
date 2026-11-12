package com.banshee.android.dsp

import com.banshee.android.core.seismic.Goertzel
import com.banshee.android.core.seismic.Goertzel.Precision.FLOAT32
import com.banshee.android.core.seismic.Goertzel.Precision.FLOAT64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * JVM port of sections 1 and 2 of docs/dsp/check-equations.js, the script behind
 * docs/investigacion-vibracion.md §10.2 (Goertzel-Reinsch review of 10 Nov 2026). The script stays
 * in the repo as the readable reference; this test keeps its conclusions from silently breaking.
 *
 *  (A) Reinsch == classic Goertzel == DFT, relative error < 1e-6 (N = 1000, k = 60, float64).
 *  (B) float32 at very low frequency (N = 50 000, k = 1): Reinsch < 1e-5, classic > 0.1.
 *  (C) eps = 4202 (the mis-copied 4*sin^2(w0/2)) makes the recurrence overflow float32 at sample
 *      index 11, and [Goertzel.requireStableEpsilon] rejects any eps outside [0, 4].
 *  (D) BANSHEE's real regime (fs = 200 Hz, decision window N = 30, aliased LRA tone with w0
 *      between pi/4 and pi/2): the classic Goertzel in float32 already reaches ~1e-7.
 *
 * Signals are synthetic, as in the script: a pure tone plus the script's deterministic noise.
 * They check numerical behaviour of the recurrences, not detection on real accelerometer data.
 */
class GoertzelReinschTest {

    /**
     * The script's generator: LCG seed = (1103515245*seed + 12345) & 0x7fffffff, seed 12345, and
     * Box-Muller gaussians. JavaScript evaluates the product in double before the bitwise AND;
     * doing the same here gives the identical sequence.
     */
    private class ScriptRandom {
        private var seed = 12345L

        fun next(): Double {
            seed = (1103515245.0 * seed + 12345.0).toLong() and 0x7fffffffL
            return seed / 2147483647.0
        }

        fun gauss(): Double {
            val u = max(next(), 1e-12)
            val v = next()
            return sqrt(-2.0 * ln(u)) * cos(2.0 * PI * v)
        }
    }

    private fun dftBinAbs(x: DoubleArray, w0: Double): Double {
        var re = 0.0
        var im = 0.0
        for (n in x.indices) {
            re += x[n] * cos(w0 * n)
            im -= x[n] * sin(w0 * n)
        }
        return hypot(re, im)
    }

    private fun rel(value: Double, ref: Double): Double = if (ref == 0.0) abs(value) else abs(value - ref) / abs(ref)

    /** Builds the section-1 test A signal and leaves [rng] where the script leaves it. */
    private fun testASignal(rng: ScriptRandom): Pair<DoubleArray, Double> {
        val n = 1000
        val k = 60
        val w0 = 2.0 * PI * k / n
        val x = DoubleArray(n) { i -> cos(w0 * i) + (rng.next() - 0.5) * 0.3 }
        return x to w0
    }

    @Test
    fun a_reinschClassicAndDftAgreeInDouble() {
        val (x, w0) = testASignal(ScriptRandom())
        val dft = dftBinAbs(x, w0)
        val classic = Goertzel.classicMagnitude(x, w0, FLOAT64)
        val reinsch = Goertzel.reinschMagnitude(x, w0, FLOAT64)
        println("A DFT=$dft classic=$classic Reinsch=$reinsch")
        assertTrue("classic vs DFT: ${rel(classic, dft)}", rel(classic, dft) < 1e-6)
        assertTrue("Reinsch vs DFT: ${rel(reinsch, dft)}", rel(reinsch, dft) < 1e-6)
        assertTrue("Reinsch vs classic: ${rel(reinsch, classic)}", rel(reinsch, classic) < 1e-6)
    }

    @Test
    fun b_float32AtVeryLowFrequencyOnlyReinschHolds() {
        val n = 50_000
        val w0 = 2.0 * PI * 1 / n
        val x = DoubleArray(n) { i -> cos(w0 * i) }
        val ref = n / 2.0  // exact |X[k]| of a unit cosine on bin k
        val classicErr = rel(Goertzel.classicMagnitude(x, w0, FLOAT32), ref)
        val reinschErr = rel(Goertzel.reinschMagnitude(x, w0, FLOAT32), ref)
        println("B float32 error: classic=$classicErr Reinsch=$reinschErr")
        assertTrue("Reinsch float32 error: $reinschErr", reinschErr < 1e-5)
        assertTrue("classic float32 error: $classicErr", classicErr > 0.1)
    }

    @Test
    fun c_epsilon4202DivergesAndIsRejected() {
        // Section 1, test C of the script, without the guard: constant input 1, float32 state.
        var v = 0f
        var dv = 0f
        var n = 0
        while (n < 40) {
            dv = (1f - 4202f * v) + dv
            v += dv
            if (!v.isFinite()) break
            n++
        }
        assertEquals("sample index where v[n] overflows float32", 11, n)
        assertEquals(Float.NEGATIVE_INFINITY, v)

        val x = DoubleArray(30) { 1.0 }
        val w0 = PI / 4
        for (bad in doubleArrayOf(4202.0, -1e-9, 4.0 + 1e-9, Double.NaN)) {
            assertThrows("eps = $bad", IllegalArgumentException::class.java) {
                Goertzel.reinschMagnitude(x, w0, FLOAT32, epsilon = bad)
            }
        }
        // Both ends of the stable range are accepted.
        Goertzel.requireStableEpsilon(Goertzel.EPSILON_MIN)
        Goertzel.requireStableEpsilon(Goertzel.EPSILON_MAX)
    }

    @Test
    fun d_classicFloat32IsEnoughInBansheeRegime() {
        // Same noise realization as the script: section 2 starts after test A drew 1000 values.
        val rng = ScriptRandom()
        testASignal(rng)
        val fs = 200.0
        val errors = mutableMapOf<Pair<Int, Int>, Double>()
        for (fr in intArrayOf(150, 175, 200, 235)) {
            val fa = abs(fr - fs * Math.round(fr / fs))
            val w0 = Goertzel.omega(fa, fs)
            for (n in intArrayOf(30, 300)) {
                val x = DoubleArray(n) { i -> cos(w0 * i + 0.7) + 0.05 * rng.gauss() }
                val ref = dftBinAbs(x, w0)
                errors[fr to n] = rel(Goertzel.classicMagnitude(x, w0, FLOAT32), ref)
                val reinschErr = rel(Goertzel.reinschMagnitude(x, w0, FLOAT32), ref)
                println("D f_LRA=$fr Hz alias=$fa Hz N=$n float32 error: classic=${errors[fr to n]} Reinsch=$reinschErr")
            }
        }
        // 200 Hz aliases to 0 Hz and the 5 Hz high-pass removes it (§10.2), so it is not asserted.
        for (fr in intArrayOf(150, 175, 235)) {
            val fa = abs(fr - fs * Math.round(fr / fs))
            val w0 = Goertzel.omega(fa, fs)
            assertTrue("w0 = $w0 for $fr Hz", w0 >= PI / 4 - 1e-12 && w0 <= PI / 2 + 1e-12)
            val err = errors.getValue(fr to 30)
            assertTrue("classic float32 error, $fr Hz (alias $fa Hz), N = 30: $err", err < 1e-7)
        }
    }
}
