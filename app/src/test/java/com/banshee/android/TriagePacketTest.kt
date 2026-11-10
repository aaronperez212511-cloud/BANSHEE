package com.banshee.android

import com.banshee.android.core.triage.DecodedPacket
import com.banshee.android.core.triage.NoResponsePacket
import com.banshee.android.core.triage.TriageDecoder
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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
                assertTrue("triaje con ts=$ts", decoded is DecodedPacket.Triage)
                val result = (decoded as DecodedPacket.Triage).result
                assertEquals("prioridad con ts=$ts", priority, result.priority)
                assertEquals(original.conscious, result.conscious)
                assertEquals(original.breathing, result.breathing)
                assertEquals(original.chestPain, result.chestPain)
                assertEquals(original.canMove, result.canMove)
                assertEquals(original.othersNearby, result.othersNearby)
                assertEquals((ts / 1000) and TriageResult.TIMESTAMP_MASK, result.timestamp / 1000)
            }
        }
    }

    /** D1: cada minuto 0-31 vuelve igual, con cualquier hora de inicio de alerta. */
    @Test
    fun noResponseSurvivesRoundTrip() {
        val starts = listOf(0L, 1_700_000_000_000L, 0xFFFFL * 1000, 1_762_000_000_000L)
        for (start in starts) {
            for (minutes in 0..NoResponsePacket.MAX_MINUTES) {
                val bytes = NoResponsePacket.toBytes(minutes, start)
                assertEquals("bits de prioridad en 0", 0, (bytes[1].toInt() and 0xC0))
                assertEquals("min=$minutes start=$start",
                    DecodedPacket.NoResponse(minutes), TriageDecoder.decode(bytes))
            }
        }
    }

    /** D1: los bytes 1-2 (inicio de la alerta) no cambian al subir los minutos. */
    @Test
    fun noResponseAlertStartIsStableAcrossMinutes() {
        val a = NoResponsePacket.toBytes(1, 1_762_000_000_000L)
        val b = NoResponsePacket.toBytes(20, 1_762_000_000_000L)
        assertEquals(a[1], b[1])
        assertEquals(a[2], b[2])
    }

    /** D1b: cada minuto 0-31 y cada cuenta 1-4 de contestadas vuelve igual. */
    @Test
    fun stoppedRespondingSurvivesRoundTrip() {
        val starts = listOf(0L, 1_700_000_000_000L, 0xFFFFL * 1000, 1_762_000_000_000L)
        for (start in starts) {
            for (answered in NoResponsePacket.MIN_ANSWERED..NoResponsePacket.MAX_ANSWERED) {
                for (minutes in 0..NoResponsePacket.MAX_MINUTES) {
                    val bytes = NoResponsePacket.stoppedRespondingBytes(minutes, answered, start)
                    assertEquals("bit 7 reservado en 0", 0, bytes[0].toInt() and 0x80)
                    assertEquals("min=$minutes ans=$answered start=$start",
                        DecodedPacket.StoppedResponding(minutes, answered), TriageDecoder.decode(bytes))
                }
            }
        }
    }

    /** D1b: el inicio de la alerta (14 bits) es el mismo que en "sin respuesta" de esa baliza. */
    @Test
    fun stoppedRespondingKeepsAlertStart() {
        val start = 1_762_000_000_000L
        val d1 = NoResponsePacket.toBytes(3, start)
        for (answered in 1..4) {
            val d1b = NoResponsePacket.stoppedRespondingBytes(7, answered, start)
            assertEquals(d1[1].toInt() and 0x3F, d1b[1].toInt() and 0x3F)
            assertEquals(d1[2], d1b[2])
        }
    }

    /** D1b: 0 o 5 contestadas no tienen paquete (0 = "sin respuesta", 5 = triaje real). */
    @Test
    fun stoppedRespondingRejectsAnsweredOutOfRange() {
        for (answered in listOf(0, 5)) {
            assertThrows(IllegalArgumentException::class.java) {
                NoResponsePacket.stoppedRespondingBytes(1, answered, 0L)
            }
        }
    }

    /** D1: minutos medidos, enteros hacia abajo, con tope de 31 (5 bits). */
    @Test
    fun noResponseMinutesAreMeasuredAndCapped() {
        assertEquals(0, NoResponsePacket.minutesSince(1_000L, 1_000L + 59_999L))
        assertEquals(1, NoResponsePacket.minutesSince(1_000L, 1_000L + 60_000L))
        assertEquals(30, NoResponsePacket.minutesSince(0L, 30L * 60_000L + 59_000L))
        assertEquals(31, NoResponsePacket.minutesSince(0L, 31L * 60_000L))
        assertEquals(31, NoResponsePacket.minutesSince(0L, 5L * 60 * 60_000L))
    }
}
