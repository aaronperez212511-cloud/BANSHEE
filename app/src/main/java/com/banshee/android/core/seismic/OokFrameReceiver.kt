package com.banshee.android.core.seismic

import com.banshee.android.core.acoustic.SeismicFrame
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Receptor OOK de tramas BANSHEE. Kotlin puro, sin dependencias de Android:
 * lo usan igual SeismicReceiver (acelerometro real) y PipelineSimulator.
 *
 * POR QUE ENERGIA Y NO FORMA DE ONDA:
 * El acelerometro muestrea a ~200 Hz (limite de Nyquist 100 Hz). La resonancia
 * del LRA (150-250 Hz) llega aliasada a |f_r - 200 Hz| y la frecuencia exacta
 * cambia por modelo. Una plantilla de forma de onda nunca coincidiria. La
 * ENERGIA del simbolo si sobrevive al aliasing, sin importar a que frecuencia
 * caiga. Limite fisico: si f_r queda a ~5 Hz de la tasa de muestreo, el alias
 * cae cerca de DC y el filtro que quita la gravedad tambien lo quita. Por eso
 * el transmisor registra f_r real (Vibrator.getResonantFrequency) para medirlo.
 *
 * PIPELINE:
 *   1. Pasa-altos de 1 polo por eje (quita gravedad e inclinacion lenta).
 *   2. Energia por eje (x^2, y^2, z^2) y su suma.
 *   3. Bins de BIN_MS por TIMESTAMP del sensor (no por conteo de muestras):
 *      tolera que la tasa real no sea 200 Hz exactos ni uniforme.
 *   4. Sincronia: Pearson entre la energia de los 13 slots del preambulo (bin
 *      a bin, en la ventana de decision) y la envolvente esperada de Barker-13.
 *      Se ignoran los primeros 50 ms de cada simbolo (guarda contra ecos del
 *      simbolo anterior). Se evalua en cada eje y
 *      en la suma (el LRA vibra sobre todo en UN eje del plano del telefono;
 *      sumar el ruido de los 3 ejes cuesta hasta 4.8 dB). Se toma el pico local.
 *   5. Combinacion de ejes con pesos MEDIDOS en el propio preambulo
 *      (contraste encendido/apagado de cada eje), no supuestos.
 *   6. Cada bit Manchester se decide comparando la energia de sus dos mitades
 *      (sin umbral global). Una mitad sin muestras deja el bit borrado.
 *   7. CRC-16, con hasta 3 bits borrados recuperados (decodeWithErasures).
 *      Si falla, la trama se descarta y se espera la siguiente.
 */
