package com.banshee.android.core.triage

/**
 * Paquete "sin respuesta" (D1): lo que transmite la baliza cuando la víctima
 * no golpea en la primera pregunta.
 *
 * FUNDAMENTO: una víctima inconsciente no puede contestar el triaje, pero su
 * teléfono sí puede vibrar. Sin este paquete el LRA quedaba callado mientras
 * Q1 se repetía sin fin, y el geófono del rescatista no tenía nada que captar:
 * justo la víctima más grave era la única invisible. El paquete viaja por el
 * mismo canal OOK + Barker-13 + CRC-16 que el triaje real (3 bytes).
 *
 * Formato (3 bytes):
 *   Byte 0: [00][1][minutes:5]   bit 5 = bandera "sin respuesta"
 *   Byte 1: [priority:2 = 00][alertStart_hi:6]
 *   Byte 2: [alertStart_lo:8]
 *
 * `minutes` son minutos MEDIDOS desde que empezó la alerta (reloj monótono),
 * con tope [MAX_MINUTES] porque solo hay 5 bits. Los 14 bits de `alertStart`
 * son los segundos de inicio de la alerta (módulo 16384, igual que el
 * timestamp del triaje): no cambian entre repeticiones, así el rescatista
 * agrupa las repeticiones de la misma baliza. Los bits de prioridad van en 0 y
 * el decodificador los ignora: aquí no hay prioridad, no hubo respuesta.
 */
object NoResponsePacket {
    const val FLAG_BIT = 0x20
    const val MINUTES_MASK = 0x1F
    const val MAX_MINUTES = 31

    /** Q1 sin golpes durante estas rondas seguidas => transmitir "sin respuesta". */
    const val SILENT_ROUNDS = 3

    /**
     * Nombre y código en Firestore y en el mapa. No viajan en el paquete. El
     * código 4 lo deja ARRIBA de YELLOW y GREEN al ordenar por priorityCode.
     */
    const val PRIORITY_NAME = "NO_RESPONSE"
    const val PRIORITY_CODE = 4

    /** Minutos enteros entre dos lecturas del reloj monótono (ms), con tope de 31. */
    fun minutesSince(startElapsedMs: Long, nowElapsedMs: Long): Int =
        ((nowElapsedMs - startElapsedMs) / 60_000L).coerceIn(0L, MAX_MINUTES.toLong()).toInt()

    /** @param alertStartedAtMs hora de pared (ms) a la que empezó la alerta */
    fun toBytes(minutes: Int, alertStartedAtMs: Long): ByteArray {
        require(minutes in 0..MAX_MINUTES) { "minutos fuera de 0..$MAX_MINUTES: $minutes" }
        val ts = ((alertStartedAtMs / 1000) and TriageResult.TIMESTAMP_MASK).toInt()
        return byteArrayOf(
            (FLAG_BIT or minutes).toByte(),
            (ts ushr 8).toByte(),     // bits 6-7 (prioridad) quedan en 0
            (ts and 0xFF).toByte()
        )
    }
}

/**
 * Regla de D1 como función pura: cuenta las rondas de Q1 sin ningún golpe y
 * dice si la baliza debe transmitir "sin respuesta".
 *
 *  - Ronda sin golpes (timeout): suma 1. Al llegar a [NoResponsePacket.SILENT_ROUNDS]
 *    empieza a transmitir.
 *  - 3+ golpes (ambiguos): hubo golpes, la cuenta vuelve a 0. Si ya
 *    transmitía, sigue: golpes ambiguos no son una respuesta.
 *  - Respuesta válida a Q1: deja de transmitir y la cuenta vuelve a 0.
 *
 * @property silentRounds rondas seguidas de Q1 sin golpes
 * @property signaling    true = transmitir el paquete "sin respuesta"
 */
data class NoResponseWatch(val silentRounds: Int = 0, val signaling: Boolean = false) {

    fun afterSilentRound(): NoResponseWatch {
        val rounds = silentRounds + 1
        return NoResponseWatch(rounds, signaling || rounds >= NoResponsePacket.SILENT_ROUNDS)
    }

    fun afterAmbiguousTaps(): NoResponseWatch = copy(silentRounds = 0)

    fun afterAnswer(): NoResponseWatch = NoResponseWatch()
}
