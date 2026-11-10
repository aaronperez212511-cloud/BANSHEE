package com.banshee.android.core.triage

/**
 * Lo que puede traer un paquete de baliza válido: el triaje real, el aviso
 * "sin respuesta" (D1) o el aviso "dejó de responder" (D1b).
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

    /**
     * Mismo orden que "sin respuesta" (arriba de todo).
     * @property minutes  minutos medidos desde el último golpe (0-31, 31 = tope)
     * @property answered preguntas que contestó antes de callar (1-4)
     */
    data class StoppedResponding(val minutes: Int, val answered: Int) : DecodedPacket {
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
 *   Byte 0: [0][0][0][conscious:1][breathing:1][chestPain:1][canMove:1][othersNearby:1]
 *   Byte 1: [priority:2][timestamp_hi:6]
 *   Byte 2: [timestamp_lo:8]
 *   Timestamp: 14 bits (segundos modulo 16384).
 *
 * Los bits 5 y 6 del byte 0 dicen qué paquete es ([NoResponsePacket]):
 *   bit 6 | bit 5 | paquete
 *   ------+-------+---------------------------------------------------------
 *     0   |   0   | triaje real (arriba)
 *     0   |   1   | "sin respuesta" (D1): bits 0-4 = min desde la alerta
 *     1   |   1   | "dejó de responder" (D1b): bits 0-4 = min desde el último
 *         |       | golpe; byte 1 bits 6-7 = preguntas contestadas - 1
 *     1   |   0   | inválido: se rechaza
 * El bit 7 está reservado: siempre 0.
 */
object TriageDecoder {

    // Bit 7 del byte 0: libre. Bit 5 = silencio (D1), bit 6 = "dejó de responder" (D1b).
    private const val RESERVED_FLAGS_MASK = 0x80

    /**
     * Decodifica un paquete de 3 bytes.
     *
     * @param bytes Paquete recibido (exactamente 3 bytes)
     * @return el triaje o un aviso de silencio, o null si el paquete es inválido.
     *         Nada se rellena con valores supuestos: lo que no se sabe leer se rechaza.
     */
    fun decode(bytes: ByteArray): DecodedPacket? {
        if (bytes.size != 3) return null

        val flags = bytes[0].toInt() and 0xFF
        val byte1 = bytes[1].toInt() and 0xFF
        val byte2 = bytes[2].toInt() and 0xFF
        // Bit 7 reservado: las balizas siempre lo dejan en 0. Si llega en 1,
        // el paquete no salio de una baliza BANSHEE con este formato.
        if (flags and RESERVED_FLAGS_MASK != 0) return null

        val silent = flags and NoResponsePacket.FLAG_BIT != 0
        val stopped = flags and NoResponsePacket.STOPPED_BIT != 0
        // "Dejó de responder" sin la bandera de silencio no lo arma ninguna baliza.
        if (stopped && !silent) return null

        val minutes = flags and NoResponsePacket.MINUTES_MASK
        if (stopped) {
            return DecodedPacket.StoppedResponding(
                minutes = minutes,
                answered = (byte1 ushr NoResponsePacket.ANSWERED_SHIFT) + NoResponsePacket.MIN_ANSWERED
            )
        }
        // "Sin respuesta": solo importan los minutos. La prioridad no existe
        // (no hubo respuesta) y se ignora.
        if (silent) return DecodedPacket.NoResponse(minutes)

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
