package com.banshee.android.core.triage

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.speech.tts.TextToSpeech
import com.banshee.android.core.seismic.StaLtaDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Motor de triaje interactivo para víctimas bajo escombros.
 *
 * DISEÑO DE INTERFAZ:
 * En oscuridad absoluta y con posibles heridas, una UI táctil es inaccesible.
 * BANSHEE usa síntesis de voz + detección de golpes físicos:
 *
 *   TTS: "¿Puedes escucharme? Golpea el teléfono UNA vez para SÍ, DOS para NO"
 *   Detector: acelerómetro detecta impactos mecánicos (picos de aceleración)
 *   1 golpe → SÍ   2 golpes → NO
 *
 * Este enfoque supera la barrera del idioma y de discapacidad temporal,
 * y no requiere visión, precisión táctil ni conectividad.
 *
 * ÁRBOL DE DECISIONES DE TRIAJE (adaptado del protocolo START simplificado):
 *   Q1: ¿Puedes escucharme?                 → Si NO: modo silencioso
 *   Q2: ¿Puedes respirar sin dificultad?    → Estado respiratorio
 *   Q3: ¿Sientes dolor severo en el pecho?  → Posible trauma torácico
 *   Q4: ¿Puedes mover alguna extremidad?    → Movilidad
 *   Q5: ¿Estás solo o hay alguien contigo?  → Más víctimas cercanas
 *
 * Resultado → TriageResult (3 bits de prioridad + flags de estado)
 */
@Singleton
class TriageEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : SensorEventListener {

    // Estado del triaje
    private val _triageState = MutableStateFlow<TriageState>(TriageState.Idle)
    val triageState: StateFlow<TriageState> = _triageState

    // Pregunta que se está formulando en este instante (null entre preguntas o al completar).
    // Permite que la UI refleje el avance real del árbol de triaje.
    private val _currentQuestion = MutableStateFlow<TriageQuestion?>(null)
    val currentQuestion: StateFlow<TriageQuestion?> = _currentQuestion

    // TTS Engine
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    // Acelerómetro para detección de golpes
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    // Detector STA/LTA recursivo — reemplaza el umbral fijo en g por una
    // detección de contraste adaptativa al ruido de fondo (método sismológico).
    private val staLta = StaLtaDetector(
        sampleRateHz = 200.0,
        staWindowSec = 0.15,
        ltaWindowSec = 3.0,
        triggerRatio = 4.0,
        detriggerRatio = 1.5
    )

    // Estado del detector de golpes
    private var awaitingResponse = false
    private var tapCount = 0
    private var lastTapTime = 0L
    private var onResponseCallback: ((Boolean) -> Unit)? = null

    // Resultado de triaje acumulado
    private val triageAnswers = mutableMapOf<TriageQuestion, Boolean>()

    // Scope para el avance guionizado del modo demo (delays realistas sin bloquear).
    private val scriptedScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /**
     * Inicializa el motor TTS. Debe llamarse antes de iniciar el triaje.
     * Intenta español primero, luego el idioma del sistema.
     */
    fun initializeTts(onReady: () -> Unit) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                // Intentar español (mayor penetración en Latinoamérica)
                val result = tts?.setLanguage(Locale("es", "MX"))
                ttsReady = result != TextToSpeech.LANG_NOT_SUPPORTED &&
                           result != TextToSpeech.LANG_MISSING_DATA

                if (!ttsReady) {
                    tts?.setLanguage(Locale.getDefault())
                    ttsReady = true
                }

                tts?.setSpeechRate(0.85f) // Más lento — condiciones de estrés
                tts?.setPitch(1.0f)

