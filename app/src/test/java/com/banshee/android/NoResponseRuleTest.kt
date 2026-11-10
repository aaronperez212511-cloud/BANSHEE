package com.banshee.android

import com.banshee.android.core.triage.NoResponseWatch
import com.banshee.android.core.triage.SilenceAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D1: si Q1 se queda sin golpes 3 rondas seguidas, la baliza transmite
 * "sin respuesta". Solo deja de hacerlo cuando la víctima responde Q1.
 * D1b: si ya contestó Q1 y otra pregunta se queda 3 rondas sin golpes,
 * transmite "dejó de responder" hasta que vuelva a contestar.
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
        assertNull(w.alert)
    }

    /** D1: sin ninguna respuesta, el aviso es "sin respuesta". */
    @Test
    fun silentQ1IsNoResponse() {
        assertEquals(SilenceAlert.NoResponse, NoResponseWatch().silent(3).alert)
    }

    /** D1b: contestó Q1 y la siguiente pregunta lleva 3 rondas sin golpes. */
    @Test
    fun answeredQ1ThenThreeSilentRoundsIsStoppedResponding() {
        val afterQ1 = NoResponseWatch().afterAnswer()
        assertNull("2 rondas no bastan", afterQ1.silent(2).alert)
        assertEquals(SilenceAlert.StoppedResponding(1), afterQ1.silent(3).alert)
    }

    /** D1b: cuenta todas las contestadas antes de callar (aquí Q1-Q3). */
    @Test
    fun stoppedRespondingCountsAnsweredQuestions() {
        val w = NoResponseWatch().afterAnswer().afterAnswer().afterAnswer().silent(3)
        assertEquals(SilenceAlert.StoppedResponding(3), w.alert)
    }

    /** D1b: si vuelve a contestar, se calla y la cuenta de contestadas sigue. */
    @Test
    fun answeringAgainStopsStoppedResponding() {
        val w = NoResponseWatch().afterAnswer().silent(4).afterAnswer()
        assertNull(w.alert)
        assertEquals(2, w.answered)
        assertEquals(SilenceAlert.StoppedResponding(2), w.silent(3).alert)
    }

    /** D1b: golpes ambiguos reinician las rondas pero no apagan el aviso ni cambian las contestadas. */
    @Test
    fun ambiguousTapsKeepStoppedResponding() {
        val signaling = NoResponseWatch().afterAnswer().silent(3)
        assertEquals(SilenceAlert.StoppedResponding(1), signaling.afterAmbiguousTaps().alert)
        assertNull(NoResponseWatch().afterAnswer().silent(2).afterAmbiguousTaps().silent(2).alert)
    }
}
