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
 *   Q1: ¿Puedes escucharme?                 → 1 o 2 golpes = SÍ (quien golpea está consciente)
 *   Q2: ¿Puedes respirar sin dificultad?    → Estado respiratorio
 *   Q3: ¿Sientes dolor severo en el pecho?  → Posible trauma torácico
 *   Q4: ¿Puedes mover alguna extremidad?    → Movilidad
 *   Q5: ¿Estás solo o hay alguien contigo?  → Más víctimas cercanas
 *
 * Q1 no tiene NO (D3, decisión de Aaron): quien golpea dos veces para decir
 * "no te escucho" sí escuchó, así que está consciente. Las cinco preguntas se
 * hacen siempre, en orden, y ninguna viaja como `false` sin preguntarse.
 * Si una pregunta se queda sin golpes [NoResponsePacket.SILENT_ROUNDS] rondas
 * seguidas, se avisa al servicio para que transmita un aviso de silencio: "sin
 * respuesta" si fue Q1 (D1), "dejó de responder" si ya contestó Q1 (D1b).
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

    // Vibrador para confirmación háptica inmediata de cada golpe detectado.
    // En oscuridad absoluta, la víctima necesita saber que su golpe fue registrado.
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    // Detector de golpes (pasa-altos + STA/LTA + rearme), Kotlin puro.
    // El motor no vibra mientras se cuentan golpes: la confirmacion se da una
    // vez, ya decidida la respuesta y con la escucha cerrada.
    private val tapDetector = TapDetector()

    // Reloj monotono (uptimeMillis) en que la ultima vibracion de confirmacion
    // ya se apago. La escucha de la siguiente pregunta no abre antes.
    private var feedbackQuietAtMs = 0L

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
    private var onResponseCallback: ((Boolean) -> Unit)? = null
    // Se llama cuando los golpes no forman una respuesta valida (0 o 3+):
    // la pregunta se repite, nunca se adivina SÍ o NO.
    private var onRepeatCallback: (() -> Unit)? = null
    // Pregunta a la que pertenecen los golpes que se están contando: Q1 decide
    // distinto (1 o 2 golpes = SÍ) que el resto (1 = SÍ, 2 = NO).
    private var tapQuestion: TriageQuestion? = null

    // Rondas sin golpes de la pregunta en curso (D1/D1b) y a quién avisar
    // cuando cambia el aviso de silencio que hay que transmitir.
    private var noResponseWatch = NoResponseWatch()
    private var onSilenceChanged: ((SilenceAlert?) -> Unit)? = null

    /**
     * Reloj monótono (SystemClock.elapsedRealtime, ms) del último golpe
     * detectado, válido o ambiguo. 0 = ninguno. El servicio lo lee en cada
     * vuelta para los minutos de "dejó de responder" (D1b).
     */
    @Volatile var lastTapElapsedMs = 0L
        private set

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
     *
     * @param onSilenceChanged el aviso a transmitir cuando una pregunta lleva
     *        [NoResponsePacket.SILENT_ROUNDS] rondas seguidas sin golpes
     *        ([SilenceAlert.NoResponse] en Q1, [SilenceAlert.StoppedResponding]
     *        después); null cuando la víctima vuelve a responder (dejar de hacerlo).
     * @param onComplete resultado real al terminar las cinco preguntas
     */
    fun startTriageSequence(
        onSilenceChanged: (SilenceAlert?) -> Unit,
        onComplete: (TriageResult) -> Unit
    ) {
        cancelPreviousFlow()
        this.onSilenceChanged = onSilenceChanged
        triageAnswers.clear()
        awaitingResponse = false
        tapCount = 0
        tapDetector.resetBaseline()  // triaje nuevo: medir el fondo desde cero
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
        onSilenceChanged = null
        noResponseWatch = NoResponseWatch()
        lastTapElapsedMs = 0L
    }

    private fun askQuestion(question: TriageQuestion, onComplete: (TriageResult) -> Unit) {
        _currentQuestion.value = question
        speak(context.getString(question.promptRes)) {
            awaitTapResponse(
                question = question,
                timeoutMs = TAP_TIMEOUT_MS,
                onTimeout = {
                    // Nunca asumir: repetir la misma pregunta hasta obtener golpes reales
                    updateNoResponse(noResponseWatch.afterSilentRound())
                    askQuestion(question, onComplete)
                },
                onAmbiguous = {
                    // 3+ golpes: hubo golpes, pero no son respuesta. Se repite.
                    updateNoResponse(noResponseWatch.afterAmbiguousTaps())
                    askQuestion(question, onComplete)
                }
            ) { answered ->
                updateNoResponse(noResponseWatch.afterAnswer())
                triageAnswers[question] = answered

                val nextQuestion = nextQuestion(question)
                if (nextQuestion != null) {
                    askQuestion(nextQuestion, onComplete)
                } else {
                    // Árbol completado — empaquetar resultado
                    _currentQuestion.value = null
                    val result = buildTriageResult(triageAnswers, System.currentTimeMillis())
                    _triageState.value = TriageState.Completed(result)
                    announceResult(result)
                    onComplete(result)
                }
            }
        }
    }

    /** Guarda el nuevo estado de D1/D1b y avisa al servicio solo si cambió el aviso a transmitir. */
    private fun updateNoResponse(next: NoResponseWatch) {
        val previous = noResponseWatch.alert
        noResponseWatch = next
        if (next.alert != previous) {
            Timber.i("TriageEngine: aviso de silencio -> ${next.alert}")
            onSilenceChanged?.invoke(next.alert)
        }
    }

    /**
     * Variante guionizada del triaje para el modo demo.
     *
     * Recorre EXACTAMENTE el mismo árbol de decisiones ([nextQuestion]) y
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

            val nextQuestion = nextQuestion(question)
            if (nextQuestion != null) {
                runScriptedQuestion(nextQuestion, script, index + 1, onComplete)
            } else {
                _currentQuestion.value = null
                val result = buildTriageResult(triageAnswers, System.currentTimeMillis())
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
    private fun awaitTapResponse(
        question: TriageQuestion,
        timeoutMs: Long,
        onTimeout: () -> Unit,
        onAmbiguous: () -> Unit,
        callback: (Boolean) -> Unit
    ) {
        tapCount = 0
        awaitingResponse = false
        onResponseCallback = null
        onRepeatCallback = onAmbiguous
        tapQuestion = question
        tapDetector.reset()  // Pregunta nueva: sigue desde el fondo ya medido, sin warmup
        val token = ++questionToken  // temporizadores de ESTA pregunta solamente

        // Margen de asentamiento tras la locución: la vibración residual del
        // altavoz en el chasis decae antes de abrir la ventana de escucha. Si
        // la confirmacion de la respuesta anterior sigue sonando (p.ej. sin
        // TTS), se espera a que se apague.
        val settleMs = maxOf(
            SPEECH_SETTLE_MS,
            feedbackQuietAtMs - android.os.SystemClock.uptimeMillis()
        )
        mainHandler.postDelayed({
            if (token == questionToken) awaitingResponse = true
        }, settleMs)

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
        }, timeoutMs + settleMs)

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
     * Un golpe (flanco de disparo STA/LTA) = SÍ; dos golpes en la ventana = NO,
     * salvo en Q1, donde ambos son SÍ ([decideAnswer]).
     */
    override fun onSensorChanged(event: SensorEvent) {
        if (!awaitingResponse || isSpeaking) return  // jamás escuchar mientras el TTS habla
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        // Pasa-altos por eje (TAP_HIGH_PASS_HZ) + STA/LTA + rearme, todo en
        // TapDetector y con el timestamp
        // del sensor. Antes se usaba |a| - 9.81: el error de calibracion del
        // sensor (NOTE 60: ~1.07 m/s^2 de sobra) inflaba la LTA y ahogaba los
        // golpes. Un golpe = UN evento STA/LTA cuyo pico supera el piso absoluto
        // TAP_MIN_DYNAMIC_MS2. La voz del TTS no cuenta porque la escucha se cierra mientras
        // habla. La tasa de falsos golpes con el piso en 0.25 no se ha medido en campo.
        val tapped = tapDetector.process(
            event.timestamp,
            event.values[0].toDouble(), event.values[1].toDouble(), event.values[2].toDouble()
        )

        // Evidencia de campo: cada evento que NO conto, con su motivo
        tapDetector.lastRejection?.let { r ->
            Timber.i("TriageEngine: golpe ignorado (${r.reason}) pico=${"%.2f".format(r.peakMs2)} fondo=${"%.3f".format(r.backgroundMs2)} m/s2")
        }

        // DIAGNÓSTICO TEMPORAL: observar la señal real del acelerómetro en campo
        val sample = tapDetector.lastSample ?: return
        val dynamic = tapDetector.lastDynamic
        diagSamples++
        if (dynamic > TAP_MIN_DYNAMIC_MS2) {
            Timber.w("DIAG tap-candidate: dynamic=${"%.2f".format(dynamic)} ratio=${"%.2f".format(sample.ratio)} sta=${"%.3f".format(sample.sta)} lta=${"%.3f".format(sample.lta)}")
        }
        if (diagSamples % 100 == 0L) {
            Timber.w("DIAG estado: dynamic=${"%.3f".format(dynamic)} sta=${"%.3f".format(sample.sta)} lta=${"%.3f".format(sample.lta)} ratio=${"%.2f".format(sample.ratio)} awaiting=$awaitingResponse")
        }

        if (!tapped) return
        lastTapElapsedMs = android.os.SystemClock.elapsedRealtime()
        tapCount++
        // Sin vibracion aqui: el motor sacude el mismo acelerometro y su eco se
        // contaba como otro golpe. La confirmacion va despues de decidir.
        Timber.d("TriageEngine: golpe detectado #$tapCount (STA/LTA ratio=${"%.1f".format(sample.ratio)})")

        // Decidir SÍ/NO DOUBLE_TAP_WINDOW_MS despues del ULTIMO golpe:
        // cada golpe nuevo reemplaza la decision pendiente.
        val token = questionToken
        val decision = ++decisionToken
        mainHandler.postDelayed({
            if (awaitingResponse && token == questionToken && decision == decisionToken) {
                val answer = tapQuestion?.let { decideAnswer(it, tapCount) }
                Timber.i("TriageEngine: $tapCount golpes -> ${answer?.let { if (it) "SÍ" else "NO" } ?: "ambiguo, se repite"}")
                tapCount = 0
                // Cerrar la escucha ANTES de vibrar: la confirmacion no se oye a si misma
                awaitingResponse = false
                confirmDecisionFeedback(answer)
                if (answer == null) {
                    // 3+ golpes no son ni SÍ ni NO: repetir la pregunta
                    questionToken++  // invalida los temporizadores de esta espera
                    onRepeatCallback?.invoke()
                } else {
                    onResponseCallback?.invoke(answer)
                }
            }
        }, DOUBLE_TAP_WINDOW_MS)
    }

    /**
     * Confirmación háptica de la respuesta ya decidida, para que la víctima
     * sepa en oscuridad absoluta qué entendió el teléfono:
     *   SÍ = un pulso · NO = dos pulsos · no entendí (se repite) = un pulso largo.
     * Se da con la escucha cerrada; la siguiente escucha no abre hasta que se
     * apaga ([feedbackQuietAtMs]).
     */
    private fun confirmDecisionFeedback(answer: Boolean?) {
        if (!vibrator.hasVibrator()) return
        val timings = feedbackTimings(answer)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        feedbackQuietAtMs = android.os.SystemClock.uptimeMillis() +
            timings.sum() + FEEDBACK_LATENCY_MS + FEEDBACK_SETTLE_MS
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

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

        /**
         * Respuesta de UNA pregunta a partir de sus golpes (D3). En Q1
         * (consciente) 1 o 2 golpes = SÍ: golpear ya prueba que escucha. En el
         * resto, [decideTaps]. 0 o 3+ golpes = null: la pregunta se repite.
         */
        fun decideAnswer(question: TriageQuestion, count: Int): Boolean? =
            if (question == TriageQuestion.CONSCIOUS) {
                if (count == 1 || count == 2) true else null
            } else {
                decideTaps(count)
            }

        /**
         * Siguiente pregunta. Las cinco se hacen siempre y en orden: Q1 ya no
         * corta el árbol, así ninguna respuesta viaja sin haberse preguntado.
         */
        fun nextQuestion(current: TriageQuestion): TriageQuestion? =
            TriageQuestion.entries.getOrNull(current.ordinal + 1)

        /**
         * Empaqueta las cinco respuestas. Exige las cinco: una respuesta que
         * falta no se rellena con `false` (antes se leía "no respira" sin
         * haberlo preguntado). Sin la rama BLACK: Q1 solo puede ser SÍ.
         */
        fun buildTriageResult(answers: Map<TriageQuestion, Boolean>, timestamp: Long): TriageResult {
            fun answer(q: TriageQuestion) = requireNotNull(answers[q]) { "falta la respuesta de $q" }
            val conscious    = answer(TriageQuestion.CONSCIOUS)
            val breathing    = answer(TriageQuestion.BREATHING)
            val chestPain    = answer(TriageQuestion.CHEST_PAIN)
            val canMove      = answer(TriageQuestion.CAN_MOVE)
            val othersNearby = answer(TriageQuestion.OTHERS_NEARBY)

            val priority = when {
                !breathing -> TriagePriority.RED      // Dificultad respiratoria
                chestPain  -> TriagePriority.RED      // Trauma torácico posible
                !canMove   -> TriagePriority.YELLOW   // Inmovilizado
                else       -> TriagePriority.GREEN    // Caminante
            }

            return TriageResult(
                priority = priority,
                conscious = conscious,
                breathing = breathing,
                chestPain = chestPain,
                canMove = canMove,
                othersNearby = othersNearby,
                timestamp = timestamp
            )
        }

        // TIEMPOS DE DISENO, NO MEDIDOS: TAP_DEBOUNCE_MS, DOUBLE_TAP_WINDOW_MS, TAP_TIMEOUT_MS,
        // TAP_FEEDBACK_MS, FEEDBACK_GAP_MS, FEEDBACK_LONG_MS, FEEDBACK_SETTLE_MS y
        // SPEECH_SETTLE_MS. Son decisiones de diseno de commits anteriores. Falta probar con una
        // persona a oscuras que distinga un pulso, dos pulsos y un pulso largo, y que dos golpes
        // a 200-400 ms se lean como NO.
        const val TAP_DEBOUNCE_MS      = 150L  // Evitar rebotes del mismo golpe
        const val DOUBLE_TAP_WINDOW_MS = 800L  // Ventana para detectar segundo golpe
        const val TAP_TIMEOUT_MS       = 10_000L // 10s sin golpes → repite la pregunta (nunca asume)
        const val TAP_FEEDBACK_MS      = 60L    // Un pulso de confirmación
        const val FEEDBACK_GAP_MS      = 120L   // Pausa entre los dos pulsos de NO
        const val FEEDBACK_LONG_MS     = 300L   // Pulso largo: no se entendió, se repite
        const val FEEDBACK_SETTLE_MS   = 100L   // Decaimiento del LRA tras la confirmación
        // El vibrador del NOTE 60 arranca ~100-150 ms después de pedirlo, según una sola
        // observación (logcat 10 nov 2026 02:13:20: golpe a .374, vibración a .471-.512). El
        // registro original no se conservó. Hace falta medirlo con más eventos y en cada teléfono.
        const val FEEDBACK_LATENCY_MS  = 150L
        // Piso absoluto del pico de un golpe (m/s², señal tras el pasa-altos). Antes valía 2.0.
        // Resultado del análisis de los registros del NOTE 60 del 10 nov 2026 (script:
        // tools/analisis/umbral-golpe.js): con el teléfono quieto (253 muestras) la señal tuvo
        // mediana 0.012, percentil 90 en 0.056 y percentil 99 en 0.505; el fondo (LTA) tuvo
        // mediana 0.025. 10 eventos dispararon STA/LTA y no llegaron a 2.0, con picos de 0.13 a
        // 1.28 (el registro no distingue golpe suave de movimiento). Los 17 golpes contados
        // pasaron de 2.0; su pico exacto no se registró. 0.25 es 10 veces el fondo mediano y
        // 4.5 veces el percentil 90, y deja pasar 9 de esos 10 eventos (el de 0.13 no).
        // LIMITES: los registros originales no se conservaron (carpeta temporal borrada), así
        // que esas cifras no se pueden reproducir hoy; su percentil 99 (0.505) queda por
        // encima de 0.25. MEDICIÓN REPRODUCIBLE del 10 nov 2026 (tools/analisis/ruido-reposo.js,
        // docs/evidencia/2026-11-10-mediciones.md): NOTE 60 quieto sobre la mesa y escuchando,
        // 12 015 muestras a 5.005 ms, señal con mediana 0.0071, p99 0.0490 y máximo 0.0541; 0
        // muestras llegaron a 0.25. Es reposo sobre una mesa, no una mano temblando, y la tasa
        // de falsos golpes en campo sigue sin medirse.
        const val TAP_MIN_DYNAMIC_MS2  = 0.25

        /** Patrón de vibración (apagado, encendido, ...) de la confirmación de [answer]. */
        fun feedbackTimings(answer: Boolean?): LongArray = when (answer) {
            true  -> longArrayOf(0, TAP_FEEDBACK_MS)
            false -> longArrayOf(0, TAP_FEEDBACK_MS, FEEDBACK_GAP_MS, TAP_FEEDBACK_MS)
            null  -> longArrayOf(0, FEEDBACK_LONG_MS)
        }
        // Quita gravedad, offset del sensor y movimiento lento. Los 15 Hz vienen del incidente
        // 16 de .kiro/SESSION-STATE.md (9 nov 2026): en el NOTE 60 habia "golpes" que eran el
        // telefono moviendose. Las frecuencias de un golpe y de un movimiento de mano no se
        // han medido.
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
