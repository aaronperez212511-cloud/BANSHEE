package com.banshee.android.core.seismic

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.log10

/**
 * Receptor sismico via acelerometro MEMS — modo geofono de contacto.
 *
 * Al apoyar el telefono contra la estructura, el acelerometro triaxial capta
 * la vibracion del LRA de la victima transmitida por el concreto.
 *
 * El acelerometro llega a ~200 Hz (NOTE 60: minDelay 5000 us). Su limite de
 * Nyquist es 100 Hz, por debajo de la resonancia del LRA (150-250 Hz): la
 * senal llega aliasada. Por eso la demodulacion es por ENERGIA (OOK), que no
 * depende de la frecuencia a la que caiga el alias. Toda la logica DSP vive en
 * [OokFrameReceiver], el mismo codigo que valida PipelineSimulator.
 *
 * Solo se emiten tramas con CRC-16 valido. Una trama con CRC invalido se
 * registra y se descarta: el rescatista nunca ve un triaje no verificado.
 */
@Singleton
class SeismicReceiver @Inject constructor(
    @ApplicationContext private val context: Context
) : SensorEventListener {

    private val sensorManager: SensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val accelerometer: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val frameReceiver = OokFrameReceiver(onBinEnergy = ::onBinEnergy)

    private val _detectedPackets = Channel<TriagePacketResult>(Channel.BUFFERED)
    val detectedPackets: Flow<TriagePacketResult> = _detectedPackets.receiveAsFlow()

    // ── Nivel en vivo (medido, no simulado) ──
    // Energia de cada bin de 25 ms en dB sobre el piso de ruido. El piso es el
    // percentil FLOOR_PERCENTILE de los ultimos FLOOR_BINS bins (10 s). No se usa
    // el minimo: el acelerometro cuantiza (repite valores) y deja bins con
    // energia casi cero, lo que hundia el piso y llenaba la barra sin senal
    // (visto en el NOTE 60, 9 nov 2026). Con OOK siempre hay silencios, asi que
    // un percentil bajo es el ruido real del sensor y del entorno.
    private val floorWindow = ArrayDeque<Double>()
    private val rawHistory = ArrayDeque<Double>()
    private var binsSinceEmit = 0
    private var emitsSinceLog = 0
    private val _liveLevelDb = MutableStateFlow<List<Float>>(emptyList())

    /** Ultimos HISTORY_BINS niveles en dB sobre el piso (mas reciente al final). */
    val liveLevelDb: StateFlow<List<Float>> = _liveLevelDb.asStateFlow()

    private val _isListening = MutableStateFlow(false)

    /**
     * true mientras el acelerometro esta registrado. Es la unica fuente de verdad de la
     * escucha: la pantalla del rescatista y el servicio de primer plano la leen de aqui,
     * asi ninguno afirma que escucha cuando el sensor no arranco o ya se detuvo.
     */
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    /**
     * Inicia el modo geofono de contacto.
     *
     * Un segundo inicio con la escucha activa no hace nada: reiniciarla tiraria la trama
     * que se esta recibiendo (93 slots, 23.25 s) por un doble toque.
     *
     * @param samplingDelayUs  Periodo de muestreo en microsegundos (5000 us = 200 Hz).
     *                         Se evita SENSOR_DELAY_FASTEST (0 us) porque desde API 31
     *                         dispara SecurityException sin HIGH_SAMPLING_RATE_SENSORS.
     */
    fun startListening(samplingDelayUs: Int = SAMPLING_PERIOD_US) {
        if (accelerometer == null) {
            Timber.e("Acelerometro MEMS no disponible en este dispositivo")
            return
        }
        if (_isListening.value) return
        frameReceiver.reset()
        resetLiveLevel()
        if (!sensorManager.registerListener(this, accelerometer, samplingDelayUs)) {
            Timber.e("SeismicReceiver: el sistema rechazo registrar el acelerometro")
            return
        }
        _isListening.value = true
        // Datos que reporta el propio sensor (no se suponen): sirven para fijar el paso de
        // cuantizacion y la tasa maxima de cada telefono.
        Timber.i(
            "SeismicReceiver: geofono activo, periodo ${samplingDelayUs} us; sensor ${accelerometer.name} " +
                "(${accelerometer.vendor}): minDelay ${accelerometer.minDelay} us, " +
                "resolucion ${accelerometer.resolution} m/s2, rango ${accelerometer.maximumRange} m/s2"
        )
    }

    fun stopListening() {
        sensorManager.unregisterListener(this)
        val wasListening = _isListening.value
        _isListening.value = false
        frameReceiver.reset()
        resetLiveLevel()
        if (wasListening) Timber.i("SeismicReceiver: geofono detenido")
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val frames = frameReceiver.push(
            event.timestamp,
            event.values[0].toDouble(),
            event.values[1].toDouble(),
            event.values[2].toDouble()
        )
        for (frame in frames) {
            val data = frame.data
            if (data == null) {
                Timber.w("SeismicReceiver: trama sincronizada (r=%.2f) con CRC invalido, descartada".format(frame.syncCorrelation))
                // Evidencia: bits leidos, energia por slot sobre el umbral y pesos por eje
                Timber.w("SeismicReceiver: payloadRx=${frame.payloadBits.joinToString("")}")
                Timber.w("SeismicReceiver: slotDb=" + frame.slotDbOverThreshold.joinToString(",") { "%.0f".format(it) })
                Timber.w("SeismicReceiver: pesosXYZ=" + frame.axisWeights.joinToString(",") { "%.2e".format(it) })
                continue
            }
            val result = TriagePacketResult(
                rawBytes = data,
                timestamp = System.currentTimeMillis(),
                signalStrength = frame.snrDb
            )
            _detectedPackets.trySend(result)
            Timber.i("SeismicReceiver: trama valida (CRC ok), r=%.2f, SNR=%.1f dB".format(frame.syncCorrelation, frame.snrDb))
        }
    }

    private fun onBinEnergy(energy: Double) {
        if (energy.isNaN() || energy <= 0.0) return
        floorWindow.addLast(energy)
        if (floorWindow.size > FLOOR_BINS) floorWindow.removeFirst()
        rawHistory.addLast(energy)
        if (rawHistory.size > HISTORY_BINS) rawHistory.removeFirst()
        if (++binsSinceEmit >= EMIT_EVERY_BINS) {
            binsSinceEmit = 0
            val sorted = floorWindow.sorted()
            val floor = sorted[((sorted.size - 1) * FLOOR_PERCENTILE).toInt()]
            // Se recalcula toda la historia con el piso actual: la escala es coherente
            val levels = rawHistory.map { e ->
                (10 * log10(e / floor)).toFloat().coerceAtLeast(0f)
            }
            _liveLevelDb.value = levels
            // Evidencia en Logcat cada ~2 s: piso de ruido y pico reciente
            if (++emitsSinceLog >= LOG_EVERY_EMITS) {
                emitsSinceLog = 0
                Timber.d("SeismicReceiver: piso=%.3e pico4s=%.1f dB".format(floor, levels.maxOrNull() ?: 0f))
            }
        }
    }

    private fun resetLiveLevel() {
        floorWindow.clear()
        rawHistory.clear()
        binsSinceEmit = 0
        _liveLevelDb.value = emptyList()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        Timber.d("Acelerometro precision: $accuracy")
    }

    companion object {
        const val SAMPLING_PERIOD_US = 5000   // 200 Hz
        const val SAMPLE_RATE = 200.0         // Hz (nominal; el receptor usa timestamps reales)
        const val HISTORY_BINS = 160          // 4 s de historia en pantalla (bins de 25 ms)
        private const val FLOOR_BINS = 400    // 10 s para estimar el piso de ruido
        private const val FLOOR_PERCENTILE = 0.2
        private const val LOG_EVERY_EMITS = 40  // 40 x 50 ms = 2 s
        private const val EMIT_EVERY_BINS = 2 // refresco de UI a 20 Hz
    }
}

/**
 * Paquete de triaje recibido con CRC valido.
 *
 * @property rawBytes        Los 3 bytes de datos (CRC ya verificado y retirado)
 * @property signalStrength  SNR estimado en dB con los niveles del preambulo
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
