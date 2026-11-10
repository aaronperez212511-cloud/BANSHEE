package com.banshee.android

import com.banshee.android.core.triage.TriageEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * D2: el conteo de golpes solo da respuesta con 1 (SÍ) o 2 (NO).
 * Cualquier otro conteo es ambiguo: la pregunta se repite, nunca se adivina.
 */
class TapDecisionTest {

    @Test
    fun oneTapIsYesTwoTapsIsNo() {
        assertEquals(true, TriageEngine.decideTaps(1))
        assertEquals(false, TriageEngine.decideTaps(2))
    }

    @Test
    fun otherCountsAreAmbiguous() {
        for (count in listOf(0, 3, 4, 5, 10)) {
            assertNull("$count golpes", TriageEngine.decideTaps(count))
        }
    }
}
