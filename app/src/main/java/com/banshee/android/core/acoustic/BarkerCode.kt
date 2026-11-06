package com.banshee.android.core.acoustic

/**
 * Implementación de códigos Barker para sincronización de paquetes sísmicos.
 *
 * FUNDAMENTO:
 * Los códigos Barker son secuencias binarias con autocorrelación periódica
 * óptima: el pico de correlación cuando la secuencia se alinea consigo misma
 * es N veces mayor que cualquier lóbulo lateral, donde N es la longitud.
 *
 * En escombros: el detector desliza el código Barker sobre el buffer continuo
 * del acelerómetro. Cuando el pico de correlación supera el umbral, se ha
 * encontrado el inicio exacto del paquete BANSHEE → timestamp de sincronización.
 *
 * Códigos Barker conocidos (todos los de longitud > 2):
 *   Longitud 3:  [+1, +1, -1]
 *   Longitud 4:  [+1, +1, -1, +1]
 *   Longitud 5:  [+1, +1, +1, -1, +1]
 *   Longitud 7:  [+1, +1, +1, -1, -1, +1, -1]  ← usado por BANSHEE
 *   Longitud 11: [+1, +1, +1, -1, -1, -1, +1, -1, -1, +1, -1]
 *   Longitud 13: [+1, +1, +1, +1, +1, -1, -1, +1, +1, -1, +1, -1, +1]
 *
 * BANSHEE usa el de longitud 13 — máxima discriminación con mínima overhead.
 */
object BarkerCode {

    // Código Barker de 13 bits — mejor relación pico/lóbulo lateral disponible
    val BARKER_13 = intArrayOf(1, 1, 1, 1, 1, -1, -1, 1, 1, -1, 1, -1, 1)

    // Código Barker de 7 bits — alternativa para condiciones de SNR extremadamente bajo
    val BARKER_7 = intArrayOf(1, 1, 1, -1, -1, 1, -1)

    /**
     * Convierte el código Barker en una secuencia de vibraciones LRA.
     * Bit +1 → chirp de duración [chirpDurationMs]
     * Bit -1 → silencio de la misma duración
     *
     * @return Par (timings, amplitudes) para VibrationEffect.createWaveform
     */
    fun toVibrationSequence(
        code: IntArray = BARKER_13,
        chirpDurationMs: Long = ChirpGenerator.CHIRP_DURATION_MS,
        gapMs: Long = 50L
    ): Pair<LongArray, IntArray> {
        val chirpGen = ChirpGenerator()
        val (chirpTimings, chirpAmplitudes) = chirpGen.generateWaveform()

        val allTimings    = mutableListOf<Long>()
        val allAmplitudes = mutableListOf<Int>()

        for (bit in code) {
            if (bit == 1) {
                // Bit 1 → emitir chirp
                allTimings.addAll(chirpTimings.toList())
                allAmplitudes.addAll(chirpAmplitudes.toList())
            } else {
                // Bit -1 → silencio equivalente
                allTimings.add(chirpDurationMs)
                allAmplitudes.add(0)
            }
            // Gap entre símbolos
            allTimings.add(gapMs)
            allAmplitudes.add(0)
        }

        return Pair(allTimings.toLongArray(), allAmplitudes.toIntArray())
    }

    /**
     * Calcula la autocorrelación del código Barker en lag=0 (valor esperado = N).
     * Útil para validar la calidad de detección en el receptor.
     */
    fun peakCorrelation(code: IntArray = BARKER_13): Int =
        code.sumOf { it * it }

    /**
     * Detecta la presencia del código Barker en un buffer de señal del acelerómetro.
     *
     * @param signal  Buffer de muestras del acelerómetro (normalizado)
     * @param code    Código Barker de referencia
     * @param threshold  Umbral de correlación normalizada (0.0–1.0)
     * @return Índice del inicio del paquete, o -1 si no se detecta
     */
    fun detect(
        signal: DoubleArray,
        code: IntArray = BARKER_13,
        threshold: Double = 0.7
    ): Int {
        val codeLen = code.size
        val peak = peakCorrelation(code).toDouble()
        var bestIdx = -1
        var bestCorr = 0.0

        for (i in 0..signal.size - codeLen) {
            var corr = 0.0
            for (j in code.indices) {
                corr += signal[i + j] * code[j]
            }
            val normCorr = corr / peak
            if (normCorr > threshold && normCorr > bestCorr) {
                bestCorr = normCorr
                bestIdx = i
            }
        }

        return bestIdx
    }
}
