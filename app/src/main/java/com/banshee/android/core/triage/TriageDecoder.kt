package com.banshee.android.core.triage

/**
 * Decodificador del paquete de triaje recibido vía señal sísmica.
 *
 * Realiza la operación inversa de TriageResult.toBytes(): toma los 3 bytes
 * demodulados por el SeismicReceiver y reconstruye el estado de triaje de
 * la víctima.
 *
 * Formato del paquete (3 bytes) — debe coincidir con TriageResult.toBytes():
 *   Byte 0: [000][conscious:1][breathing:1][chestPain:1][canMove:1][othersNearby:1]
 *   Byte 1: [priority:2][timestamp_hi:6]
 *   Byte 2: [timestamp_lo:8]
 *   Timestamp: 14 bits (segundos modulo 16384).
 */
object TriageDecoder {

    // Bits 5-7 del byte 0: libres en el formato actual.
    // Si D1 (bandera "sin respuesta" en el bit 5) se aprueba, pasa a 0xC0.
    private const val RESERVED_FLAGS_MASK = 0xE0

    /**
     * Decodifica un paquete de 3 bytes en un TriageResult.
     *
     * @param bytes Paquete recibido (exactamente 3 bytes)
     * @return TriageResult reconstruido, o null si el paquete es inválido.
     *         Nada se rellena con valores supuestos: lo que no se sabe leer se rechaza.
     */
    fun decode(bytes: ByteArray): TriageResult? {
        if (bytes.size != 3) return null

        val flags = bytes[0].toInt() and 0xFF
        // Bits 5-7 reservados: toBytes() siempre los deja en 0. Si llegan en 1,
        // el paquete no salio de una baliza BANSHEE con este formato.
        if (flags and RESERVED_FLAGS_MASK != 0) return null
        val byte1 = bytes[1].toInt() and 0xFF
        val byte2 = bytes[2].toInt() and 0xFF

        // Byte 0 — flags de estado
        val conscious    = (flags ushr 4) and 1 == 1
        val breathing    = (flags ushr 3) and 1 == 1
        val chestPain    = (flags ushr 2) and 1 == 1
        val canMove      = (flags ushr 1) and 1 == 1
        val othersNearby = flags and 1 == 1

        // Byte 1 — prioridad (2 bits altos) + timestamp comprimido
        val priorityCode = (byte1 ushr 6) and 0x03
        // Prioridad desconocida = paquete invalido (antes se inventaba YELLOW)
        val priority = TriagePriority.entries.firstOrNull { it.code == priorityCode }
            ?: return null

        // Timestamp comprimido (14 bits en segundos)
        val tsCompressed = ((byte1 and 0x3F) shl 8) or byte2
        val timestamp = tsCompressed.toLong() * 1000

        return TriageResult(
            priority = priority,
            conscious = conscious,
            breathing = breathing,
            chestPain = chestPain,
            canMove = canMove,
            othersNearby = othersNearby,
            timestamp = timestamp
        )
    }

    /**
     * Paquete que puede mostrarse al rescatista y subirse a Firestore: debe
     * decodificarse Y ser consistente. Un paquete contradictorio (p. ej. GREEN
     * sin respirar) no salio de [TriageEngine]; mostrarlo seria dar por cierto
     * un dato que el sistema no puede respaldar. null = descartar.
     */
    fun decodeForRescuer(bytes: ByteArray): TriageResult? =
        decode(bytes)?.takeIf { isConsistent(it) }

    /**
     * Valida la integridad básica de un paquete decodificado.
     * Un paquete con prioridad BLACK pero conscious=true es contradictorio.
     */
    fun isConsistent(result: TriageResult): Boolean {
        // Si está inconsciente, la prioridad debería ser BLACK o RED
        if (!result.conscious && result.priority == TriagePriority.GREEN) return false
        // Si no respira, no debería ser GREEN
        if (!result.breathing && result.priority == TriagePriority.GREEN) return false
        return true
    }
}