                Timber.i("TriageEngine: TTS listo — idioma: ${tts?.language}")
                onReady()
            } else {
                Timber.e("TriageEngine: TTS inicialización falló")
            }
        }
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
    }

    /**
     * Inicia la secuencia de triaje completa.
     * Reproduce el mensaje de orientación inicial y luego recorre el árbol de preguntas.
     */
    fun startTriageSequence(onComplete: (TriageResult) -> Unit) {
        _triageState.value = TriageState.Active

        // Mensaje de orientación inicial
        speak(
            "BANSHEE activado. Sistema de rescate sísmico. " +
            "Golpea el teléfono UNA vez para decir SÍ. " +
            "Golpea DOS veces para decir NO. " +
            "Comenzando evaluación."
        ) {
            askQuestion(TriageQuestion.CONSCIOUS, onComplete)
        }
    }

    private fun askQuestion(question: TriageQuestion, onComplete: (TriageResult) -> Unit) {
        _currentQuestion.value = question
        speak(question.prompt) {
            awaitTapResponse(timeoutMs = TAP_TIMEOUT_MS) { answered ->
                triageAnswers[question] = answered

                val nextQuestion = getNextQuestion(question, answered)
                if (nextQuestion != null) {
                    askQuestion(nextQuestion, onComplete)
                } else {
                    // Árbol completado — empaquetar resultado
                    _currentQuestion.value = null
                    val result = buildTriageResult()
                    _triageState.value = TriageState.Completed(result)
                    announceResult(result)
                    onComplete(result)
                }
            }
        }
    }

    /**
     * Variante guionizada del triaje para el modo demo.
     *
     * Recorre EXACTAMENTE el mismo árbol de decisiones ([getNextQuestion]) y
     * reutiliza [buildTriageResult]/[announceResult], pero en lugar de esperar
     * golpes físicos en el acelerómetro consume respuestas predefinidas del
     * [script] con tiempos realistas (locución de la pregunta + pausa antes de
     * aplicar cada respuesta). No registra el acelerómetro: es una demostración
     * controlada, no una evaluación real. El árbol, las frecuencias y el
     * detector de golpes permanecen intactos.
     *
     * @param script respuestas en orden de visita del árbol (true = SÍ, false = NO)
     * @param onComplete callback con el [TriageResult] final
     */
    fun startScriptedTriage(script: List<Boolean>, onComplete: (TriageResult) -> Unit) {
        _triageState.value = TriageState.Active
        triageAnswers.clear()

        scriptedScope.launch {
            speak(
                "BANSHEE activado. Modo demostración. " +
                "Reproduciendo evaluación guionizada."
            ) {}
            delay(SCRIPTED_INTRO_DELAY_MS)
            runScriptedQuestion(TriageQuestion.CONSCIOUS, script, 0, onComplete)
        }
    }

    /**
     * Aplica una respuesta del guion a la pregunta actual y avanza por el mismo
     * árbol que el flujo real. Habla la pregunta, espera un tiempo realista y
     * luego registra la respuesta guionizada.
     */
    private fun runScriptedQuestion(
        question: TriageQuestion,
        script: List<Boolean>,
        index: Int,
        onComplete: (TriageResult) -> Unit
    ) {
        _currentQuestion.value = question
        speak(question.prompt) {}

        scriptedScope.launch {
            // Pausa realista entre la locución de la pregunta y la respuesta.
            delay(SCRIPTED_ANSWER_DELAY_MS)

            val answered = script.getOrElse(index) { false }
            triageAnswers[question] = answered
            Timber.i("TriageEngine: respuesta guionizada=${if (answered) "SÍ" else "NO"} (pregunta ${question.name})")

            val nextQuestion = getNextQuestion(question, answered)
            if (nextQuestion != null) {
                runScriptedQuestion(nextQuestion, script, index + 1, onComplete)
            } else {
                _currentQuestion.value = null
                val result = buildTriageResult()
                _triageState.value = TriageState.Completed(result)
                announceResult(result)
                onComplete(result)
            }
        }
    }

    /**
     * Espera la respuesta del usuario via golpes físicos.
     * Timeout: si no hay respuesta, asume NO (peor caso de seguridad).
     */
    private fun awaitTapResponse(timeoutMs: Long, callback: (Boolean) -> Unit) {
        tapCount = 0
        awaitingResponse = true
        onResponseCallback = null
        staLta.reset()  // Recalibrar el ruido de fondo al iniciar cada pregunta

        // Timeout: si no hay respuesta → asume NO
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (awaitingResponse) {
                awaitingResponse = false
                Timber.d("TriageEngine: timeout — asumiendo NO")
                callback(false)
            }
        }, timeoutMs)

        onResponseCallback = { response ->
            awaitingResponse = false
            callback(response)
        }
    }

    /**
     * Detecta golpes físicos en el acelerómetro mediante STA/LTA recursivo.
     *
     * En lugar de un umbral fijo en g (frágil ante ruido y golpes débiles), el
     * detector STA/LTA dispara por el CONTRASTE de energía instantánea frente al
     * ruido de fondo adaptativo — el mismo método de los sismógrafos de red.
     * Esto permite captar el golpe de una víctima exhausta y rechazar vibración
     * ambiental continua (un camión pasando) que un umbral fijo confundiría.
     *
     * Un golpe (flanco de disparo STA/LTA) = SÍ; dos golpes en la ventana = NO.
     */
    override fun onSensorChanged(event: SensorEvent) {
        if (!awaitingResponse) return
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]
        val magnitude = sqrt(ax * ax + ay * ay + az * az.toDouble())
        // Remover la gravedad para alimentar al STA/LTA con la componente dinámica
        val dynamic = abs(magnitude - SensorManager.GRAVITY_EARTH)

        val sample = staLta.process(dynamic)

        // Solo el flanco de disparo cuenta como un golpe nuevo (histéresis interna)
        if (sample.eventTriggered) {
            val now = System.currentTimeMillis()
            if (now - lastTapTime > TAP_DEBOUNCE_MS) {
                tapCount++
                lastTapTime = now
                Timber.d("TriageEngine: golpe detectado #$tapCount (STA/LTA ratio=${"%.1f".format(sample.ratio)})")

                // Esperar la ventana de doble golpe para decidir SÍ/NO
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    if (awaitingResponse) {
                        val isYes = tapCount == 1
                        Timber.i("TriageEngine: respuesta=${if (isYes) "SÍ" else "NO"} ($tapCount golpes)")
                        onResponseCallback?.invoke(isYes)
                        tapCount = 0
                    }
                }, DOUBLE_TAP_WINDOW_MS)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    private fun getNextQuestion(current: TriageQuestion, answer: Boolean): TriageQuestion? =
        when (current) {
            TriageQuestion.CONSCIOUS -> if (answer) TriageQuestion.BREATHING else null
            TriageQuestion.BREATHING -> TriageQuestion.CHEST_PAIN
            TriageQuestion.CHEST_PAIN -> TriageQuestion.CAN_MOVE
            TriageQuestion.CAN_MOVE -> TriageQuestion.OTHERS_NEARBY
            TriageQuestion.OTHERS_NEARBY -> null
        }

    private fun buildTriageResult(): TriageResult {
        val conscious   = triageAnswers[TriageQuestion.CONSCIOUS] ?: false
        val breathing   = triageAnswers[TriageQuestion.BREATHING] ?: false
        val chestPain   = triageAnswers[TriageQuestion.CHEST_PAIN] ?: false
        val canMove     = triageAnswers[TriageQuestion.CAN_MOVE] ?: false
        val othersNearby = triageAnswers[TriageQuestion.OTHERS_NEARBY] ?: false

        val priority = when {
            !conscious                    -> TriagePriority.BLACK    // Sin respuesta
            !breathing                    -> TriagePriority.RED      // Dificultad respiratoria
            chestPain                     -> TriagePriority.RED      // Trauma torácico posible
            !canMove                      -> TriagePriority.YELLOW   // Inmovilizado
            else                          -> TriagePriority.GREEN    // Caminante
        }

        return TriageResult(
            priority = priority,
            conscious = conscious,
            breathing = breathing,
            chestPain = chestPain,
            canMove = canMove,
            othersNearby = othersNearby,
            timestamp = System.currentTimeMillis()
        )
    }

    private fun announceResult(result: TriageResult) {
        val message = when (result.priority) {
            TriagePriority.GREEN  -> "Evaluación completada. Prioridad verde. Ayuda en camino. Mantente tranquilo."
            TriagePriority.YELLOW -> "Evaluación completada. Prioridad amarilla. No te muevas. Ayuda en camino."
            TriagePriority.RED    -> "Evaluación completada. Prioridad roja. Rescatistas alertados. Mantén la calma."
            TriagePriority.BLACK  -> "BANSHEE activo. Transmitiendo ubicación."
        }
        speak(message) {}
    }

    private fun speak(text: String, onDone: () -> Unit) {
        if (!ttsReady || tts == null) {
            Timber.w("TTS no disponible")
            onDone()
            return
        }

        val utteranceId = "banshee_${System.currentTimeMillis()}"
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { if (id == utteranceId) onDone() }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { onDone() }
        })

        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun shutdown() {
        scriptedScope.coroutineContext.cancelChildren()
        _currentQuestion.value = null
        tts?.stop()
        tts?.shutdown()
        sensorManager.unregisterListener(this)
    }

    companion object {
        const val TAP_THRESHOLD_G      = 3.5   // g — umbral para contar golpe (ajustable en campo)
        const val TAP_DEBOUNCE_MS      = 150L  // Evitar rebotes del mismo golpe
        const val DOUBLE_TAP_WINDOW_MS = 800L  // Ventana para detectar segundo golpe
        const val TAP_TIMEOUT_MS       = 10_000L // 10s timeout por pregunta

        // Modo demo guionizado: pausas realistas para que la demostración
        // sea legible sin depender de golpes físicos.
        const val SCRIPTED_INTRO_DELAY_MS  = 1_500L // Tras la locución de apertura
        const val SCRIPTED_ANSWER_DELAY_MS = 3_000L // Entre pregunta y respuesta
    }
}

