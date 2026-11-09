package com.banshee.android.core.triage

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import androidx.annotation.StringRes
import com.banshee.android.R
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

    // Vibrador para confirmación háptica inmediata de cada golpe detectado.
    // En oscuridad absoluta, la víctima necesita saber que su golpe fue registrado.
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    // Estado del detector de golpes
    private var awaitingResponse = false
    private var isSpeaking = false        // true mientras el TTS reproduce voz

    // Ficha de la PREGUNTA en curso. Cada espera de golpes la incrementa y
    // todos los temporizadores (asentamiento, timeout, ventana de decision)
    // solo actuan si su ficha sigue vigente. Sin esto, el timeout de 10 s de
    // una pregunta ya respondida disparaba durante la siguiente y la volvia a
    // preguntar: el triaje regresaba de la 3ra a la 2da en bucle (9 nov 2026).
    private var questionToken = 0
    private var decisionToken = 0
    private var diagSamples = 0L  // DIAGNÓSTICO TEMPORAL
    private var tapCount = 0
    private var lastTapTime = 0L
    private var eventCounted = false  // el evento STA/LTA actual ya conto su golpe
    // Hasta este instante (ms) el acelerometro mide la vibracion de confirmacion
    // del propio telefono, no a la victima: esas muestras no entran al detector.
    private var feedbackUntilMs = 0L

    // Pasa-altos de 1 polo por eje para el detector de golpes
    private var hpLastTs = Long.MIN_VALUE
    private val hpPrevIn = DoubleArray(3)
    private val hpPrevOut = DoubleArray(3)
    private val hpRc = 1.0 / (2.0 * Math.PI * TAP_HIGH_PASS_HZ)
    private var onResponseCallback: ((Boolean) -> Unit)? = null
    // Se llama cuando los golpes no forman una respuesta valida (0 o 3+):
    // la pregunta se repite, nunca se adivina SÍ o NO.
    private var onRepeatCallback: (() -> Unit)? = null

    // Resultado de triaje acumulado
    private val triageAnswers = mutableMapOf<TriageQuestion, Boolean>()

    // Scope para el avance guionizado del modo demo (delays realistas sin bloquear).
    private val scriptedScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /**
     * Inicializa el motor TTS. Debe llamarse antes de iniciar el triaje.
     * Usa el idioma del dispositivo (i18n) con fallback a inglés si no hay voz.
     */
    fun initializeTts(onReady: () -> Unit) {
        // Llamarlo de nuevo no duplica: se libera el TTS anterior y el listener
        // del acelerometro se registra una sola vez.
        tts?.shutdown()
        ttsReady = false
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                // Seguir el idioma del dispositivo; si no hay voz instalada para
                // ese locale, caer a inglés (fallback universal de Android).
                val result = tts?.setLanguage(Locale.getDefault())
                if (result == TextToSpeech.LANG_NOT_SUPPORTED ||
                    result == TextToSpeech.LANG_MISSING_DATA) {
                    tts?.setLanguage(Locale.ENGLISH)
                }
                ttsReady = true

                tts?.setSpeechRate(0.85f) // Más lento — condiciones de estrés
                tts?.setPitch(1.0f)

                Timber.i("TriageEngine: TTS listo — idioma: ${tts?.language}")
                onReady()
            } else {
                Timber.e("TriageEngine: TTS inicialización falló")
            }
        }
        // 200 Hz explícitos (5000 µs) — el STA/LTA está calibrado para 200 Hz;
        // una tasa menor rompe la calibración del warmup y deja ciego el detector.
        sensorManager.unregisterListener(this)
        sensorManager.registerListener(this, accelerometer, 5000)
    }

    /**
     * Inicia la secuencia de triaje completa.
     * Reproduce el mensaje de orientación inicial y luego recorre el árbol de preguntas.
     */
    fun startTriageSequence(onComplete: (TriageResult) -> Unit) {
        cancelPreviousFlow()
        triageAnswers.clear()
        awaitingResponse = false
        tapCount = 0
        _triageState.value = TriageState.Active

        // Mensaje de orientación inicial
        speak(context.getString(R.string.triage_intro)) {
            askQuestion(TriageQuestion.CONSCIOUS, onComplete)
        }
    }

    /**
     * Un flujo nuevo anula el anterior: cancela el demo guionizado en curso e
     * invalida sus temporizadores (asentamiento, timeout, ventana de decision),
     * que solo actuan si su ficha sigue vigente. Sin esto, dos flujos podian
     * correr entrelazados si el servicio se activaba dos veces.
     */
    private fun cancelPreviousFlow() {
        scriptedScope.coroutineContext.cancelChildren()
        questionToken++
        decisionToken++
        onResponseCallback = null
        onRepeatCallback = null
    }

    private fun askQuestion(question: TriageQuestion, onComplete: (TriageResult) -> Unit) {
        _currentQuestion.value = question
        speak(context.getString(question.promptRes)) {
            awaitTapResponse(
                timeoutMs = TAP_TIMEOUT_MS,
                onTimeout = {
                    // Nunca asumir: repetir la misma pregunta hasta obtener golpes reales
                    askQuestion(question, onComplete)
                }
            ) { answered ->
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
        cancelPreviousFlow()
        _triageState.value = TriageState.Active
        triageAnswers.clear()
        awaitingResponse = false
        tapCount = 0

        scriptedScope.launch {
            speak(context.getString(R.string.triage_intro_demo)) {}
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
        speak(context.getString(question.promptRes)) {}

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
     *
     * REGLA DE SEGURIDAD DE VIDA: el timeout NUNCA inventa una respuesta.
     * Si expira el tiempo sin golpes detectados, se invoca [onTimeout] para
     * que el llamador REPITA la pregunta. Asumir "NO" sin evidencia reportaría
     * a una víctima inconsciente como respondida y desperdiciaría tiempo de
     * rescate de quienes sí pueden ser salvados.
     */
    private fun awaitTapResponse(timeoutMs: Long, onTimeout: () -> Unit, callback: (Boolean) -> Unit) {
        tapCount = 0
        eventCounted = false
        awaitingResponse = false
        onResponseCallback = null
        onRepeatCallback = onTimeout
        staLta.reset()  // Recalibrar el ruido de fondo al iniciar cada pregunta
        hpLastTs = Long.MIN_VALUE  // el pasa-altos arranca limpio
        val token = ++questionToken  // temporizadores de ESTA pregunta solamente

        // Margen de asentamiento tras la locución: la vibración residual del
        // altavoz en el chasis decae antes de abrir la ventana de escucha.
        mainHandler.postDelayed({
            if (token == questionToken) awaitingResponse = true
        }, SPEECH_SETTLE_MS)

        // Timeout sin golpes → repetir la pregunta (jamás asumir una respuesta).
        // Si hay golpes contados esperando la ventana de decision, no es un
        // timeout: la decision llegara en DOUBLE_TAP_WINDOW_MS.
        mainHandler.postDelayed({
            if (token == questionToken && awaitingResponse && tapCount == 0) {
                awaitingResponse = false
                questionToken++  // invalida cualquier temporizador restante
                Timber.d("TriageEngine: timeout sin golpes — repitiendo pregunta")
                onTimeout()
            }
        }, timeoutMs + SPEECH_SETTLE_MS)

        onResponseCallback = { response ->
            awaitingResponse = false
            questionToken++  // la pregunta quedo respondida: sus temporizadores mueren
            callback(response)
        }
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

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
        if (!awaitingResponse || isSpeaking) return  // jamás escuchar mientras el TTS habla
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        // Componente dinamica con pasa-altos por eje (TAP_HIGH_PASS_HZ). Antes se
        // usaba |a| - 9.81: el error de calibracion del sensor cambia |a| en
        // reposo segun la orientacion (NOTE 60: ~1.07 m/s^2 de sobra) y el
        // movimiento lento de la mano entraba completo. Eso inflaba la LTA y
        // ahogaba los golpes (ratio ~1). El pasa-altos quita gravedad, offset y
        // movimiento lento; el golpe, que es un impulso, pasa entero.
        val ts = event.timestamp
        if (hpLastTs == Long.MIN_VALUE || ts <= hpLastTs) {
            for (i in 0..2) { hpPrevIn[i] = event.values[i].toDouble(); hpPrevOut[i] = 0.0 }
            hpLastTs = ts
            return
        }
        val dt = (ts - hpLastTs) / 1e9
        hpLastTs = ts
        val alpha = hpRc / (hpRc + dt)
        var sumSq = 0.0
        for (i in 0..2) {
            val x = event.values[i].toDouble()
            val y = alpha * (hpPrevOut[i] + x - hpPrevIn[i])
            hpPrevIn[i] = x; hpPrevOut[i] = y
            sumSq += y * y
        }
        val dynamic = sqrt(sumSq)

        // La vibracion de confirmacion sacude el mismo acelerometro: contarla
        // como golpe convertia un SÍ en NO. El pasa-altos ya se actualizo arriba
        // (su estado sigue al dia); el STA/LTA no recibe esas muestras.
        if (System.currentTimeMillis() < feedbackUntilMs) return

        val sample = staLta.process(dynamic)

        // DIAGNÓSTICO TEMPORAL: observar la señal real del acelerómetro en campo
        diagSamples++
        if (dynamic > 1.0) {
            Timber.w("DIAG tap-candidate: dynamic=${"%.2f".format(dynamic)} ratio=${"%.2f".format(sample.ratio)} sta=${"%.3f".format(sample.sta)} lta=${"%.3f".format(sample.lta)}")
        }
        if (diagSamples % 100 == 0L) {
            Timber.w("DIAG estado: dynamic=${"%.3f".format(dynamic)} sta=${"%.3f".format(sample.sta)} lta=${"%.3f".format(sample.lta)} ratio=${"%.2f".format(sample.ratio)} awaiting=$awaitingResponse")
        }

        // Un golpe = UN evento STA/LTA (desde el disparo hasta el des-disparo)
        // cuyo pico supera el piso absoluto TAP_MIN_DYNAMIC_G. Antes solo se
        // miraba la muestra del flanco: si el disparo caia en la subida (p.ej.
        // 1.8) y el pico llegaba 1-2 muestras despues (8-9), el golpe se perdia
        // (visto en el NOTE 60, 9 nov 2026). La vibracion del altavoz TTS, la
        // voz o el temblor de mano no alcanzan el piso.
        if (!sample.isInEvent) eventCounted = false
        if (sample.isInEvent && !eventCounted && dynamic >= TAP_MIN_DYNAMIC_G) {
            val now = System.currentTimeMillis()
            if (now - lastTapTime > TAP_DEBOUNCE_MS) {
                eventCounted = true
                tapCount++
                lastTapTime = now
                confirmTapFeedback()  // Confirmación háptica inmediata para la víctima
                Timber.d("TriageEngine: golpe detectado #$tapCount (STA/LTA ratio=${"%.1f".format(sample.ratio)})")

                // Decidir SÍ/NO DOUBLE_TAP_WINDOW_MS despues del ULTIMO golpe:
                // cada golpe nuevo reemplaza la decision pendiente.
                val token = questionToken
                val decision = ++decisionToken
                mainHandler.postDelayed({
                    if (awaitingResponse && token == questionToken && decision == decisionToken) {
                        val answer = decideTaps(tapCount)
                        Timber.i("TriageEngine: $tapCount golpes -> ${answer?.let { if (it) "SÍ" else "NO" } ?: "ambiguo, se repite"}")
                        tapCount = 0
                        if (answer == null) {
                            // 3+ golpes no son ni SÍ ni NO: repetir la pregunta
                            awaitingResponse = false
                            questionToken++  // invalida los temporizadores de esta espera
                            onRepeatCallback?.invoke()
                        } else {
                            onResponseCallback?.invoke(answer)
                        }
                    }
                }, DOUBLE_TAP_WINDOW_MS)
            }
        }
    }

    /**
     * Vibración corta de confirmación para que la víctima sepa, en oscuridad
     * absoluta, que su golpe fue registrado por el sistema.
     */
    private fun confirmTapFeedback() {
        if (vibrator.hasVibrator()) {
            // Ventana ciega del detector: la vibracion mas el decaimiento del LRA
            feedbackUntilMs = System.currentTimeMillis() + TAP_FEEDBACK_MS + FEEDBACK_SETTLE_MS
            vibrator.vibrate(
                VibrationEffect.createOneShot(TAP_FEEDBACK_MS, VibrationEffect.DEFAULT_AMPLITUDE)
            )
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
            TriagePriority.GREEN  -> context.getString(R.string.triage_announce_green)
            TriagePriority.YELLOW -> context.getString(R.string.triage_announce_yellow)
            TriagePriority.RED    -> context.getString(R.string.triage_announce_red)
            TriagePriority.BLACK  -> context.getString(R.string.triage_announce_black)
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
            override fun onDone(id: String?) {
                if (id == utteranceId) { isSpeaking = false; onDone() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { isSpeaking = false; onDone() }
        })

        isSpeaking = true  // bloquea el detector mientras el chasis vibra con la voz
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun shutdown() {
        // Invalida todos los temporizadores y vuelve a Idle. Antes el estado
        // quedaba en Active/Completed tras detener la baliza: la pantalla seguia
        // "activa", ignoraba el toque largo del demo y el boton solo mandaba STOP.
        cancelPreviousFlow()
        awaitingResponse = false
        tapCount = 0
        _triageState.value = TriageState.Idle
        _currentQuestion.value = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false  // speak() no debe usar un TTS ya liberado
        sensorManager.unregisterListener(this)
    }

    companion object {
        /**
         * Convierte el numero de golpes en respuesta. Solo 1 (SÍ) y 2 (NO) son
         * respuestas; cualquier otro conteo es ambiguo y devuelve null para que
         * la pregunta se repita. Antes 3+ golpes contaban como NO: era adivinar.
         */
        fun decideTaps(count: Int): Boolean? = when (count) {
            1 -> true
            2 -> false
            else -> null
        }

        const val TAP_THRESHOLD_G      = 3.5   // g — umbral para contar golpe (ajustable en campo)
        const val TAP_DEBOUNCE_MS      = 150L  // Evitar rebotes del mismo golpe
        const val DOUBLE_TAP_WINDOW_MS = 800L  // Ventana para detectar segundo golpe
        const val TAP_TIMEOUT_MS       = 10_000L // 10s sin golpes → repite la pregunta (nunca asume)
        const val TAP_FEEDBACK_MS      = 60L    // Vibración corta de confirmación por golpe
        const val FEEDBACK_SETTLE_MS   = 100L   // Decaimiento del LRA tras la confirmación
        const val TAP_MIN_DYNAMIC_G    = 2.0    // Piso absoluto del pico de un golpe, en m/s^2 (SensorEvent)
        // Quita gravedad, offset del sensor y movimiento de la mano. Un golpe es
        // un impulso de pocos ms (energia hasta ~100 Hz); levantar o girar el
        // telefono es < 10 Hz y tarda 100+ ms en subir (visto en el NOTE 60:
        // "golpes" que eran el telefono moviendose). 15 Hz separa ambos.
        const val TAP_HIGH_PASS_HZ     = 15.0
        const val SPEECH_SETTLE_MS     = 400L   // Asentamiento tras la locución TTS

        // Modo demo guionizado: pausas realistas para que la demostración
        // sea legible sin depender de golpes físicos.
        const val SCRIPTED_INTRO_DELAY_MS  = 1_500L // Tras la locución de apertura
        const val SCRIPTED_ANSWER_DELAY_MS = 3_000L // Entre pregunta y respuesta
    }
}

// ─────────────────────────────────────────────────────────
// Modelos de datos
// ─────────────────────────────────────────────────────────

enum class TriageQuestion(@StringRes val promptRes: Int) {
    CONSCIOUS(R.string.triage_q_conscious),
    BREATHING(R.string.triage_q_breathing),
    CHEST_PAIN(R.string.triage_q_chest_pain),
    CAN_MOVE(R.string.triage_q_can_move),
    OTHERS_NEARBY(R.string.triage_q_others_nearby)
}

enum class TriagePriority(val code: Int, @StringRes val labelRes: Int) {
    GREEN(0, R.string.priority_green_label),
    YELLOW(1, R.string.priority_yellow_label),
    RED(2, R.string.priority_red_label),
    BLACK(3, R.string.priority_black_label)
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
     * Formato: [byte0: flags de estado] [byte1: prioridad:2 + timestamp_hi:6] [byte2: timestamp_lo:8]
     *
     * El timestamp ocupa 14 bits (segundos modulo 16384, ventana de ~4.5 h).
     * Con 16 bits, los 2 bits altos del timestamp se mezclaban por OR con los
     * bits de prioridad: una victima RED podia decodificarse como BLACK.
     */
    fun toBytes(): ByteArray {
        val flags = ((if (conscious) 1 else 0) shl 4) or
                    ((if (breathing) 1 else 0) shl 3) or
                    ((if (chestPain) 1 else 0) shl 2) or
                    ((if (canMove) 1 else 0) shl 1) or
                    (if (othersNearby) 1 else 0)

        val priorityByte = priority.code and 0x03
        val tsCompressed = ((timestamp / 1000) and TIMESTAMP_MASK).toInt()

        return byteArrayOf(
            flags.toByte(),
            ((priorityByte shl 6) or (tsCompressed ushr 8)).toByte(),
            (tsCompressed and 0xFF).toByte()
        )
    }

    companion object {
        // 14 bits de timestamp: 6 en byte1 (debajo de la prioridad) + 8 en byte2
        const val TIMESTAMP_MASK = 0x3FFFL
    }
}

sealed class TriageState {
    object Idle : TriageState()
    object Active : TriageState()
    data class Completed(val result: TriageResult) : TriageState()
}
