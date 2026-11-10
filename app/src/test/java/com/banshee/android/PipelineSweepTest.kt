package com.banshee.android

import com.banshee.android.core.acoustic.SeismicFrame
import com.banshee.android.core.seismic.FrameDecode
import com.banshee.android.core.seismic.OokFrameReceiver
import com.banshee.android.core.seismic.PipelineSimulator
import com.banshee.android.core.seismic.SeismicChannelSimulator
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * Verificacion en JVM del pipeline OOK completo (trama -> canal -> receptor).
 * El receptor es el mismo OokFrameReceiver que corre en el telefono.
 *
 * El SNR en la fuente y la resonancia del LRA son PARAMETROS barridos, no
 * datos medidos: el resultado se lee como "si la fuente tiene X dB, se llega
 * a Y m". Los valores reales salen de la prueba fisica.
 */
class PipelineSweepTest {

    private val triage = TriageResult(
        priority = TriagePriority.RED,
        conscious = true, breathing = true, chestPain = true,
        canMove = false, othersNearby = true,
        timestamp = 1700000000000L
    )

    private val sim = PipelineSimulator()
    private val trials = 5

    /** Canal limpio: el pipeline debe recuperar el paquete exacto. */
    @Test
    fun cleanChannelDecodesExactly() {
        val r = sim.simulate(triage, rubbleDepthMeters = 1.0, sourceSnrDb = 40.0, seed = 1L)
        assertTrue("barker", r.barkerDetected)
        assertTrue("crc", r.crcValid)
        assertTrue("exacto", r.success)
        assertEquals(TriagePriority.RED, r.decodedTriage!!.priority)
        assertEquals(0.0, r.bitErrorRate, 0.0)
    }

    /** Solo ruido durante 10 minutos: cero paquetes aceptados. */
    @Test
    fun noiseOnlyNeverProducesAPacket() {
        val rx = OokFrameReceiver()
        val rng = Random(99)
        val dtNs = 5_000_000L
        var accepted = 0
        var syncs = 0
        for (i in 0 until 200 * 600) {
            val frames = rx.push(i * dtNs, rng.nextGaussian(), rng.nextGaussian(), 9.81 + rng.nextGaussian())
            syncs += frames.size
            accepted += frames.count { it.data != null }
        }
        File("noise-only-result.txt").writeText("10 min de ruido: sincronias falsas=$syncs, paquetes aceptados=$accepted\n")
        assertEquals(0, accepted)
    }

    @Test
    fun ookSweep() {
        val sb = StringBuilder()
        var undetected = 0
        sb.appendLine("Trama: Barker-13 + 24 bits + CRC-16 = ${SeismicFrame.TOTAL_SLOTS} slots de ${SeismicFrame.SLOT_MS} ms")
        sb.appendLine("Exito = paquete EXACTO con CRC valido, en $trials intentos por punto")
        sb.appendLine()

        for (fr in listOf(150.0, 175.0, 200.0, 235.0)) {
            for (src in listOf(-6.0, 0.0, 10.0, 20.0)) {
                for (mesh in listOf(false, true)) {
                    val line = StringBuilder()
                    var maxDepth = 0
                    for (depth in 1..15) {
                        var ok = 0
                        for (t in 0 until trials) {
                            val r = sim.simulate(
                                triage, rubbleDepthMeters = depth.toDouble(), hasRebarMesh = mesh,
                                sourceSnrDb = src, lraResonanceHz = fr, seed = depth * 1000L + t
                            )
                            if (r.success) ok++
                            if (r.undetectedError) undetected++
                        }
                        line.append(ok)
                        if (ok == trials && depth == maxDepth + 1) maxDepth = depth
                    }
                    sb.appendLine(
                        "f_r=${fr.toInt()}Hz fuente=${src.toInt()}dB malla=${if (mesh) "si" else "no"}  " +
                            "exitos/m [1..15]=$line  profundidad 100%=${maxDepth}m"
                    )
                }
            }
            sb.appendLine()
        }
        sb.appendLine("Errores no detectados (paquete aceptado pero distinto): $undetected")
        File("sweep-result.txt").writeText(sb.toString())
        println(sb)
        assertEquals("Un paquete falso aceptado es inaceptable", 0, undetected)
    }

