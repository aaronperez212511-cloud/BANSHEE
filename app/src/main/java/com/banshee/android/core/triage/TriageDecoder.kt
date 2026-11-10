package com.banshee.android.core.triage

/**
 * Lo que puede traer un paquete de baliza válido: el triaje real o el aviso
 * "sin respuesta" (D1).
 */
sealed interface DecodedPacket {
    /** Código para ordenar el mapa: igual que priorityCode en Firestore. */
    val priorityCode: Int

    data class Triage(val result: TriageResult) : DecodedPacket {
        override val priorityCode: Int get() = result.priority.code
    }

    /** @property minutes minutos medidos desde el inicio de la alerta (0-31, 31 = tope) */
    data class NoResponse(val minutes: Int) : DecodedPacket {
        override val priorityCode: Int get() = NoResponsePacket.PRIORITY_CODE
    }
}

/**
 * Decodificador del paquete de triaje recibido vía señal sísmica.
 *
 * Realiza la operación inversa de TriageResult.toBytes() y de
 * NoResponsePacket.toBytes(): toma los 3 bytes demodulados por el
 * SeismicReceiver (ya validados por CRC-16) y reconstruye lo que la baliza
 * dijo.
 *
 * Formato del paquete de triaje (3 bytes) — debe coincidir con TriageResult.toBytes():
 *   Byte 0: [00][0][conscious:1][breathing:1][chestPain:1][canMove:1][othersNearby:1]
 *   Byte 1: [priority:2][timestamp_hi:6]
 *   Byte 2: [timestamp_lo:8]
 *   Timestamp: 14 bits (segundos modulo 16384).
 * Con el bit 5 del byte 0 en 1 es el paquete "sin respuesta" ([NoResponsePacket]).
 */
object TriageDecoder {

    // Bits 6-7 del byte 0: libres. El bit 5 es la bandera "sin respuesta" (D1).
    private const val RESERVED_FLAGS_MASK = 0xC0

    /**
     * Decodifica un paquete de 3 bytes.
     *
     * @param bytes Paquete recibido (exactamente 3 bytes)
     * @return el triaje o el aviso "sin respuesta", o null si el paquete es inválido.
     *         Nada se rellena con valores supuestos: lo que no se sabe leer se rechaza.
     */
    fun decode(bytes: ByteArray): DecodedPacket? {
        if (bytes.size != 3) return null

        val flags = bytes[0].toInt() and 0xFF
        // Bits 6-7 reservados: las balizas siempre los dejan en 0. Si llegan en 1,
        // el paquete no salio de una baliza BANSHEE con este formato.
        if (flags and RESERVED_FLAGS_MASK != 0) return null

        // "Sin respuesta": solo importan los minutos. La prioridad no existe
        // (no hubo respuesta) y se ignora.
        if (flags and NoResponsePacket.FLAG_BIT != 0) {
            return DecodedPacket.NoResponse(flags and NoResponsePacket.MINUTES_MASK)
        }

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

        return DecodedPacket.Triage(
            TriageResult(
                priority = priority,
                conscious = conscious,
                breathing = breathing,
                chestPain = chestPain,
                canMove = canMove,
                othersNearby = othersNearby,
                timestamp = timestamp
            )
        )
    }

    /**
     * Paquete que puede mostrarse al rescatista y subirse a Firestore: debe
     * decodificarse Y, si es triaje, ser consistente. Un paquete contradictorio
     * (p. ej. GREEN sin respirar) no salio de [TriageEngine]; mostrarlo seria
     * dar por cierto un dato que el sistema no puede respaldar. null = descartar.
     */
    fun decodeForRescuer(bytes: ByteArray): DecodedPacket? =
        decode(bytes)?.takeIf { it !is DecodedPacket.Triage || isConsistent(it.result) }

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
