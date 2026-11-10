package com.banshee.android

import com.banshee.android.core.acoustic.SeismicFrame
import com.banshee.android.core.seismic.FrameDecode
import com.banshee.android.core.seismic.OokFrameReceiver
import com.banshee.android.core.seismic.PipelineSimulator
import com.banshee.android.core.seismic.PlateMaterial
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
 * El barrido usa valores con fuente (fuerza del LRA en N, ruido en µg/√Hz,
 * material de la placa) y separa el GROSOR de la losa (cambia la rigidez) de la
 * DISTANCIA HORIZONTAL sobre ella (dispersion geometrica + material). Sigue siendo
 * un modelo: la prueba fisica con 2 telefonos manda.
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

    private class Surface(val label: String, val plate: PlateMaterial, val thicknessM: Double, val meshOptions: List<Boolean>)
    private class Source(val label: String, val forceN: Double, val noiseUg: Double)

    // Grosor de la madera: escenario (tabla comercial de 3/4" = 19 mm), sin fuente:
    // poner el grosor de la tabla real de la prueba. Losas: 10/15/20 cm.
    private val surfaces = listOf(
        Surface("madera 19mm", PlateMaterial.WOOD, 0.019, listOf(false)),
        Surface("losa 10cm", PlateMaterial.CONCRETE, 0.10, listOf(false, true)),
        Surface("losa 15cm", PlateMaterial.CONCRETE, 0.15, listOf(false, true)),
        Surface("losa 20cm", PlateMaterial.CONCRETE, 0.20, listOf(false, true))
    )

    // Tipico: 1.0 N (Boreas, extremo bajo) y 150 µg/√Hz (ST LIS3DSH).
    // Mejor: 1.7 N (Boreas, extremo alto) y 60 µg/√Hz (ST LSM6DSV, gama alta).
    private val sources = listOf(
        Source("tipico(1.0N,150ug)", 1.0, 150.0),
        Source("mejor(1.7N,60ug)", 1.7, 60.0)
    )

    private val distances = listOf(0.0, 0.25, 0.5, 1.0, 2.0, 4.0, 8.0)

    /**
     * La fisica del canal reproduce los numeros calculados a mano en
     * investigacion-vibracion.md §2-§3 (concreto 15 cm, 175 Hz).
     */
    @Test
    fun channelPhysicsMatchesHandCalculation() {
        val c = PlateMaterial.CONCRETE
        val k = SeismicChannelSimulator.bendingWavenumber(c, 0.15, 175.0)
        assertEquals("k_B (rad/m)", 2.76, k, 0.01)
        assertEquals("Y_inf (m/(N*s))", 2.40e-6, SeismicChannelSimulator.pointMobility(c, 0.15), 0.01e-6)

        val ch = SeismicChannelSimulator(horizontalDistanceMeters = 0.0, slabThicknessMeters = 0.15)
        assertEquals("a0 por 1 N (m/s^2)", 2.64e-3, ch.sourceAccelerationMs2, 0.01e-3)
        assertEquals("SNR en contacto, 1 N y 150 ug/rtHz", -17.9, ch.contactSnrDb, 0.1)
        assertEquals("sin perdida en r = 0", 0.0, ch.attenuationDb, 0.0)

        // Dispersion geometrica: -6.4 dB a 1 m, -3 dB por cada duplicacion
        assertEquals(6.36, SeismicChannelSimulator.geometricLossDb(k, 1.0), 0.02)
        assertEquals(3.01, SeismicChannelSimulator.geometricLossDb(k, 4.0) -
            SeismicChannelSimulator.geometricLossDb(k, 2.0), 0.01)

        // Perdida por material: 0.01-0.12 dB/m con eta = 0.002-0.02
        for ((eta, dbPerM) in listOf(0.002 to 0.012, 0.02 to 0.12)) {
            val one = SeismicChannelSimulator(horizontalDistanceMeters = 1.0, plate = c.copy(lossFactor = eta))
            assertEquals("eta=$eta", dbPerM, one.attenuationDb - SeismicChannelSimulator.geometricLossDb(k, 1.0), 0.002)
        }

        // La malla no suma perdida
        assertEquals(ch.attenuationDb, SeismicChannelSimulator(hasRebarMesh = true).attenuationDb, 0.0)
    }

    /** Canal limpio: el pipeline debe recuperar el paquete exacto. */
    @Test
    fun cleanChannelDecodesExactly() {
        // Ruido de 1 µg/√Hz: no es un sensor real, solo valida el pipeline (~+32 dB)
        val r = sim.simulate(
            triage, horizontalDistanceMeters = 0.0, slabThicknessMeters = 0.10,
            noiseDensityUgPerRtHz = 1.0, seed = 1L
        )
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

        sb.appendLine("Distancia horizontal r sobre la placa (m): $distances. r = 0: un telefono justo encima del otro")
        sb.appendLine("Fuerza 100 % perpendicular (cota superior, sin fuente). Malla = 0 dB (https://d-nb.info/1286979579/34)")
        sb.appendLine()

        for (fr in listOf(150.0, 175.0, 200.0, 235.0)) {
            for (s in surfaces) {
                for (mesh in s.meshOptions) {
                    for (src in sources) {
                        val line = StringBuilder()
                        var reach: Double? = null
                        var contactSnr = Double.NaN
                        for ((i, r) in distances.withIndex()) {
                            var ok = 0
                            for (t in 0 until trials) {
                                val rep = sim.simulate(
                                    triage, horizontalDistanceMeters = r,
                                    slabThicknessMeters = s.thicknessM, plate = s.plate, hasRebarMesh = mesh,
                                    lraForceN = src.forceN, noiseDensityUgPerRtHz = src.noiseUg,
                                    lraResonanceHz = fr, seed = i * 1000L + t
                                )
                                contactSnr = rep.contactSnrDb
                                if (rep.success) ok++
                                if (rep.undetectedError) undetected++
                            }
                            line.append(ok)
                            // Alcance = ultima distancia de la racha con 100 % de exito desde r = 0
                            if (ok == trials && (i == 0 || reach == distances[i - 1])) reach = r
                        }
                        sb.appendLine(
                            "f_r=${fr.toInt()}Hz ${s.label} malla=${if (mesh) "si" else "no"} ${src.label} " +
                                "SNR(r=0)=${"%.1f".format(contactSnr)}dB exitos=$line alcance 100%=" +
                                (reach?.let { "${it}m" } ?: "ninguno")
                        )
                    }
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
     * Canal limpio = mismo que cleanChannelDecodesExactly: r = 0, losa 10 cm y
     * ruido de 1 µg/√Hz (no es un sensor real; solo aisla el efecto del hueco).
     */
    private fun receiveWithGaps(data: ByteArray, erasedBits: List<Int>): List<FrameDecode> {
        val rec = SeismicChannelSimulator(
            horizontalDistanceMeters = 0.0, slabThicknessMeters = 0.10,
            noiseDensityUgPerRtHz = 1.0, seed = 1L
        ).propagate(SeismicFrame.symbols(data))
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
