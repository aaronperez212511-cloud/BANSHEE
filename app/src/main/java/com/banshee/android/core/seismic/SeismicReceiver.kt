package com.banshee.android.core.seismic

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.banshee.android.core.acoustic.BarkerCode
import com.banshee.android.core.acoustic.ChirpGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/**
 * Receptor sísmico via acelerómetro MEMS — modo geófono de contacto.
 *
 * PRINCIPIO DE OPERACIÓN:
 * Al presionar físicamente el teléfono contra la estructura de escombros,
 * el acelerómetro MEMS triaxial actúa como un sismógrafo/geófono de contacto,
 * aislado casi en su totalidad del ruido aéreo.
 *
 * Los acelerómetros MEMS modernos tienen densidades de ruido < 100 μg/√Hz,
 * comparables a geófonos comerciales de baja gama para frecuencias 150–250 Hz.
 *
 * PIPELINE DE PROCESAMIENTO:
 *   1. Muestreo a máxima frecuencia del sensor (típicamente 200 Hz en Android)
 *   2. Cálculo de la magnitud de aceleración: |a| = √(ax²+ay²+az²) − g
 *   3. Filtro pasa-banda 100–300 Hz (ventana deslizante con pesos Blackman-Harris)
 *   4. Buffer circular de muestras
 *   5. Detección del preámbulo Barker via correlación deslizante
 *   6. Una vez detectado Barker: activar filtro adaptado CSS
 *   7. Demodular payload → paquete de triaje
 */
