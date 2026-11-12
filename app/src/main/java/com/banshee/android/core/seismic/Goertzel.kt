package com.banshee.android.core.seismic

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single-bin DFT magnitude by the Goertzel recurrence, in its classic form and in Reinsch's
 * modified form. Pure Kotlin, no Android dependencies.
 *
 * PHYSICAL BASIS: the accelerometer samples at ~200 Hz and the LRA resonance (150-235 Hz) arrives
 * aliased to |f_r - k*fs| (docs/investigacion-vibracion.md §4). For a known aliased tone, the
 * magnitude of one DFT bin measures the energy at that frequency only, instead of the whole
 * 5-100 Hz band that the energy detector integrates.
 *
 * Equations (docs/investigacion-vibracion.md §10.2):
 *   w0 = 2*pi*k/N  (or 2*pi*f/fs)
 *   classic:  y[n] = x[n] + 2*cos(w0)*y[n-1] - y[n-2]
 *   Reinsch:  eps = 4*sin^2(w0/2) = 2 - 2*cos(w0)
 *             dv[n] = x[n] - eps*v[n-1] + dv[n-1],  v[n] = v[n-1] + dv[n]
 *   |X|^2 = v[N-1]^2 + v[N-2]^2 - 2*cos(w0)*v[N-1]*v[N-2]
 *
 * Stability: the homogeneous part of the Reinsch recurrence has trace 2 - eps and determinant 1,
 * so its eigenvalues lie on the unit circle only for 0 <= eps <= 4. Outside that range one
 * eigenvalue leaves the circle and the state grows geometrically (eps = 4202, a mis-copied form
 * of 4*sin^2(w0/2), overflows float32 at sample index 11; see GoertzelReinschTest).
 * [requireStableEpsilon] rejects such values.
 *
 * Precision: [Precision.FLOAT32] rounds every intermediate to IEEE-754 single precision the same
 * way `Math.fround` does in docs/dsp/check-equations.js, so the JVM test reproduces that script.
 * In BANSHEE's regime (fs = 200 Hz, N = 30, w0 between pi/4 and pi/2) the classic form in
 * float32 already reaches ~1e-7 relative error, so Reinsch is not needed there (§10.2).
 */
object Goertzel {

    enum class Precision { FLOAT64, FLOAT32 }

    /** Lower bound of the stable range of the Reinsch coefficient (w0 = 0). */
    const val EPSILON_MIN = 0.0

    /** Upper bound of the stable range of the Reinsch coefficient (w0 = pi: 4*sin^2(pi/2) = 4). */
    const val EPSILON_MAX = 4.0

    /** Normalized angular frequency of [frequencyHz] sampled at [sampleRateHz], in rad/sample. */
    fun omega(frequencyHz: Double, sampleRateHz: Double): Double = 2.0 * PI * frequencyHz / sampleRateHz

    /** Reinsch coefficient eps = 4*sin^2(w0/2). */
    fun reinschEpsilon(omega0: Double): Double {
        val s = sin(omega0 / 2.0)
        return 4.0 * s * s
    }

    /**
     * Rejects a Reinsch coefficient outside [EPSILON_MIN, EPSILON_MAX], and NaN: outside that
     * range the recurrence has an eigenvalue of modulus > 1 and diverges.
     */
    fun requireStableEpsilon(epsilon: Double) {
        require(epsilon in EPSILON_MIN..EPSILON_MAX) {
            "Reinsch epsilon must be in [$EPSILON_MIN, $EPSILON_MAX] (4*sin^2(w0/2)); got $epsilon"
        }
    }

    /** |X(w0)| by the classic Goertzel recurrence. */
    fun classicMagnitude(x: DoubleArray, omega0: Double, precision: Precision = Precision.FLOAT64): Double {
        val r = rounding(precision)
        val coef = r(2.0 * cos(omega0))
        var s1 = 0.0
        var s2 = 0.0
        for (xn in x) {
            val s0 = r(r(xn) + r(r(coef * s1) - s2))
            s2 = s1
            s1 = s0
        }
        return magnitude(s1, s2, omega0)
    }

    /**
     * |X(w0)| by Reinsch's modified Goertzel recurrence. [epsilon] defaults to 4*sin^2(w0/2) and
     * must pass [requireStableEpsilon].
     */
    fun reinschMagnitude(
        x: DoubleArray,
        omega0: Double,
        precision: Precision = Precision.FLOAT64,
        epsilon: Double = reinschEpsilon(omega0)
    ): Double {
        requireStableEpsilon(epsilon)
        val r = rounding(precision)
        val eps = r(epsilon)
        var v = 0.0
        var dv = 0.0
        var vPrev = 0.0
        for (xn in x) {
            dv = r(r(r(xn) - r(eps * v)) + dv)
            val vn = r(v + dv)
            vPrev = v
            v = vn
        }
        return magnitude(v, vPrev, omega0)
    }

    // |X|^2 = a^2 + b^2 - 2*cos(w0)*a*b, evaluated in double, as in check-equations.js.
    private fun magnitude(last: Double, prev: Double, omega0: Double): Double =
        sqrt(max(last * last + prev * prev - 2.0 * cos(omega0) * last * prev, 0.0))

    private fun rounding(precision: Precision): (Double) -> Double = when (precision) {
        Precision.FLOAT64 -> { v -> v }
        Precision.FLOAT32 -> { v -> v.toFloat().toDouble() }
    }
}
