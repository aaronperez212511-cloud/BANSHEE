package com.banshee.android

import com.banshee.android.core.acoustic.SeismicFrame
import com.banshee.android.core.seismic.OokFrameReceiver
import com.banshee.android.core.seismic.PipelineReport
import com.banshee.android.core.seismic.PipelineSimulator
import com.banshee.android.core.seismic.PlateMaterial
import com.banshee.android.core.seismic.SeismicChannelSimulator
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Simulator study (docs/investigacion-vibracion.md §10.3): does a Goertzel bank (19 bins, 5 to 95 Hz,
 * frequency unknown) in place of the per-slot mean energy lower the bit error rate of the real
 * [OokFrameReceiver] pipeline?
 *
 * It runs THE SAME sweep as [PipelineSweepTest] (same f_r, surfaces, sources, distances, trials and
 * per-trial seeds, so both variants see the identical channel recording) with
 * `OokFrameReceiver(useGoertzel = false)` (default energy detector) and `useGoertzel = true`, and
 * writes the per-cell comparison to `goertzel-vs-energy-result.txt` (working directory of the test,
 * `app/`; the `*-result.txt` pattern is not versioned).
 *
 * The test does not assert that the bank wins. It asserts what must hold whatever the outcome:
 * zero undetected errors (an accepted packet different from the one sent) in both variants, and the
 * safety checks of the Goertzel variant (clean channel decodes exactly, 10 minutes of noise accept
 * no packet). The channel is a MODEL with unmeasured coefficients (§5): the delta is a simulation
 * result, and the two-phone physical test remains the authority.
 */
class GoertzelVsEnergySweepTest {

    private val triage = TriageResult(
        priority = TriagePriority.RED,
        conscious = true, breathing = true, chestPain = true,
        canMove = false, othersNearby = true,
        timestamp = 1700000000000L
    )

    private val sim = PipelineSimulator()
    private val trials = 5

    private class Surface(val label: String, val plate: PlateMaterial, val thicknessM: Double)
    private class Source(val label: String, val forceN: Double, val noiseUg: Double)

    // Same lists as PipelineSweepTest. Keep them identical: the comparison is only valid on the same sweep.
    private val surfaces = listOf(
        Surface("wood 19mm", PlateMaterial.WOOD, 0.019),
        Surface("slab 10cm", PlateMaterial.CONCRETE, 0.10),
        Surface("slab 15cm", PlateMaterial.CONCRETE, 0.15),
        Surface("slab 20cm", PlateMaterial.CONCRETE, 0.20)
    )
    private val sources = listOf(
        Source("typical(1.0N,150ug)", 1.0, 150.0),
        Source("best(1.7N,60ug)", 1.7, 60.0)
    )
    private val resonancesHz = listOf(150.0, 175.0, 200.0, 235.0)
    private val distances = SeismicChannelSimulator.SWEEP_DISTANCES_M

    /** Outcome of the [trials] trials of one cell for one variant. */
    private class CellResult(
        val successes: Int,
        val synced: Int,
        /** Bit errors summed over the synced trials (BER is only defined when the frame was found). */
        val bitErrors: Int,
        val undetected: Int,
        val receivedSnrDb: Double
    ) {
        /** Mean BER over the synced trials; NaN when no trial synchronised. */
        val berSynced: Double
            get() = if (synced == 0) Double.NaN else bitErrors.toDouble() / (synced * SeismicFrame.PAYLOAD_BITS)
    }

    private fun runCell(
        useGoertzel: Boolean, fr: Double, s: Surface, src: Source, distIndex: Int, r: Double
    ): CellResult {
        var ok = 0; var synced = 0; var errors = 0; var undetected = 0
        var snr = Double.NaN
        for (t in 0 until trials) {
            val rep: PipelineReport = sim.simulate(
                triage, horizontalDistanceMeters = r,
                slabThicknessMeters = s.thicknessM, plate = s.plate,
                lraForceN = src.forceN, noiseDensityUgPerRtHz = src.noiseUg,
                lraResonanceHz = fr, seed = distIndex * 1000L + t,   // same seeds as PipelineSweepTest
                useGoertzel = useGoertzel
            )
            snr = rep.snrDb
            if (rep.success) ok++
            if (rep.undetectedError) undetected++
            if (rep.barkerDetected) {
                synced++
                errors += (rep.bitErrorRate * SeismicFrame.PAYLOAD_BITS).roundToInt()
            }
        }
        return CellResult(ok, synced, errors, undetected, snr)
    }

    private fun fmtBer(b: Double) = if (b.isNaN()) "  n/a" else "%.3f".format(b)

