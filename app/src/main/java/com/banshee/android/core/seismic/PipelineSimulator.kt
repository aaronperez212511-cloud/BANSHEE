package com.banshee.android.core.seismic

import com.banshee.android.core.acoustic.SeismicFrame
import com.banshee.android.core.triage.DecodedPacket
import com.banshee.android.core.triage.TriageDecoder
import com.banshee.android.core.triage.TriageResult
import kotlin.math.abs

/**
 * Simulador del pipeline DSP completo de BANSHEE, extremo a extremo.
 *
 *   [TriageResult] -> SeismicFrame (Barker-13 + datos + CRC-16, OOK)
 *                 -> SeismicChannelSimulator (LRA a su resonancia, aliasing,
 *                    placa: dispersion geometrica y perdida por material,
 *                    multitrayecto, ruido absoluto)
 *                 -> OokFrameReceiver (EL MISMO codigo que corre en el telefono)
 *                 -> [TriageResult decodificado, solo si el CRC es valido]
 *
 * Exito = el rescatista recibe EXACTAMENTE el paquete enviado. Un paquete
 * aceptado pero distinto se reporta como error no detectado: es el peor caso
 * en logica de vida y debe ser cero.
 */
class PipelineSimulator {

    fun simulate(
        triage: TriageResult,
        horizontalDistanceMeters: Double = 0.0,
        slabThicknessMeters: Double = 0.15,
        plate: PlateMaterial = PlateMaterial.CONCRETE,
        crackLossDb: Double = 0.0,
        lraForceN: Double = SeismicChannelSimulator.DEFAULT_LRA_FORCE_N,
        perpendicularForceFraction: Double = 1.0,
        noiseDensityUgPerRtHz: Double = SeismicChannelSimulator.DEFAULT_NOISE_DENSITY_UG,
        lraResonanceHz: Double = SeismicChannelSimulator.DEFAULT_LRA_RESONANCE_HZ,
        seed: Long = 42L,
        /** Experimental Goertzel-bank front-end of [OokFrameReceiver]; false = default energy detector. */
        useGoertzel: Boolean = false
    ): PipelineReport {
        val data = triage.toBytes()
        val symbols = SeismicFrame.symbols(data)
        val txBits = SeismicFrame.payloadBits(data)

        val channel = SeismicChannelSimulator(
            horizontalDistanceMeters = horizontalDistanceMeters,
            slabThicknessMeters = slabThicknessMeters,
            plate = plate,
            crackLossDb = crackLossDb,
            lraForceN = lraForceN,
            perpendicularForceFraction = perpendicularForceFraction,
            noiseDensityUgPerRtHz = noiseDensityUgPerRtHz,
            lraResonanceHz = lraResonanceHz,
            seed = seed
        )
        val rec = channel.propagate(symbols)

        val receiver = OokFrameReceiver(useGoertzel = useGoertzel)
        val frames = mutableListOf<FrameDecode>()
        for (i in rec.timestampsNs.indices) {
            frames += receiver.push(rec.timestampsNs[i], rec.ax[i], rec.ay[i], rec.az[i])
        }

        // Sincronia correcta = trama alineada a menos de medio slot del inicio real
        val halfSlotNs = SeismicFrame.SLOT_MS * 1_000_000L / 2
        val aligned = frames.firstOrNull { abs(it.startTimestampNs - rec.frameStartNs) <= halfSlotNs }
        val accepted = frames.firstOrNull { it.data != null }
        val acceptedData = accepted?.data

        val success = acceptedData != null && acceptedData.contentEquals(data)
        val ber = aligned?.let { f ->
            txBits.indices.count { f.payloadBits[it] != txBits[it] }.toDouble() / txBits.size
        } ?: 1.0

        return PipelineReport(
            originalTriage = triage,
            decodedTriage = acceptedData?.let { (TriageDecoder.decode(it) as? DecodedPacket.Triage)?.result },
            barkerDetected = aligned != null,
            crcValid = acceptedData != null,
            success = success,
            undetectedError = acceptedData != null && !success,
            attenuationDb = rec.attenuationDb,
            snrDb = rec.receivedSnrDb,
            contactSnrDb = channel.contactSnrDb,
            lraForceN = lraForceN,
            noiseDensityUgPerRtHz = noiseDensityUgPerRtHz,
            lraResonanceHz = lraResonanceHz,
            horizontalDistanceMeters = horizontalDistanceMeters,
            slabThicknessMeters = slabThicknessMeters,
            plateName = plate.name,
            bitErrorRate = ber
        )
    }

    /** Barrido de distancia horizontal en la losa, con todo lo demas fijo. */
    fun sweepDistance(
        triage: TriageResult,
        distancesMeters: List<Double>,
        slabThicknessMeters: Double = 0.15,
        plate: PlateMaterial = PlateMaterial.CONCRETE,
        lraForceN: Double = SeismicChannelSimulator.DEFAULT_LRA_FORCE_N,
        noiseDensityUgPerRtHz: Double = SeismicChannelSimulator.DEFAULT_NOISE_DENSITY_UG,
        lraResonanceHz: Double = SeismicChannelSimulator.DEFAULT_LRA_RESONANCE_HZ
    ): List<PipelineReport> = distancesMeters.mapIndexed { i, r ->
        simulate(
            triage = triage,
            horizontalDistanceMeters = r,
            slabThicknessMeters = slabThicknessMeters,
            plate = plate,
            lraForceN = lraForceN,
            noiseDensityUgPerRtHz = noiseDensityUgPerRtHz,
            lraResonanceHz = lraResonanceHz,
            seed = (i + 1).toLong() * 7
        )
    }
}

/**
 * Reporte de una simulacion del pipeline.
 *
 * @property snrDb           SNR por muestra que llega al receptor (contacto - atenuacion)
 * @property contactSnrDb    SNR por muestra en r = 0, calculado de fuerza, losa y ruido
 * @property horizontalDistanceMeters Distancia sobre la losa entre LRA y receptor (m)
 * @property slabThicknessMeters      Grosor de la losa o tabla (m)
 * @property crcValid        El receptor acepto una trama (CRC-16 correcto)
 * @property undetectedError Se acepto una trama distinta a la enviada (debe ser false)
 */
data class PipelineReport(
    val originalTriage: TriageResult,
    val decodedTriage: TriageResult?,
    val barkerDetected: Boolean,
    val crcValid: Boolean,
    val success: Boolean,
    val undetectedError: Boolean,
    val attenuationDb: Double,
    val snrDb: Double,
    val contactSnrDb: Double,
    val lraForceN: Double,
    val noiseDensityUgPerRtHz: Double,
    val lraResonanceHz: Double,
    val horizontalDistanceMeters: Double,
    val slabThicknessMeters: Double,
    val plateName: String,
    val bitErrorRate: Double
)
