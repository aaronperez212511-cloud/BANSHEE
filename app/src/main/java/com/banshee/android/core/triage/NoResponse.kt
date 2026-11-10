package com.banshee.android.core.triage

/**
 * Paquetes de silencio: lo que transmite la baliza cuando la víctima deja de
 * golpear. Dos casos:
 *  - "sin respuesta" (D1): Q1 sin golpes; nunca contestó nada.
 *  - "dejó de responder" (D1b): contestó Q1 (y quizá más) y una pregunta
 *    posterior se quedó sin golpes.
 *
 * FUNDAMENTO: una víctima inconsciente no puede contestar el triaje, pero su
 * teléfono sí puede vibrar. Sin estos paquetes el LRA quedaba callado mientras
 * la pregunta se repetía sin fin, y el geófono del rescatista no tenía nada
 * que captar: justo la víctima que empeora era la única invisible. Viajan por
 * el mismo canal OOK + Barker-13 + CRC-16 que el triaje real (3 bytes).
 *
 * Formato (3 bytes):
 *   Byte 0: [0][stopped:1][1][minutes:5]   bit 5 = bandera de silencio
 *   Byte 1: [answered-1:2][alertStart_hi:6]
 *   Byte 2: [alertStart_lo:8]
 *
 *  - stopped = 0: "sin respuesta" (D1). `minutes` = minutos MEDIDOS desde que
 *    empezó la alerta. Los 2 bits altos del byte 1 van en 0 y se ignoran.
 *  - stopped = 1: "dejó de responder" (D1b). `minutes` = minutos MEDIDOS desde
 *    el último golpe detectado. `answered-1` = cuántas preguntas contestó,
 *    menos 1 (0..3 => 1..4; Q1 siempre está contestada y con 5 contestadas ya
 *    hay triaje real). Las respuestas en sí NO viajan: en 5 bits libres no
 *    cabe "sí", "no" y "no preguntado" de Q2-Q4 sin confundir "no" con
 *    "no preguntado".
 *
 * `minutes` lleva tope [MAX_MINUTES] porque solo hay 5 bits. Los 14 bits de
 * `alertStart` son los segundos de inicio de la alerta (módulo 16384, igual que
 * el timestamp del triaje): no cambian entre repeticiones, así el rescatista
 * agrupa las repeticiones de la misma baliza.
 */
object NoResponsePacket {
    const val FLAG_BIT = 0x20
    /** Byte 0 bit 6: "respondió antes y ahora calla" (D1b). Solo vale junto con [FLAG_BIT]. */
    const val STOPPED_BIT = 0x40
    const val MINUTES_MASK = 0x1F
    const val MAX_MINUTES = 31

    /** Byte 1 bits 6-7 en "dejó de responder": preguntas contestadas - 1. */
    const val ANSWERED_SHIFT = 6
    const val MIN_ANSWERED = 1
    const val MAX_ANSWERED = 4

    /** Una pregunta sin golpes durante estas rondas seguidas => transmitir silencio. */
    const val SILENT_ROUNDS = 3

    /**
     * Nombre y código en Firestore y en el mapa. No viajan en el paquete. El
     * código 4 lo deja ARRIBA de YELLOW y GREEN al ordenar por priorityCode.
     * "Dejó de responder" usa los mismos, más el campo `stoppedResponding`.
     */
    const val PRIORITY_NAME = "NO_RESPONSE"
    const val PRIORITY_CODE = 4

    /** Minutos enteros entre dos lecturas del reloj monótono (ms), con tope de 31. */
    fun minutesSince(startElapsedMs: Long, nowElapsedMs: Long): Int =
        ((nowElapsedMs - startElapsedMs) / 60_000L).coerceIn(0L, MAX_MINUTES.toLong()).toInt()

    /**
     * "Sin respuesta" (D1).
     * @param alertStartedAtMs hora de pared (ms) a la que empezó la alerta
     */
    fun toBytes(minutes: Int, alertStartedAtMs: Long): ByteArray =
        build(FLAG_BIT, minutes, prefix = 0, alertStartedAtMs)

    /**
     * "Dejó de responder" (D1b).
     * @param minutes  minutos medidos desde el último golpe detectado
     * @param answered preguntas contestadas antes de callar (1..4)
     * @param alertStartedAtMs hora de pared (ms) a la que empezó la alerta
     */
    fun stoppedRespondingBytes(minutes: Int, answered: Int, alertStartedAtMs: Long): ByteArray {
        require(answered in MIN_ANSWERED..MAX_ANSWERED) {
            "contestadas fuera de $MIN_ANSWERED..$MAX_ANSWERED: $answered"
        }
        return build(FLAG_BIT or STOPPED_BIT, minutes, prefix = answered - MIN_ANSWERED, alertStartedAtMs)
    }

    private fun build(flags: Int, minutes: Int, prefix: Int, alertStartedAtMs: Long): ByteArray {
        require(minutes in 0..MAX_MINUTES) { "minutos fuera de 0..$MAX_MINUTES: $minutes" }
        val ts = ((alertStartedAtMs / 1000) and TriageResult.TIMESTAMP_MASK).toInt()
        return byteArrayOf(
            (flags or minutes).toByte(),
            ((prefix shl ANSWERED_SHIFT) or (ts ushr 8)).toByte(),
            (ts and 0xFF).toByte()
        )
    }
}

/** Qué aviso de silencio debe transmitir la baliza. */
sealed interface SilenceAlert {
    /** D1: Q1 sin golpes; la víctima no contestó nada. */
    object NoResponse : SilenceAlert

    /** D1b: contestó [answered] preguntas (Q1 incluida) y la siguiente se quedó sin golpes. */
    data class StoppedResponding(val answered: Int) : SilenceAlert
}

/**
 * Regla de D1 y D1b como función pura: cuenta las rondas sin ningún golpe de
 * la pregunta en curso y dice qué aviso de silencio transmitir.
 *
 *  - Ronda sin golpes (timeout): suma 1. Al llegar a [NoResponsePacket.SILENT_ROUNDS]
 *    empieza a transmitir.
 *  - 3+ golpes (ambiguos): hubo golpes, la cuenta vuelve a 0. Si ya
 *    transmitía, sigue: golpes ambiguos no son una respuesta.
 *  - Respuesta válida: deja de transmitir, la cuenta vuelve a 0 y suma una
 *    pregunta contestada.
 *
 * @property silentRounds rondas seguidas de la pregunta en curso sin golpes
 * @property signaling    true = transmitir un aviso de silencio
 * @property answered     preguntas contestadas hasta ahora
 */
data class NoResponseWatch(
    val silentRounds: Int = 0,
    val signaling: Boolean = false,
    val answered: Int = 0
) {

    fun afterSilentRound(): NoResponseWatch {
        val rounds = silentRounds + 1
        return copy(silentRounds = rounds, signaling = signaling || rounds >= NoResponsePacket.SILENT_ROUNDS)
    }

    fun afterAmbiguousTaps(): NoResponseWatch = copy(silentRounds = 0)

    fun afterAnswer(): NoResponseWatch = NoResponseWatch(answered = answered + 1)

    /** null = nada que avisar. Sin respuestas = D1; con Q1 contestada = D1b. */
    val alert: SilenceAlert?
        get() = when {
            !signaling -> null
            answered == 0 -> SilenceAlert.NoResponse
            else -> SilenceAlert.StoppedResponding(answered)
        }
}