    @Test
    fun goertzelBankVersusEnergyDetectorOnTheSameSweep() {
        val sb = StringBuilder()
        sb.appendLine("Goertzel bank (19 bins, 5-95 Hz, unknown frequency) vs energy detector, same sweep as PipelineSweepTest")
        sb.appendLine("Frame: Barker-13 + 24 bits + CRC-16 = ${SeismicFrame.TOTAL_SLOTS} slots; $trials trials per cell, seed = distanceIndex*1000 + trial")
        sb.appendLine("ok = exact packet with valid CRC; sync = frame found within half a slot of the true start (identical in both variants:")
        sb.appendLine("synchronisation is the same energy-bin Pearson code); BER = payload bit errors / 40 over the synced trials only.")
        sb.appendLine("SIMULATION of a channel model with unmeasured coefficients; the two-phone physical test is the authority.")
        sb.appendLine("Columns per cell: received SNR per sample | energy ok/sync BER | goertzel ok/sync BER | dOk (goertzel - energy)")
        sb.appendLine()

        var undetectedEnergy = 0
        var undetectedGoertzel = 0
        var cells = 0
        var okE = 0; var okG = 0
        var syncE = 0; var syncG = 0
        var errE = 0; var errG = 0
        var better = 0; var worse = 0; var same = 0
        // Cells where the two variants do not both sit at the extremes: the only place a difference can show up.
        var transitionCells = 0
        var tOkE = 0; var tOkG = 0; var tSync = 0; var tErrE = 0; var tErrG = 0
        var syncMismatch = 0

        for (fr in resonancesHz) {
            for (s in surfaces) {
                for (src in sources) {
                    sb.appendLine("f_r=${fr.toInt()}Hz ${s.label} ${src.label}")
                    for ((i, r) in distances.withIndex()) {
                        val e = runCell(false, fr, s, src, i, r)
                        val g = runCell(true, fr, s, src, i, r)
                        undetectedEnergy += e.undetected
                        undetectedGoertzel += g.undetected
                        if (e.synced != g.synced) syncMismatch++
                        cells++
                        okE += e.successes; okG += g.successes
                        syncE += e.synced; syncG += g.synced
                        errE += e.bitErrors; errG += g.bitErrors
                        when {
                            g.successes > e.successes -> better++
                            g.successes < e.successes -> worse++
                            else -> same++
                        }
                        val saturated = e.successes == g.successes && (e.successes == 0 || e.successes == trials) &&
                            e.bitErrors == g.bitErrors
                        if (!saturated) {
                            transitionCells++
                            tOkE += e.successes; tOkG += g.successes
                            tSync += minOf(e.synced, g.synced)
                            tErrE += e.bitErrors; tErrG += g.bitErrors
                        }
                        sb.appendLine(
                            "  r=%4.2fm  SNR=%6.1fdB | energy %d/%d/%d BER=%s | goertzel %d/%d/%d BER=%s | dOk=%+d%s".format(
                                r, g.receivedSnrDb,
                                e.successes, e.synced, trials, fmtBer(e.berSynced),
                                g.successes, g.synced, trials, fmtBer(g.berSynced),
                                g.successes - e.successes,
                                if (e.synced != g.synced) "  (SYNC DIFFERS)" else ""
                            )
                        )
                    }
                    sb.appendLine()
                }
            }
        }

        val totalTrials = cells * trials
        val bits = SeismicFrame.PAYLOAD_BITS
        sb.appendLine("=== Totals over $cells cells x $trials trials = $totalTrials trials per variant ===")
        sb.appendLine("exact packets: energy $okE, goertzel $okG (delta ${okG - okE})")
        sb.appendLine("synced trials: energy $syncE, goertzel $syncG")
        sb.appendLine("payload bit errors over synced trials: energy $errE of ${syncE * bits}, goertzel $errG of ${syncG * bits}")
        sb.appendLine("cells where goertzel has more exact packets: $better, fewer: $worse, equal: $same")
        sb.appendLine("cells with synchronisation counts that differ between variants: $syncMismatch")
        sb.appendLine()
        sb.appendLine("=== Transition cells only (cells not saturated identically at 0/$trials or $trials/$trials with equal bit errors): $transitionCells ===")
        sb.appendLine("exact packets: energy $tOkE, goertzel $tOkG of ${transitionCells * trials} trials per variant")
        sb.appendLine("payload bit errors (same synced trials counted per variant): energy $tErrE, goertzel $tErrG")
        sb.appendLine()
        sb.appendLine("Undetected errors (accepted packet different from the one sent): energy $undetectedEnergy, goertzel $undetectedGoertzel")

        File("goertzel-vs-energy-result.txt").writeText(sb.toString())
        println(sb)

        assertEquals("energy variant: a false accepted packet is unacceptable", 0, undetectedEnergy)
        assertEquals("goertzel variant: a false accepted packet is unacceptable", 0, undetectedGoertzel)
    }

