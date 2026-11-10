package com.banshee.android

import com.banshee.android.core.triage.DecodedPacket
import com.banshee.android.core.triage.NoResponsePacket
import com.banshee.android.core.triage.TriageDecoder
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El decodificador rechaza lo que no sabe leer; nunca rellena con valores supuestos.
 */
class TriageDecoderTest {

    private val valid = TriageResult(
        priority = TriagePriority.RED,
        conscious = true, breathing = true, chestPain = true,
        canMove = false, othersNearby = true,
        timestamp = 1_700_000_000_000L
    ).toBytes()

    /**
     * D10 + D1b: el bit 7 del byte 0 esta reservado; el bit 6 solo vale junto
     * con el bit 5. Si no, el paquete no es nuestro.
     */
    @Test
    fun reservedFlagBitsRejectPacket() {
        assertTrue(TriageDecoder.decode(valid) is DecodedPacket.Triage)
        for (bit in 6..7) {
            val bytes = valid.copyOf()
            bytes[0] = (bytes[0].toInt() or (1 shl bit)).toByte()
            assertNull("triaje + bit $bit", TriageDecoder.decode(bytes))
        }
        // Bit 7 tambien rechaza "sin respuesta" y "dejó de responder"
        val noResponse = NoResponsePacket.toBytes(5, 1_700_000_000_000L)
        noResponse[0] = (noResponse[0].toInt() or 0x80).toByte()
        assertNull("sin respuesta + bit 7", TriageDecoder.decode(noResponse))
        val stopped = NoResponsePacket.stoppedRespondingBytes(5, 2, 1_700_000_000_000L)
        stopped[0] = (stopped[0].toInt() or 0x80).toByte()
        assertNull("dejó de responder + bit 7", TriageDecoder.decode(stopped))
    }

    /** D1b: bit 6 + bit 5 = "dejó de responder"; byte 1 bits 6-7 = contestadas - 1. */
    @Test
    fun bits5And6AreStoppedRespondingWithAnswered() {
        val bytes = byteArrayOf((0x60 or 12).toByte(), 0x80.toByte(), 0x00)
        assertEquals(DecodedPacket.StoppedResponding(minutes = 12, answered = 3), TriageDecoder.decode(bytes))
    }

    /** D1b: "dejó de responder" llega al rescatista, con el mismo orden que "sin respuesta". */
    @Test
    fun stoppedRespondingReachesRescuer() {
        val bytes = NoResponsePacket.stoppedRespondingBytes(4, 1, 1_700_000_000_000L)
        val decoded = TriageDecoder.decodeForRescuer(bytes)
        assertEquals(DecodedPacket.StoppedResponding(4, 1), decoded)
        assertEquals(NoResponsePacket.PRIORITY_CODE, decoded!!.priorityCode)
    }

    /** D1: el bit 5 es la bandera "sin respuesta"; sus bits 0-4 son los minutos. */
    @Test
    fun bit5IsNoResponseWithMinutes() {
        val bytes = byteArrayOf((0x20 or 17).toByte(), 0x00, 0x00)
        assertEquals(DecodedPacket.NoResponse(17), TriageDecoder.decode(bytes))
    }

    /** D1: en "sin respuesta" la prioridad se ignora; no se inventa ni se rechaza. */
    @Test
    fun noResponseIgnoresPriorityBits() {
        val bytes = byteArrayOf((0x20 or 3).toByte(), 0xC0.toByte(), 0x00)
        assertEquals(DecodedPacket.NoResponse(3), TriageDecoder.decode(bytes))
    }

    /** D1: "sin respuesta" llega al rescatista (no es un triaje que validar). */
    @Test
    fun noResponseReachesRescuer() {
        val bytes = NoResponsePacket.toBytes(9, 1_700_000_000_000L)
        assertEquals(DecodedPacket.NoResponse(9), TriageDecoder.decodeForRescuer(bytes))
        assertEquals(NoResponsePacket.PRIORITY_CODE, TriageDecoder.decodeForRescuer(bytes)!!.priorityCode)
    }

    /** D10: el paquete mide exactamente 3 bytes; ni menos ni mas. */
    @Test
    fun wrongSizeRejectsPacket() {
        assertNull(TriageDecoder.decode(valid.copyOf(2)))
        assertNull(TriageDecoder.decode(valid + byteArrayOf(0)))
    }

    /** D6: un paquete contradictorio no llega al rescatista ni a Firestore. */
    @Test
    fun inconsistentPacketNeverReachesRescuer() {
        fun bytes(priority: TriagePriority, conscious: Boolean, breathing: Boolean) = TriageResult(
            priority = priority, conscious = conscious, breathing = breathing,
            chestPain = false, canMove = true, othersNearby = false,
            timestamp = 1_700_000_000_000L
        ).toBytes()

        assertNull("GREEN inconsciente", TriageDecoder.decodeForRescuer(bytes(TriagePriority.GREEN, false, true)))
        assertNull("GREEN sin respirar", TriageDecoder.decodeForRescuer(bytes(TriagePriority.GREEN, true, false)))
        assertNotNull("RED consciente", TriageDecoder.decodeForRescuer(bytes(TriagePriority.RED, true, false)))
        assertNotNull("GREEN valido", TriageDecoder.decodeForRescuer(bytes(TriagePriority.GREEN, true, true)))
        assertNotNull("trama real", TriageDecoder.decodeForRescuer(valid))
    }
}
