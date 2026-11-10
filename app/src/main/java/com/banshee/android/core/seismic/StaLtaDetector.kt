package com.banshee.android.core.seismic

import kotlin.math.abs

/**
 * Detector de eventos sísmicos STA/LTA recursivo (IIR).
 *
 * FUNDAMENTO:
 * STA/LTA (Short-Time Average / Long-Time Average) es el algoritmo estándar
 * en sismología para detectar la llegada de eventos (picos mecánicos) frente
 * a ruido de fondo continuo. Es el mismo método que usan los sismógrafos de
 * redes como el USGS para disparar la grabación de un sismo.
 *
 * PRINCIPIO:
 *   - STA (ventana corta, 0.1–0.2 s): sensible a cambios rápidos de energía
 *     — un golpe de la mano, una piedra cayendo.
 *   - LTA (ventana larga, 2–5 s): estima el nivel de ruido de fondo continuo
 *     — asentamiento de escombros, maquinaria, viento.
 *   - La razón STA/LTA se dispara cuando la energía instantánea supera
 *     significativamente el ruido de fondo. El umbral es DINÁMICO: se adapta
 *     automáticamente al entorno, a diferencia de un umbral fijo en g.
 *
 * VENTAJA SOBRE EL UMBRAL FIJO:
 * Un umbral fijo (p.ej. 3.5 g) falla en dos direcciones: pierde golpes débiles
 * de una víctima exhausta, y da falsos positivos con ruido ambiental fuerte.
 * STA/LTA se calibra solo al ruido local, detectando el golpe por su CONTRASTE
 * con el fondo, no por su amplitud absoluta.
 *
 * IMPLEMENTACIÓN RECURSIVA (IIR):
 * En lugar de mantener buffers completos de las ventanas, se usan promedios
 * exponenciales móviles (filtros IIR de un polo), O(1) en memoria y cómputo
 * por muestra — crítico para operar con batería limitada bajo escombros.
 *
 *   STA[n] = STA[n-1] + (x[n] - STA[n-1]) / N_sta
 *   LTA[n] = LTA[n-1] + (x[n] - LTA[n-1]) / N_lta
 *   ratio  = STA / LTA
 *
 * @param sampleRateHz   Frecuencia de muestreo del acelerómetro (Hz)
 * @param staWindowSec   Ventana corta en segundos (0.1–0.2 recomendado)
 * @param ltaWindowSec   Ventana larga en segundos (2.0–5.0 recomendado)
 * @param triggerRatio   Razón STA/LTA que dispara la detección de un evento
 * @param detriggerRatio Razón por debajo de la cual el evento termina (histéresis)
 */
class StaLtaDetector(
    sampleRateHz: Double = 200.0,
    staWindowSec: Double = 0.15,
    ltaWindowSec: Double = 3.0,
    private val triggerRatio: Double = 4.0,
    private val detriggerRatio: Double = 1.5
) {

    // Número de muestras equivalente de cada ventana (constante del filtro IIR)
    private val nSta: Double = (staWindowSec * sampleRateHz).coerceAtLeast(1.0)
    private val nLta: Double = (ltaWindowSec * sampleRateHz).coerceAtLeast(1.0)

    // Estado de los promedios móviles exponenciales
    private var sta: Double = 0.0
    private var lta: Double = 0.0
    private var initialized = false
    private var sampleCount = 0L

    // Estado de disparo (histéresis para no re-disparar durante el mismo evento)
    private var triggered = false

    // Warmup corto (1 s): la LTA exponencial converge rápido desde la primera
    // muestra. Bloquear una LTA completa (3 s) dejaría ciegos los primeros
    // golpes de una víctima que responde de inmediato.
    private val warmupSamples: Long = (sampleRateHz * 1.0).toLong()

    /**
     * Procesa una muestra de aceleración y devuelve si se detectó el INICIO
     * de un nuevo evento (flanco de disparo).
     *
     * @param accelMagnitude Magnitud de aceleración con la gravedad removida
     *                       (|a| - g), o la salida de un filtro pasa-altas.
     * @return StaLtaSample con el ratio actual y si se disparó un evento nuevo
     */
    fun process(accelMagnitude: Double): StaLtaSample {
        // Característica de energía: valor absoluto (equivalente a envolvente rectificada).
        // Se podría usar el cuadrado para energía, pero el abs es más estable numéricamente.
        val feature = abs(accelMagnitude)

        if (!initialized) {
            sta = feature
            lta = feature
            initialized = true
        } else {
            // Promedios móviles exponenciales recursivos (IIR de un polo)
            sta += (feature - sta) / nSta
            lta += (feature - lta) / nLta
        }

        sampleCount++

        // La LTA debe estar estabilizada y positiva para un ratio significativo
        val ratio = if (lta > EPSILON) sta / lta else 0.0

        var eventTriggered = false

        if (sampleCount >= warmupSamples) {
            if (!triggered && ratio >= triggerRatio) {
                // Flanco de disparo: inicio de un evento nuevo
                triggered = true
                eventTriggered = true
            } else if (triggered && ratio <= detriggerRatio) {
                // El evento terminó — listo para detectar el siguiente
                triggered = false
            }
        }

        return StaLtaSample(
            sta = sta,
            lta = lta,
            ratio = ratio,
            eventTriggered = eventTriggered,
            isInEvent = triggered
        )
    }

    /**
     * Reanuda el detector desde un ruido de fondo conocido: STA = LTA = [lta],
     * sin evento abierto y sin repetir el warmup. Se usa al salir de una pausa
     * (p.ej. la vibracion de confirmacion): si se reanudara con el STA congelado
     * en el nivel del golpe, el detector seguiria "dentro" de ese evento y el
     * siguiente golpe real no dispararia.
     */
    fun restartFrom(lta: Double) {
        sta = lta
        this.lta = lta
        initialized = true
        triggered = false
        // El fondo ya es conocido: no repetir el warmup aunque venga de reset()
        if (sampleCount < warmupSamples) sampleCount = warmupSamples
    }

    /** true cuando ya paso el warmup y un disparo cuenta. */
    val isWarmedUp: Boolean
        get() = sampleCount >= warmupSamples

    /**
     * Reinicia el detector. Útil al empezar una nueva pregunta de triaje.
     */
    fun reset() {
        sta = 0.0
        lta = 0.0
        initialized = false
        triggered = false
        sampleCount = 0L
    }

    companion object {
        private const val EPSILON = 1e-9
    }
}

/**
 * Resultado del procesamiento de una muestra por el detector STA/LTA.
 *
 * @param sta            Valor actual del promedio de ventana corta
 * @param lta            Valor actual del promedio de ventana larga (ruido de fondo)
 * @param ratio          Razón STA/LTA actual
 * @param eventTriggered true solo en la muestra donde arranca un evento nuevo
 * @param isInEvent      true mientras el evento está activo (entre trigger y detrigger)
 */
data class StaLtaSample(
    val sta: Double,
    val lta: Double,
    val ratio: Double,
    val eventTriggered: Boolean,
    val isInEvent: Boolean
)