    /**
     * Finer study on the same pipeline. The 5-trial sweep above only samples the SNR axis at the
     * distances of the sweep, so it cannot place the success threshold of each variant in dB. Here
     * the contact SNR (r = 0) is set directly, in 1 dB steps, by scaling the accelerometer noise
     * density (SNR is proportional to 1 / noise^2), with [SCAN_SEEDS] seeds per point. For each
     * variant it reports the exact-packet rate and the SNR at which that rate first reaches 50 % and
     * 90 % (linear interpolation between grid points). The difference of those SNRs is the measured
     * gain of the bank in the simulator, to compare with the ideal-bound figure of §10.3.
     */
    @Test
    fun snrScanPlacesTheSuccessThresholdOfEachVariant() {
        val sb = StringBuilder()
        sb.appendLine("Success rate vs contact SNR (r = 0), $SCAN_SEEDS seeds per point, same channel recording for both variants.")
        sb.appendLine("SNR is set by scaling the noise density; 'ok' = exact packet; 'sync' = frame found (same in both variants);")
        sb.appendLine("BER = payload bit errors / 40 over the synced trials. SIMULATION of a channel model with unmeasured coefficients.")
        sb.appendLine()
        var undetected = 0
        val summary = StringBuilder()
        var pooledOkE = 0; var pooledOkG = 0; var pooledSync = 0; var pooledErrE = 0; var pooledErrG = 0
        var pooledTrials = 0
        var onlyGoertzel = 0; var onlyEnergy = 0   // paired outcomes on the same recording

        for (fr in listOf(150.0, 175.0, 235.0)) {
            // One surface only. A first run with wood 19 mm and slab 10 cm gave bit-identical rows for every
            // f_r (same seeds, noise scaled to the same contact SNR), so they were one experiment counted twice.
            for (s in listOf(surfaces[0])) {
                val base = sim.simulate(
                    triage, 0.0, s.thicknessM, s.plate, lraForceN = 1.0, noiseDensityUgPerRtHz = 150.0,
                    lraResonanceHz = fr, seed = 1L
                )
                val snr0 = base.contactSnrDb
                sb.appendLine("f_r=${fr.toInt()}Hz ${s.label}: contact SNR at 1.0 N and 150 ug/rtHz = ${"%.1f".format(snr0)} dB")
                val grid = (SCAN_MIN_DB..SCAN_MAX_DB).toList()
                val rateE = DoubleArray(grid.size)
                val rateG = DoubleArray(grid.size)
                for ((gi, target) in grid.withIndex()) {
                    val noise = 150.0 * Math.pow(10.0, (snr0 - target) / 20.0)
                    var okE = 0; var okG = 0; var sync = 0; var errE = 0; var errG = 0
                    for (t in 0 until SCAN_SEEDS) {
                        val seed = 100_000L + gi * 1000L + t
                        val e = sim.simulate(
                            triage, 0.0, s.thicknessM, s.plate, lraForceN = 1.0, noiseDensityUgPerRtHz = noise,
                            lraResonanceHz = fr, seed = seed, useGoertzel = false
                        )
                        val g = sim.simulate(
                            triage, 0.0, s.thicknessM, s.plate, lraForceN = 1.0, noiseDensityUgPerRtHz = noise,
                            lraResonanceHz = fr, seed = seed, useGoertzel = true
                        )
                        if (e.success) okE++
                        if (g.success) okG++
                        if (g.success && !e.success) onlyGoertzel++
                        if (e.success && !g.success) onlyEnergy++
                        if (e.undetectedError) undetected++
                        if (g.undetectedError) undetected++
                        if (e.barkerDetected) {
                            sync++
                            errE += (e.bitErrorRate * SeismicFrame.PAYLOAD_BITS).roundToInt()
                        }
                        if (g.barkerDetected) {
                            errG += (g.bitErrorRate * SeismicFrame.PAYLOAD_BITS).roundToInt()
                        }
                    }
                    rateE[gi] = okE.toDouble() / SCAN_SEEDS
                    rateG[gi] = okG.toDouble() / SCAN_SEEDS
                    pooledOkE += okE; pooledOkG += okG; pooledSync += sync
                    pooledErrE += errE; pooledErrG += errG; pooledTrials += SCAN_SEEDS
                    sb.appendLine(
                        "  SNR=%+4d dB | sync %3d/%d | energy ok %3d BER-errors %3d | goertzel ok %3d BER-errors %3d".format(
                            target, sync, SCAN_SEEDS, okE, errE, okG, errG
                        )
                    )
                }
                val line = "f_r=%dHz %-9s  SNR for 50%% exact packets: energy %s, goertzel %s | for 90%%: energy %s, goertzel %s".format(
                    fr.toInt(), s.label,
                    fmtCrossing(grid, rateE, 0.5), fmtCrossing(grid, rateG, 0.5),
                    fmtCrossing(grid, rateE, 0.9), fmtCrossing(grid, rateG, 0.9)
                )
                sb.appendLine(line); sb.appendLine()
                summary.appendLine(line)
            }
        }
        sb.appendLine("=== Thresholds (contact SNR per sample, dB; first crossing, linear interpolation on a 1 dB grid) ===")
        sb.append(summary)
        sb.appendLine()
        sb.appendLine("Pooled over all points: $pooledTrials trials per variant; exact packets energy $pooledOkE, goertzel $pooledOkG; synced $pooledSync;")
        sb.appendLine("paired on the same recording: only goertzel decodes $onlyGoertzel, only energy decodes $onlyEnergy")
        sb.appendLine("payload bit errors over synced trials: energy $pooledErrE, goertzel $pooledErrG (of ${pooledSync * SeismicFrame.PAYLOAD_BITS} bits)")
        sb.appendLine("Undetected errors (both variants, all trials): $undetected")
        File("goertzel-vs-energy-snr-scan-result.txt").writeText(sb.toString())
        println(sb)
        assertEquals("a false accepted packet is unacceptable", 0, undetected)
    }

