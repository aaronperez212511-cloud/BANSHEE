package com.banshee.android

import com.banshee.android.core.triage.TriageDecoder
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageResult
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    /** D10: los bits 5-7 del byte 0 estan reservados; si llegan en 1, el paquete no es nuestro. */
    @Test
    fun reservedFlagBitsRejectPacket() {
        assertNotNull(TriageDecoder.decode(valid))
        for (bit in 5..7) {
            val bytes = valid.copyOf()
            bytes[0] = (bytes[0].toInt() or (1 shl bit)).toByte()
            assertNull("bit $bit", TriageDecoder.decode(bytes))
        }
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
