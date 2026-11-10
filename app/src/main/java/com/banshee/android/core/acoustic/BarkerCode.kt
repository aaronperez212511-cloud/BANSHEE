package com.banshee.android.core.acoustic

/**
 * Codigos Barker para sincronizacion de tramas sismicas.
 *
 * FUNDAMENTO:
 * Los codigos Barker son secuencias binarias con autocorrelacion aperiodica
 * optima: el pico de correlacion cuando la secuencia se alinea consigo misma
 * es N, y ningun lobulo lateral pasa de 1 en magnitud.
 *
 * En BANSHEE cada elemento del codigo es un simbolo OOK completo (+1 = el LRA
 * vibra, -1 = silencio). El receptor (OokFrameReceiver) correlaciona la
 * ENERGIA de 13 slots con el codigo para encontrar el inicio de la trama.
 *
 * Codigos Barker conocidos (longitud > 2):
 *   Longitud 3:  [+1, +1, -1]
 *   Longitud 4:  [+1, +1, -1, +1]
 *   Longitud 5:  [+1, +1, +1, -1, +1]
 *   Longitud 7:  [+1, +1, +1, -1, -1, +1, -1]
 *   Longitud 11: [+1, +1, +1, -1, -1, -1, +1, -1, -1, +1, -1]
 *   Longitud 13: [+1, +1, +1, +1, +1, -1, -1, +1, +1, -1, +1, -1, +1]  <- usado por BANSHEE
 */
object BarkerCode {

    // Codigo Barker de 13 — mejor relacion pico/lobulo lateral (13:1)
    val BARKER_13 = intArrayOf(1, 1, 1, 1, 1, -1, -1, 1, 1, -1, 1, -1, 1)

    // Codigo Barker de 11 — respaldo SOLO si el 13 falla en pruebas fisicas
    val BARKER_11 = intArrayOf(1, 1, 1, -1, -1, -1, 1, -1, -1, 1, -1)

    /** Autocorrelacion en lag 0 (= N). */
    fun peakCorrelation(code: IntArray = BARKER_13): Int =
        code.sumOf { it * it }
}