    @Test
    fun crcRejectsAnySingleBitError() {
        val packet = SeismicFrame.buildPacket(triage.toBytes())
        for (bit in 0 until packet.size * 8) {
            val corrupted = packet.copyOf()
            corrupted[bit / 8] = (corrupted[bit / 8].toInt() xor (0x80 ushr (bit % 8))).toByte()
            assertNull("bit $bit", SeismicFrame.checkPacket(corrupted))
        }
    }

    /**
     * D7: si una mitad de un bit Manchester no tiene muestras (hueco del sensor),
     * el bit queda borrado. Con 1 a 3 borrados el CRC-16 (distancia 4) deja un
     * solo candidato valido: la trama se recupera con el dato ORIGINAL, sin
     * adivinar. Los bits borrados mezclan ceros y unos.
     */
    @Test
    fun payloadSampleGapIsNeverGuessed() {
        val data = triage.toBytes()
        val bits = SeismicFrame.payloadBits(data)
        val erased = listOf(bits.indexOfFirst { it == 0 }, bits.indexOfFirst { it == 1 })
        val frames = receiveWithGaps(data, erased)
        assertTrue("la trama debe sincronizar", frames.isNotEmpty())
        assertTrue("2 bits borrados se recuperan con el dato original",
            frames.any { it.data?.contentEquals(data) == true })
        assertTrue("nunca un dato distinto", frames.none { it.data != null && !it.data!!.contentEquals(data) })
    }

    /** D7: 3 borrados todavia se recuperan con el dato original. */
    @Test
    fun threeErasedBitsDecodeOriginal() {
        val data = triage.toBytes()
        val frames = receiveWithGaps(data, listOf(3, 17, 30))
        assertTrue("la trama debe sincronizar", frames.isNotEmpty())
        assertTrue(frames.any { it.data?.contentEquals(data) == true })
        assertTrue(frames.none { it.data != null && !it.data!!.contentEquals(data) })
    }

    /** D7: con 4 borrados dos paquetes validos podrian caber; la trama se rechaza. */
    @Test
    fun fourErasedBitsAreRejected() {
        val data = triage.toBytes()
        val frames = receiveWithGaps(data, listOf(3, 17, 30, 38))
        assertTrue("la trama debe sincronizar", frames.isNotEmpty())
        assertTrue("4 bits borrados no pueden aceptarse", frames.none { it.data != null })
    }

    /**
     * Propaga la trama por un canal limpio y quita las muestras de la primera
     * mitad de cada bit en [erasedBits]: slot completo +-50 ms (los bordes son
     * guardas o silencio, la segunda mitad conserva su ventana de decision).
     */
    private fun receiveWithGaps(data: ByteArray, erasedBits: List<Int>): List<FrameDecode> {
        val rec = SeismicChannelSimulator(rubbleDepthMeters = 1.0, sourceSnrDb = 40.0, seed = 1L)
            .propagate(SeismicFrame.symbols(data))
        val slotNs = SeismicFrame.SLOT_MS * 1_000_000L
        val gaps = erasedBits.map { bit ->
            val slotStart = rec.frameStartNs + (SeismicFrame.PREAMBLE.size + 2 * bit) * slotNs
            (slotStart - 50_000_000L) until (slotStart + slotNs + 50_000_000L)
        }
        val rx = OokFrameReceiver()
        val frames = mutableListOf<FrameDecode>()
        for (i in rec.timestampsNs.indices) {
            val ts = rec.timestampsNs[i]
            if (gaps.any { ts in it }) continue
            frames += rx.push(ts, rec.ax[i], rec.ay[i], rec.az[i])
        }
        return frames
    }

    private fun Random.nextGaussian(): Double {
        val u1 = nextDouble().coerceAtLeast(1e-12)
        val u2 = nextDouble()
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u1)) * kotlin.math.cos(2.0 * Math.PI * u2)
    }
}
