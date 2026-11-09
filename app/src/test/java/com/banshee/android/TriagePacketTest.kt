package com.banshee.android

import com.banshee.android.core.triage.TriageDecoder
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Ida y vuelta del paquete de triaje sin canal: lo que se codifica debe
 * decodificarse igual. La prioridad nunca puede cambiar por el timestamp.
 */
class TriagePacketTest {

    @Test
    fun priorityAndFlagsSurviveRoundTrip() {
        // Timestamps con los bits altos encendidos (el caso que corrompia la prioridad)
        val timestamps = listOf(0L, 1_700_000_000_000L, 0xFFFFL * 1000, 1_762_000_000_000L)
        for (ts in timestamps) {
            for (priority in TriagePriority.entries) {
                val original = TriageResult(
                    priority = priority,
                    conscious = true, breathing = false, chestPain = true,
                    canMove = false, othersNearby = true,
                    timestamp = ts
                )
                val decoded = TriageDecoder.decode(original.toBytes())
                assertNotNull(decoded)
                assertEquals("prioridad con ts=$ts", priority, decoded!!.priority)
                assertEquals(original.conscious, decoded.conscious)
                assertEquals(original.breathing, decoded.breathing)
                assertEquals(original.chestPain, decoded.chestPain)
                assertEquals(original.canMove, decoded.canMove)
                assertEquals(original.othersNearby, decoded.othersNearby)
                assertEquals((ts / 1000) and TriageResult.TIMESTAMP_MASK, decoded.timestamp / 1000)
            }
        }
    }
}