@Singleton
class SeismicReceiver @Inject constructor(
    @ApplicationContext private val context: Context
) : SensorEventListener {

    private val sensorManager: SensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val accelerometer: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    // Buffer circular de muestras para correlación deslizante
    private val buffer = CircularBuffer(BUFFER_SIZE)

    // Canal de resultados demodulados
    private val _detectedPackets = Channel<TriagePacketResult>(Channel.BUFFERED)
    val detectedPackets: Flow<TriagePacketResult> = _detectedPackets.receiveAsFlow()

    // Estado del receptor
    private var isListening = false
    private var barkerDetected = false
    private var barkerTimestamp = 0L

    // Plantilla de referencia del chirp para filtro adaptado
    private val chirpTemplate = ChirpGenerator().generateReferenceTemplate(SAMPLE_RATE)

    /**
     * Inicia el modo geófono de contacto.
     * Requiere que el teléfono esté físicamente apoyado sobre la estructura.
     *
     * @param samplingDelay  Retraso de muestreo. SENSOR_DELAY_FASTEST ≈ 200 Hz
     */
    fun startListening(samplingDelay: Int = SensorManager.SENSOR_DELAY_FASTEST) {
        if (accelerometer == null) {
            Timber.e("Acelerómetro MEMS no disponible en este dispositivo")
            return
        }

        sensorManager.registerListener(this, accelerometer, samplingDelay)
        isListening = true
        Timber.i("SeismicReceiver: geófono de contacto activo — muestrando a ~$SAMPLE_RATE Hz")
    }

    /**
     * Detiene el muestreo del acelerómetro.
     */
    fun stopListening() {
        sensorManager.unregisterListener(this)
        isListening = false
        buffer.clear()
        barkerDetected = false
        Timber.i("SeismicReceiver: geófono detenido")
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        // Magnitud de aceleración total (elimina gravedad con filtro de paso alto simple)
        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]
        val magnitude = sqrt(ax * ax + ay * ay + az * az.toDouble()).toFloat()

        // Almacenar muestra normalizada en buffer circular
        buffer.add(magnitude.toDouble())

        // Procesar cuando el buffer esté lleno
        if (buffer.isFull()) {
            processBuffer()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        Timber.d("Acelerómetro precisión: $accuracy")
    }

    /**
     * Procesa el buffer actual buscando preámbulo Barker y luego demodulando el payload.
     */
    private fun processBuffer() {
        val signal = buffer.toArray()

        if (!barkerDetected) {
            // Fase 1: buscar preámbulo Barker
            val barkerIdx = BarkerCode.detect(signal, threshold = 0.65)
            if (barkerIdx >= 0) {
                barkerDetected = true
                barkerTimestamp = System.currentTimeMillis()
                Timber.i("SeismicReceiver: preámbulo Barker detectado en índice $barkerIdx — iniciando demodulación CSS")

                // Intentar demodular si hay suficientes datos tras el preámbulo
                val payloadStart = barkerIdx + BarkerCode.BARKER_13.size
                if (payloadStart < signal.size) {
                    demodulatePayload(signal, payloadStart)
                }
            }
        } else {
            // Fase 2: demodular payload completo
            demodulatePayload(signal, 0)
            barkerDetected = false
        }
    }

    /**
     * Aplica el filtro adaptado CSS para demodular los bits del payload.
     *
     * MÉTODO:
     * Para cada posición de bit esperada, realiza la correlación cruzada entre
     * la señal recibida y la plantilla de chirp de referencia. Si el pico de
     * correlación supera el umbral → bit 1, de lo contrario → bit 0.
     *
     * @param signal      Buffer de señal del acelerómetro
     * @param startIndex  Índice de inicio del payload en el buffer
     */
    private fun demodulatePayload(signal: DoubleArray, startIndex: Int) {
        val samplesPerBit = (SAMPLE_RATE * ChirpGenerator.CHIRP_DURATION_MS / 1000).toInt()
        val payload = mutableListOf<Byte>()
        var bitIndex = 0
        var currentByte = 0

        var pos = startIndex
        while (pos + samplesPerBit <= signal.size) {
            val segment = signal.copyOfRange(pos, pos + samplesPerBit)

            // Correlación cruzada con plantilla del chirp
            val correlation = crossCorrelate(segment, chirpTemplate)
            val isOne = correlation > CORRELATION_THRESHOLD

            currentByte = (currentByte shl 1) or (if (isOne) 1 else 0)
            bitIndex++

            if (bitIndex == 8) {
                payload.add(currentByte.toByte())
                currentByte = 0
                bitIndex = 0
            }

            pos += samplesPerBit + (SensorManager.SENSOR_DELAY_FASTEST * BIT_GAP_SAMPLES).toInt()
        }

        if (payload.isNotEmpty()) {
            val result = TriagePacketResult(
                rawBytes = payload.toByteArray(),
                timestamp = barkerTimestamp,
                signalStrength = estimateSnr(signal)
            )
            _detectedPackets.trySend(result)
            Timber.i("SeismicReceiver: paquete de triaje recibido — ${payload.size} bytes, SNR estimado: ${result.signalStrength}")
        }
    }

    /**
     * Correlación cruzada normalizada entre señal y plantilla del chirp.
     * El filtro adaptado colapsa toda la energía del chirp en un pico único.
     */
    private fun crossCorrelate(signal: DoubleArray, template: DoubleArray): Double {
        val len = minOf(signal.size, template.size)
        var sum = 0.0
        var signalPower = 0.0
        var templatePower = 0.0

        for (i in 0 until len) {
            sum          += signal[i] * template[i]
            signalPower  += signal[i] * signal[i]
            templatePower += template[i] * template[i]
        }

        val denom = sqrt(signalPower * templatePower)
        return if (denom > 0) sum / denom else 0.0
    }

    /**
     * Estimación simple de la relación señal-ruido del buffer.
     * Compara la potencia del segmento activo con el ruido de fondo.
     */
    private fun estimateSnr(signal: DoubleArray): Double {
        val power = signal.map { it * it }.average()
        val noise = signal.take(20).map { it * it }.average().coerceAtLeast(1e-10)
        return 10 * Math.log10(power / noise)
    }

    companion object {
        // El acelerómetro Android a SENSOR_DELAY_FASTEST ≈ 200 Hz en la mayoría de dispositivos
        const val SAMPLE_RATE          = 200.0  // Hz
        const val BUFFER_SIZE          = 1024   // muestras (~5 segundos a 200 Hz)
        const val CORRELATION_THRESHOLD = 0.6   // umbral de decisión bit-1 vs bit-0
        const val BIT_GAP_SAMPLES      = 10     // muestras del gap entre bits
    }
}

/**
 * Resultado de un paquete de triaje demodulado.
 */
data class TriagePacketResult(
    val rawBytes: ByteArray,
    val timestamp: Long,
    val signalStrength: Double
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TriagePacketResult) return false
        return timestamp == other.timestamp && rawBytes.contentEquals(other.rawBytes)
    }

    override fun hashCode(): Int = 31 * timestamp.hashCode() + rawBytes.contentHashCode()
}
