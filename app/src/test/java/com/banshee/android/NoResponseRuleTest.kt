package com.banshee.android

import com.banshee.android.core.triage.NoResponseWatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D1: si Q1 se queda sin golpes 3 rondas seguidas, la baliza transmite
 * "sin respuesta". Solo deja de hacerlo cuando la víctima responde Q1.
 */
class NoResponseRuleTest {

    private fun NoResponseWatch.silent(n: Int): NoResponseWatch {
        var w = this
        repeat(n) { w = w.afterSilentRound() }
        return w
    }

    @Test
    fun twoSilentRoundsAreNotEnough() {
        assertFalse(NoResponseWatch().silent(2).signaling)
    }

    @Test
    fun threeSilentRoundsStartSignaling() {
        val w = NoResponseWatch().silent(3)
        assertTrue(w.signaling)
        assertEquals(3, w.silentRounds)
        assertTrue("sigue con mas rondas", w.silent(10).signaling)
    }

    /** "Seguidas": golpes ambiguos (3+) en medio reinician la cuenta. */
    @Test
    fun ambiguousTapsResetTheCount() {
        val w = NoResponseWatch().silent(2).afterAmbiguousTaps().silent(2)
        assertFalse(w.signaling)
        assertTrue(w.afterSilentRound().signaling)
    }

    /** Golpes ambiguos no son respuesta: si ya transmite, sigue. */
    @Test
    fun ambiguousTapsDoNotStopSignaling() {
        assertTrue(NoResponseWatch().silent(3).afterAmbiguousTaps().signaling)
    }

    /** Una respuesta válida a Q1 detiene "sin respuesta" y reinicia la cuenta. */
    @Test
    fun answerStopsSignaling() {
        val w = NoResponseWatch().silent(5).afterAnswer()
        assertFalse(w.signaling)
        assertEquals(0, w.silentRounds)
    }
}
