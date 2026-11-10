package com.banshee.android.core.acoustic

/**
 * Formato de la trama sismica de BANSHEE. Fuente unica de verdad para el
 * transmisor (LraTransmitter), el receptor (OokFrameReceiver) y el simulador.
 *
 * MODULACION: OOK (on-off keying) sobre la resonancia del LRA.
 * El LRA solo puede encenderse y apagarse; mientras esta encendido vibra a su
 * frecuencia de resonancia propia (150-250 Hz segun el modelo). La API de
 * Android no permite barrer esa frecuencia en hardware comun (sin control de
 * amplitud ni de frecuencia, como el NOTE 60). Por eso cada simbolo es
 * "vibra" (1) o "silencio" (0), y el receptor mide energia, no forma de onda.
 *
 * Trama (13 + 80 = 93 slots, 23.25 s):
 *   [Barker-13 en OOK] [3 bytes de datos + CRC-16/CCITT-FALSE, en Manchester]
 *
 * Los 3 bytes de datos son uno de tres paquetes, según (bit 6, bit 5) del byte 0
 * (tabla completa en TriageDecoder): 00 = triaje real, 01 = "sin respuesta"
 * (D1, minutos desde la alerta), 11 = "dejó de responder" (D1b, minutos desde
 * el último golpe y preguntas contestadas). El bit 7 está reservado (0).
 *
 * Cada simbolo ocupa un slot de SLOT_MS: SYMBOL_ON_MS de vibracion (o
 * silencio) seguidos de SYMBOL_GAP_MS de silencio para que el actuador y la
 * estructura dejen de resonar antes del siguiente simbolo.
 *
 * El CRC-16 hace que un paquete con bits mal leidos se DESCARTE en vez de
 * mostrarse como triaje real. La baliza repite cada 30 s: el rescatista
 * reintenta con la siguiente trama, nunca acepta datos sin verificar.
 */
object SeismicFrame {

    const val SYMBOL_ON_MS = 200L
    const val SYMBOL_GAP_MS = 50L
    const val SLOT_MS = SYMBOL_ON_MS + SYMBOL_GAP_MS

    val PREAMBLE: IntArray = BarkerCode.BARKER_13

    const val DATA_BYTES = 3
    const val CRC_BYTES = 2
    const val PAYLOAD_BITS = (DATA_BYTES + CRC_BYTES) * 8

    /**
     * CODIFICACION MANCHESTER del payload: bit 1 = [vibra, silencio], bit 0 =
     * [silencio, vibra]. Dos razones, ambas medidas en el NOTE 60 (9 nov 2026):
     *  1. En OOK directo, los datos podian imitar al preambulo: el payload
     *     "1111110111010..." contiene un Barker-13 casi perfecto y el receptor se
     *     sincronizo 17 slots tarde (trama descartada por CRC). Con Manchester el
     *     payload nunca tiene mas de 2 simbolos iguales seguidos, y Barker-13
     *     empieza con 5 vibraciones: imposible confundirlos.
     *  2. Cada bit se decide comparando sus dos mitades (cual tiene mas energia),
     *     sin umbral global: tolera que el acoplamiento cambie durante la trama.
     */
    const val PAYLOAD_SLOTS = PAYLOAD_BITS * 2

    val TOTAL_SLOTS: Int = PREAMBLE.size + PAYLOAD_SLOTS

    /** Bits del paquete (datos + CRC), MSB primero. */
    fun payloadBits(data: ByteArray): IntArray {
        val packet = buildPacket(data)
        val bits = IntArray(PAYLOAD_BITS)
        var k = 0
        for (byte in packet) {
            for (b in 7 downTo 0) bits[k++] = (byte.toInt() ushr b) and 1
        }
        return bits
    }

    /**
     * Secuencia de simbolos OOK de la trama completa (1 = vibra, 0 = silencio).
     *
     * @param data Paquete de triaje de exactamente [DATA_BYTES] bytes
     */
    fun symbols(data: ByteArray): IntArray {
        val out = IntArray(TOTAL_SLOTS)
        for (i in PREAMBLE.indices) out[i] = if (PREAMBLE[i] == 1) 1 else 0
        var k = PREAMBLE.size
        for (bit in payloadBits(data)) {
            out[k++] = bit       // primera mitad
            out[k++] = 1 - bit   // segunda mitad
        }
        return out
    }

    /** Datos + CRC-16 (big-endian). */
    fun buildPacket(data: ByteArray): ByteArray {
        require(data.size == DATA_BYTES) { "El paquete de triaje debe tener $DATA_BYTES bytes, tiene ${data.size}" }
        val crc = crc16(data)
        return data + byteArrayOf((crc ushr 8).toByte(), (crc and 0xFF).toByte())
    }

    /**
     * Valida el CRC de un paquete recibido.
     *
     * @return Los [DATA_BYTES] bytes de datos si el CRC coincide, o null.
     */
    fun checkPacket(packet: ByteArray): ByteArray? {
        if (packet.size != DATA_BYTES + CRC_BYTES) return null
        val data = packet.copyOfRange(0, DATA_BYTES)
        val received = ((packet[DATA_BYTES].toInt() and 0xFF) shl 8) or
                (packet[DATA_BYTES + 1].toInt() and 0xFF)
        return if (crc16(data) == received) data else null
    }

    /** Agrupa los bits del payload (MSB primero) en bytes. */
    fun bitsToBytes(bits: IntArray): ByteArray {
        val out = ByteArray(bits.size / 8)
        for (i in out.indices) {
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or (bits[i * 8 + b] and 1)
            out[i] = v.toByte()
        }
        return out
    }

    /** CRC-16/CCITT-FALSE: polinomio 0x1021, valor inicial 0xFFFF. */
    fun crc16(bytes: ByteArray): Int {
        var crc = 0xFFFF
        for (byte in bytes) {
            crc = crc xor ((byte.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
                crc = crc and 0xFFFF
            }
        }
        return crc
    }
}