// ─────────────────────────────────────────────────────────
// Modelos de datos
// ─────────────────────────────────────────────────────────

enum class TriageQuestion(val prompt: String) {
    CONSCIOUS(
        "¿Puedes escucharme? Golpea UNA vez para SÍ, DOS veces para NO."
    ),
    BREATHING(
        "¿Puedes respirar sin mucha dificultad? UNA vez SÍ, DOS veces NO."
    ),
    CHEST_PAIN(
        "¿Sientes dolor fuerte en el pecho? UNA vez SÍ, DOS veces NO."
    ),
    CAN_MOVE(
        "¿Puedes mover algún brazo o pierna? UNA vez SÍ, DOS veces NO."
    ),
    OTHERS_NEARBY(
        "¿Hay alguien más contigo? UNA vez SÍ, DOS veces NO."
    )
}

enum class TriagePriority(val code: Int, val label: String) {
    GREEN(0, "VERDE — Caminante"),
    YELLOW(1, "AMARILLO — Diferido"),
    RED(2, "ROJO — Inmediato"),
    BLACK(3, "NEGRO — Sin respuesta")
}

data class TriageResult(
    val priority: TriagePriority,
    val conscious: Boolean,
    val breathing: Boolean,
    val chestPain: Boolean,
    val canMove: Boolean,
    val othersNearby: Boolean,
    val timestamp: Long
) {
    /**
     * Serializa el resultado en un paquete de 3 bytes para transmisión LRA.
     * Formato: [byte0: flags de estado] [byte1: prioridad + timestamp_hi] [byte2: timestamp_lo]
     */
    fun toBytes(): ByteArray {
        val flags = ((if (conscious) 1 else 0) shl 4) or
                    ((if (breathing) 1 else 0) shl 3) or
                    ((if (chestPain) 1 else 0) shl 2) or
                    ((if (canMove) 1 else 0) shl 1) or
                    (if (othersNearby) 1 else 0)

        val priorityByte = priority.code and 0x03
        val tsCompressed = ((timestamp / 1000) and 0xFFFF).toInt()

        return byteArrayOf(
            flags.toByte(),
            ((priorityByte shl 6) or (tsCompressed ushr 8)).toByte(),
            (tsCompressed and 0xFF).toByte()
        )
    }
}

sealed class TriageState {
    object Idle : TriageState()
    object Active : TriageState()
    data class Completed(val result: TriageResult) : TriageState()
}