class OokFrameReceiver(
    private val syncMinCorr: Double = SYNC_MIN_CORR,
    /** Se llama con la energia media (suma de ejes) de cada bin de 25 ms terminado; NaN si vacio. */
    private val onBinEnergy: ((Double) -> Unit)? = null,
    /**
     * EXPERIMENTAL, off by default. When false the receiver is the energy detector described above,
     * unchanged. When true, the per-slot, per-axis scalar used by the axis weights and by the
     * Manchester decision is the maximum over a Goertzel bank (5 to 95 Hz, 5 Hz steps) of
     * |X(f)|^2 / N on the high-pass samples of the slot's decision window, instead of the mean
     * energy of that window. Synchronisation (Pearson over 25 ms energy bins), axis-weight formula,
     * Manchester rule, erasures and CRC-16 are the same code in both modes.
     *
     * The bank does not know the channel frequency (the LRA alias changes per phone model).
     * See docs/investigacion-vibracion.md §10.3 for the measured effect in the simulator.
     */
    private val useGoertzel: Boolean = false
) {

    companion object {
        // Goertzel bank (only used when useGoertzel = true). Bins 5, 10, ..., 95 Hz at fs = 200 Hz.
        const val GOERTZEL_FS_HZ = 200.0
        const val GOERTZEL_MIN_HZ = 5
        const val GOERTZEL_MAX_HZ = 95
        const val GOERTZEL_STEP_HZ = 5
        val GOERTZEL_BANK_HZ: List<Int> = (GOERTZEL_MIN_HZ..GOERTZEL_MAX_HZ step GOERTZEL_STEP_HZ).toList()
        private val GOERTZEL_OMEGAS = DoubleArray(GOERTZEL_BANK_HZ.size) {
            Goertzel.omega(GOERTZEL_BANK_HZ[it].toDouble(), GOERTZEL_FS_HZ)
        }

        const val BIN_MS = 25L
        private const val BIN_NS = BIN_MS * 1_000_000L
        val SLOT_BINS = (SeismicFrame.SLOT_MS / BIN_MS).toInt()
        val ON_BINS = (SeismicFrame.SYMBOL_ON_MS / BIN_MS).toInt()
        val FRAME_BINS = SeismicFrame.TOTAL_SLOTS * SLOT_BINS
        private val PREAMBLE_BINS = SeismicFrame.PREAMBLE.size * SLOT_BINS

        // GUARDA contra multitrayecto: los ecos de un simbolo llegan hasta
        // ~100 ms despues (modelo del canal). El silencio de 50 ms no basta, asi
        // que los primeros GUARD_BINS de cada simbolo no se usan para decidir.
        // Guarda total = 50 ms de silencio + 50 ms ignorados = 100 ms.
        const val GUARD_BINS = 2

        // Bins usados por simbolo para decidir (los ultimos 150 ms de los 200 ms)
        private val DECISION_BINS = ON_BINS - GUARD_BINS

        // Pearson minimo sobre los 13 x 6 = 78 bins de decision del preambulo.
        // Con solo ruido, la desviacion de r es ~1/sqrt(77) = 0.114: r >= 0.6
        // esta a ~5.3 sigmas. Verificado en noiseOnlyNeverProducesAPacket.
        const val SYNC_MIN_CORR = 0.6

        // En OOK (1/0, no +1/-1) el Barker-13 tiene lobulos laterales altos al
        // correrse slots enteros (la racha 11111). El pico se confirma solo
        // tras recorrer un preambulo completo sin encontrar uno mayor.
        private val PEAK_HOLD_BINS = PREAMBLE_BINS

        // Corte del pasa-altos que elimina la gravedad (Hz)
        const val HIGH_PASS_HZ = 5.0

        // Canales: 0=x, 1=y, 2=z, 3=suma
        private const val CHANNELS = 4
        private const val SUM = 3

        // Envolvente esperada en los bins de decision del preambulo
        // (1 = LRA vibrando). TEMPLATE_BINS = posicion de cada bin en la trama.
        private val TEMPLATE_BINS = IntArray(SeismicFrame.PREAMBLE.size * DECISION_BINS) { i ->
            (i / DECISION_BINS) * SLOT_BINS + GUARD_BINS + (i % DECISION_BINS)
        }
        private val TEMPLATE = DoubleArray(TEMPLATE_BINS.size) { i ->
            if (SeismicFrame.PREAMBLE[i / DECISION_BINS] == 1) 1.0 else 0.0
        }
        private val TEMPLATE_MEAN = TEMPLATE.average()
        private val TEMPLATE_NORM = sqrt(TEMPLATE.sumOf { (it - TEMPLATE_MEAN) * (it - TEMPLATE_MEAN) })

        init {
            require(SeismicFrame.SLOT_MS % BIN_MS == 0L && SeismicFrame.SYMBOL_ON_MS % BIN_MS == 0L) {
                "Los tiempos de simbolo deben ser multiplos de BIN_MS"
            }
        }

        // Maximo de bits borrados que se recuperan con el CRC (ver decodeWithErasures)
        const val MAX_ERASURES = 3

        /**
         * Decodificacion por BORRADO. Un bit borrado tiene posicion conocida y
         * valor desconocido. Con k <= [MAX_ERASURES] borrados se prueban las 2^k
         * combinaciones y se acepta solo si EXACTAMENTE una pasa el CRC-16.
         *
         * POR QUE NO ES ADIVINAR: CRC-16/CCITT-FALSE (0x1021) tiene distancia de
         * Hamming 4 sobre la palabra de 40 bits (24 de datos + 16 de CRC): dos
         * paquetes validos distintos difieren en 4 bits o mas. Los candidatos
         * solo difieren en los k <= 3 bits borrados, asi que como mucho UNO puede
         * ser valido, y es el unico paquete compatible con todos los bits leidos.
         * Con 4 o mas borrados dos paquetes validos podrian caber: se rechaza.
         *
         * Limite: la garantia supone que los bits NO borrados se leyeron bien.
         * Para aceptar un paquete falso hacen falta (4 - k) bits mal leidos fuera
         * de los borrados, en vez de 4 sin borrados. El margen baja con cada
         * borrado; por eso el tope es 3 y no mas.
         *
         * @param bits   Bits del payload; los borrados pueden traer cualquier valor
         * @param erased Indices de los bits borrados
         * @return Los datos si exactamente un candidato pasa el CRC; null si no
         */
        fun decodeWithErasures(bits: IntArray, erased: List<Int>): ByteArray? {
            if (erased.size > MAX_ERASURES) return null
            val candidate = bits.copyOf()
            var found: ByteArray? = null
            for (mask in 0 until (1 shl erased.size)) {
                for (j in erased.indices) candidate[erased[j]] = (mask ushr j) and 1
                val data = SeismicFrame.checkPacket(SeismicFrame.bitsToBytes(candidate)) ?: continue
                if (found != null) return null  // dos candidatos validos: ambiguo, no se elige
                found = data
            }
            return found
        }
    }

    // ── Pasa-altos ──
    private var lastTsNs = Long.MIN_VALUE
    private val prevIn = DoubleArray(3)
    private val prevOut = DoubleArray(3)
    private val rc = 1.0 / (2.0 * PI * HIGH_PASS_HZ)

    // ── Bins de energia ──
    private var firstTsNs = Long.MIN_VALUE
    private var currentBin = -1L
    private val curSum = DoubleArray(CHANNELS)
    private var curCount = 0
    private val bins = ArrayDeque<DoubleArray>()  // potencia media por canal; NaN si vacio
    private var baseBin = 0L                      // indice absoluto de bins.first()

    // ── High-pass samples (kept only when useGoertzel = true) ──
    // The Goertzel bank needs the samples of a decision window, not the integrated energy.
    private class HpSample(val bin: Long, val y: DoubleArray)
    private val hpSamples = ArrayDeque<HpSample>()
    private val lastHp = DoubleArray(3)  // output of the last highPassEnergy call

    // ── Busqueda de sincronia ──
    private var nextCandidate = 0L
    private var pendingStart = -1L
    private var pendingCorr = 0.0
    private var sinceBest = 0
    private var confirmedStart = -1L
    private var confirmedCorr = 0.0

    fun reset() {
        lastTsNs = Long.MIN_VALUE
        prevIn.fill(0.0); prevOut.fill(0.0)
        firstTsNs = Long.MIN_VALUE
        currentBin = -1L
        curSum.fill(0.0); curCount = 0
        bins.clear(); baseBin = 0L
        hpSamples.clear()
        nextCandidate = 0L
        pendingStart = -1L; pendingCorr = 0.0; sinceBest = 0
        confirmedStart = -1L; confirmedCorr = 0.0
    }

    /**
     * Alimenta una muestra del acelerometro.
     *
     * @param timestampNs Timestamp del evento del sensor (ns, monotono)
     * @return Tramas sincronizadas en esta muestra (vacia casi siempre).
     *         Incluye tramas con CRC invalido para diagnostico: revisar [FrameDecode.data].
     */
    fun push(timestampNs: Long, ax: Double, ay: Double, az: Double): List<FrameDecode> {
        val energy = highPassEnergy(timestampNs, ax, ay, az)
        if (firstTsNs == Long.MIN_VALUE) firstTsNs = timestampNs
        val binIdx = (timestampNs - firstTsNs) / BIN_NS
        if (binIdx < currentBin) return emptyList()  // timestamp hacia atras: se ignora
        if (currentBin < 0) currentBin = binIdx

        // Hueco largo en el flujo del sensor: la trama en curso ya no es valida
        if (binIdx - currentBin > FRAME_BINS) {
            reset()
            return push(timestampNs, ax, ay, az)
        }

        var results: MutableList<FrameDecode>? = null
        while (binIdx > currentBin) {
            val bin = DoubleArray(CHANNELS) { if (curCount > 0) curSum[it] / curCount else Double.NaN }
            bins.addLast(bin)
            onBinEnergy?.invoke(bin[SUM])
            curSum.fill(0.0); curCount = 0
            currentBin++
            scan()?.let { (results ?: mutableListOf<FrameDecode>().also { l -> results = l }).add(it) }
            trim()
        }
        if (energy != null) {
            for (c in 0 until CHANNELS) curSum[c] += energy[c]
            curCount++
            if (useGoertzel) hpSamples.addLast(HpSample(binIdx, lastHp.copyOf()))
        }
        return results ?: emptyList()
    }

    private fun highPassEnergy(ts: Long, ax: Double, ay: Double, az: Double): DoubleArray? {
        val x = doubleArrayOf(ax, ay, az)
        if (lastTsNs == Long.MIN_VALUE || ts <= lastTsNs) {
            for (i in 0..2) { prevIn[i] = x[i]; prevOut[i] = 0.0 }
            lastTsNs = ts
            return null
        }
        val dt = (ts - lastTsNs) / 1e9
        lastTsNs = ts
        val alpha = rc / (rc + dt)
        val e = DoubleArray(CHANNELS)
        for (i in 0..2) {
            val y = alpha * (prevOut[i] + x[i] - prevIn[i])
            prevIn[i] = x[i]; prevOut[i] = y
            lastHp[i] = y
            e[i] = y * y
            e[SUM] += y * y
        }
        return e
    }

    /**
     * Busca el pico de sincronia y decodifica cuando la trama completa llego.
     * Un candidato se evalua en cuanto su preambulo esta en el buffer; el pico
     * se confirma tras PEAK_HOLD_BINS candidatos sin uno mayor.
     */
    private fun scan(): FrameDecode? {
        val end = baseBin + bins.size
        if (nextCandidate < baseBin) nextCandidate = baseBin

        while (confirmedStart < 0 && nextCandidate + PREAMBLE_BINS <= end) {
            val s = nextCandidate++
            val corr = syncCorr(s)
            if (pendingStart >= 0) {
                if (corr > pendingCorr) {
                    pendingStart = s; pendingCorr = corr; sinceBest = 0
                } else if (++sinceBest >= PEAK_HOLD_BINS) {
                    confirmedStart = pendingStart; confirmedCorr = pendingCorr
                    pendingStart = -1L; pendingCorr = 0.0; sinceBest = 0
                }
            } else if (corr >= syncMinCorr) {
                pendingStart = s; pendingCorr = corr; sinceBest = 0
            }
        }

        if (confirmedStart >= 0 && confirmedStart + FRAME_BINS <= end) {
            val frame = decode(confirmedStart, confirmedCorr)
            if (frame.data != null) nextCandidate = maxOf(nextCandidate, confirmedStart + FRAME_BINS)
            confirmedStart = -1L; confirmedCorr = 0.0
            return frame
        }
        return null
    }

    private fun trim() {
        var keepFrom = nextCandidate
        if (pendingStart >= 0) keepFrom = minOf(keepFrom, pendingStart)
        if (confirmedStart >= 0) keepFrom = minOf(keepFrom, confirmedStart)
        while (bins.isNotEmpty() && baseBin < keepFrom) {
            bins.removeFirst(); baseBin++
        }
        while (hpSamples.isNotEmpty() && hpSamples.first().bin < baseBin) hpSamples.removeFirst()
    }

    /** Mejor Pearson (entre ejes y suma) de la envolvente del preambulo en [s]. */
    private fun syncCorr(s: Long): Double {
        val from = (s - baseBin).toInt()
        var best = -1.0
        for (c in 0 until CHANNELS) {
            var mean = 0.0
            for (b in TEMPLATE_BINS) {
                val v = bins[from + b][c]
                if (v.isNaN()) return -1.0
                mean += v
            }
            mean /= TEMPLATE_BINS.size
            var num = 0.0; var den = 0.0
            for (i in TEMPLATE_BINS.indices) {
                val a = bins[from + TEMPLATE_BINS[i]][c] - mean
                num += a * (TEMPLATE[i] - TEMPLATE_MEAN)
                den += a * a
            }
            if (den > 0) {
                val r = num / (sqrt(den) * TEMPLATE_NORM)
                if (r > best) best = r
            }
        }
        return best
    }

    /** Energia media del canal [c] en la ventana de decision del slot [slot]. */
    private fun slotEnergy(start: Long, slot: Int, c: Int): Double {
        val from = (start - baseBin).toInt() + slot * SLOT_BINS + GUARD_BINS
        var sum = 0.0
        var n = 0
        for (i in from until from + DECISION_BINS) {
            val v = bins[i][c]
            if (!v.isNaN()) { sum += v; n++ }
        }
        return if (n > 0) sum / n else Double.NaN
    }

    /**
     * Goertzel-bank measure of every slot of the frame that starts at bin [start], per channel
     * (x, y, z, and the sum of the three). Same decision window as [slotEnergy]: the samples whose
     * 25 ms bin lies in [GUARD_BINS, ON_BINS) of the slot. For each axis the measure is
     * max over the bank of |X(f)|^2 / N, with N the number of samples in the window (the division
     * puts it on the same per-sample scale as the mean energy; for white noise E[|X|^2] = N * sigma^2).
     * NaN when the window has no samples, which becomes an erased bit exactly as in the energy path.
     * The frequency is NOT known: every bin competes, which is the realistic case (§10.3).
     */
    private fun goertzelSlotMeasures(start: Long): Array<DoubleArray> {
        val slots = SeismicFrame.TOTAL_SLOTS
        val windows = Array(slots) { Array(3) { ArrayList<Double>() } }
        val frameBins = slots * SLOT_BINS
        for (smp in hpSamples) {
            val rel = smp.bin - start
            if (rel < 0 || rel >= frameBins) continue
            val slot = (rel / SLOT_BINS).toInt()
            val offset = (rel % SLOT_BINS).toInt()
            if (offset < GUARD_BINS || offset >= ON_BINS) continue
            for (c in 0..2) windows[slot][c].add(smp.y[c])
        }
        return Array(slots) { slot ->
            val out = DoubleArray(CHANNELS)
            for (c in 0..2) {
                val w = windows[slot][c]
                out[c] = if (w.isEmpty()) Double.NaN else bankMax(w.toDoubleArray())
            }
            out[SUM] = if (out[0].isNaN()) Double.NaN else out[0] + out[1] + out[2]
            out
        }
    }

    private fun bankMax(x: DoubleArray): Double {
        var best = 0.0
        for (w0 in GOERTZEL_OMEGAS) {
            val mag = Goertzel.classicMagnitude(x, w0)
            val p = mag * mag / x.size
            if (p > best) best = p
        }
        return best
    }

    private fun decode(s: Long, corr: Double): FrameDecode {
        val code = SeismicFrame.PREAMBLE

        // Per-slot scalar: mean energy of the decision window (default) or Goertzel-bank maximum.
        val bank = if (useGoertzel) goertzelSlotMeasures(s) else null
        fun slotValue(slot: Int, c: Int): Double = bank?.get(slot)?.get(c) ?: slotEnergy(s, slot, c)

        // Niveles encendido/apagado por eje, medidos en el preambulo
        val mOn = DoubleArray(3)
        val mOff = DoubleArray(3)
        var onN = 0; var offN = 0
        for (k in code.indices) {
            if (code[k] == 1) onN++ else offN++
            for (c in 0..2) {
                val e = slotValue(k, c)
                if (code[k] == 1) mOn[c] += e else mOff[c] += e
            }
        }
        // Peso por eje = contraste medido / varianza del ruido (energia ~ potencia^2)
        val w = DoubleArray(3) { c ->
            mOn[c] /= onN; mOff[c] /= offN
            if (mOff[c] > 0 && mOn[c] > mOff[c]) (mOn[c] - mOff[c]) / (mOff[c] * mOff[c]) else 0.0
        }
        val wSum = w.sum()

        fun combined(slot: Int): Double {
            if (wSum <= 0) return slotValue(slot, SUM)
            var v = 0.0
            for (c in 0..2) v += w[c] * slotValue(slot, c)
            return v
        }

        var cOn = 0.0; var cOff = 0.0
        for (k in code.indices) {
            if (code[k] == 1) cOn += combined(k) else cOff += combined(k)
        }
        cOn /= onN; cOff /= offN
        val threshold = (cOn + cOff) / 2.0  // solo para el diagnostico slotDb

        // Manchester: bit 1 = [vibra, silencio]. Se decide por la mitad con mas
        // energia; no depende de un umbral global. Una mitad sin muestras (hueco
        // del sensor) deja el bit BORRADO: posicion conocida, valor desconocido.
        val erased = mutableListOf<Int>()
        val bits = IntArray(SeismicFrame.PAYLOAD_BITS) { i ->
            val first = combined(code.size + 2 * i)
            val second = combined(code.size + 2 * i + 1)
            if (first.isNaN() || second.isNaN()) { erased += i; 0 }  // 0 solo para el diagnostico
            else if (first > second) 1 else 0
        }
        val data = decodeWithErasures(bits, erased)
        val snrDb = if (cOff > 0 && cOn > cOff) 10 * log10((cOn - cOff) / cOff) else Double.NaN

        // Energia de cada slot en dB relativo al umbral (diagnostico en campo)
        val slotDb = DoubleArray(SeismicFrame.TOTAL_SLOTS) { k ->
            val e = combined(k)
            if (e > 0 && threshold > 0) 10 * log10(e / threshold) else Double.NaN
        }

        return FrameDecode(
            startTimestampNs = firstTsNs + s * BIN_NS,
            syncCorrelation = corr,
            payloadBits = bits,
            data = data,
            snrDb = snrDb,
            slotDbOverThreshold = slotDb,
            axisWeights = w.copyOf()
        )
    }
}

/**
 * Trama sincronizada por el preambulo.
 *
 * @property data Los 3 bytes de triaje si el CRC-16 es valido; null si no.
 *               Solo una trama con [data] != null puede mostrarse al rescatista.
 * @property snrDb SNR estimado con los niveles del preambulo (NaN si no medible)
 */
class FrameDecode(
    val startTimestampNs: Long,
    val syncCorrelation: Double,
    val payloadBits: IntArray,
    val data: ByteArray?,
    val snrDb: Double,
    /** Energia de cada uno de los [SeismicFrame.TOTAL_SLOTS] (93) slots en dB sobre el umbral de bit (>0 = "1"). */
    val slotDbOverThreshold: DoubleArray = DoubleArray(0),
    /** Peso medido de cada eje (x, y, z) en la decision. */
    val axisWeights: DoubleArray = DoubleArray(0)
)