    /** SNR (dB) where [rate] first reaches [level], interpolated between grid points; text for the report. */
    private fun fmtCrossing(grid: List<Int>, rate: DoubleArray, level: Double): String {
        if (rate[0] >= level) return "<%d".format(grid.first())
        for (i in 1 until grid.size) {
            if (rate[i] >= level) {
                val x = grid[i - 1] + (level - rate[i - 1]) / (rate[i] - rate[i - 1]) * (grid[i] - grid[i - 1])
                return "%.1f".format(x)
            }
        }
        return ">%d".format(grid.last())
    }

    /** Goertzel front-end, clean channel (same setup as PipelineSweepTest.cleanChannelDecodesExactly). */
    @Test
    fun goertzelVariantDecodesACleanChannelExactly() {
        val r = sim.simulate(
            triage, horizontalDistanceMeters = 0.0, slabThicknessMeters = 0.10,
            noiseDensityUgPerRtHz = 1.0, seed = 1L, useGoertzel = true
        )
        assertTrue("barker", r.barkerDetected)
        assertTrue("crc", r.crcValid)
        assertTrue("exact", r.success)
        assertEquals(TriagePriority.RED, r.decodedTriage!!.priority)
        assertEquals(0.0, r.bitErrorRate, 0.0)
    }

    /** Ten minutes of pure noise through the Goertzel variant: no packet accepted. */
    @Test
    fun goertzelVariantNeverAcceptsAPacketFromNoise() {
        val rx = OokFrameReceiver(useGoertzel = true)
        val rng = Random(99)   // same seed and signal as PipelineSweepTest.noiseOnlyNeverProducesAPacket
        val dtNs = 5_000_000L
        var accepted = 0
        var syncs = 0
        for (i in 0 until 200 * 600) {
            val frames = rx.push(i * dtNs, rng.gauss(), rng.gauss(), 9.81 + rng.gauss())
            syncs += frames.size
            accepted += frames.count { it.data != null }
        }
        File("goertzel-noise-only-result.txt")
            .writeText("10 min of noise, goertzel variant: false syncs=$syncs, accepted packets=$accepted\n")
        assertEquals(0, accepted)
    }

    /** The bank is the documented one: 5, 10, ..., 95 Hz. */
    @Test
    fun bankIsFiveToNinetyFiveHertzInFiveHertzSteps() {
        assertEquals(19, OokFrameReceiver.GOERTZEL_BANK_HZ.size)
        assertEquals(5, OokFrameReceiver.GOERTZEL_BANK_HZ.first())
        assertEquals(95, OokFrameReceiver.GOERTZEL_BANK_HZ.last())
        assertTrue(OokFrameReceiver.GOERTZEL_BANK_HZ.zipWithNext().all { (a, b) -> b - a == 5 })
        assertEquals(200.0, OokFrameReceiver.GOERTZEL_FS_HZ, 0.0)
    }

    private companion object {
        const val SCAN_SEEDS = 100
        const val SCAN_MIN_DB = -12
        const val SCAN_MAX_DB = 12
    }

    private fun Random.gauss(): Double {
        val u1 = nextDouble().coerceAtLeast(1e-12)
        val u2 = nextDouble()
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u1)) * kotlin.math.cos(2.0 * Math.PI * u2)
    }
}
