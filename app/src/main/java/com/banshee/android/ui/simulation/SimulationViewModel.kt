package com.banshee.android.ui.simulation

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.banshee.android.R
import com.banshee.android.core.seismic.PipelineReport
import com.banshee.android.core.seismic.PipelineSimulator
import com.banshee.android.core.seismic.PlateMaterial
import com.banshee.android.core.seismic.SeismicChannelSimulator
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Superficie entre la victima y el rescatista. Son las mismas cuatro del
 * barrido de PipelineSweepTest, para que la pantalla y app/sweep-result.txt
 * hablen de los mismos casos.
 *
 * Grosor de la madera: escenario (tabla comercial de 3/4" = 19 mm), sin fuente.
 */
enum class SimSurface(val plate: PlateMaterial, val thicknessM: Double) {
    WOOD_19MM(PlateMaterial.WOOD, 0.019),
    SLAB_10CM(PlateMaterial.CONCRETE, 0.10),
    SLAB_15CM(PlateMaterial.CONCRETE, 0.15),
    SLAB_20CM(PlateMaterial.CONCRETE, 0.20)
}

/**
 * Fuerza del motor (LRA) y ruido del acelerometro. Valores con fuente, los
 * mismos de PipelineSweepTest:
 *   - Tipico: 1.0 N (Boreas, extremo bajo) y 150 µg/√Hz (ST LIS3DSH).
 *   - Mejor:  1.7 N (Boreas, extremo alto) y 60 µg/√Hz (ST LSM6DSV, gama alta).
 */
enum class SimSource(val forceN: Double, val noiseUg: Double, @StringRes val labelRes: Int) {
    TYPICAL(1.0, 150.0, R.string.simulation_source_typical),
    BEST(1.7, 60.0, R.string.simulation_source_best)
}

/** Parametros elegidos en pantalla. */
data class SimParams(
    val surface: SimSurface = SimSurface.SLAB_15CM,
    val resonanceHz: Double = SeismicChannelSimulator.DEFAULT_LRA_RESONANCE_HZ,
    val source: SimSource = SimSource.TYPICAL
)

/** Una casilla del mapa: cuantas de [trials] corridas entregaron el paquete EXACTO. */
data class CaseResult(val surface: SimSurface, val resonanceHz: Double, val successes: Int, val trials: Int)

/** Mapa superficie x frecuencia para una distancia y un caso de motor/sensor. */
data class CaseMap(val distanceMeters: Int, val source: SimSource, val cells: List<CaseResult>)

/**
 * ViewModel del modo simulación.
 *
 * Ejecuta el PipelineSimulator con distintos parámetros de escombros y
 * expone los resultados para visualización. Permite demostrar la robustez
 * del pipeline DSP sin necesitar hardware físico ni escombros reales.
 */
@HiltViewModel
class SimulationViewModel @Inject constructor() : ViewModel() {

    private val simulator = PipelineSimulator()

    private val _state = MutableStateFlow(SimulationState())
    val state: StateFlow<SimulationState> = _state.asStateFlow()

    // Paquete de triaje de prueba estándar
    private val testTriage = TriageResult(
        priority = TriagePriority.RED,
        conscious = true,
        breathing = true,
        chestPain = true,
        canMove = false,
        othersNearby = true,
        timestamp = System.currentTimeMillis()
    )

    /**
     * Ejecuta una simulación individual con los parámetros actuales.
     */
    fun runSimulation(horizontalDistanceMeters: Double, params: SimParams) {
        _state.update { it.copy(isRunning = true) }
        viewModelScope.launch {
            val report = withContext(Dispatchers.Default) {
                simulator.simulate(
                    triage = testTriage,
                    horizontalDistanceMeters = horizontalDistanceMeters,
                    slabThicknessMeters = params.surface.thicknessM,
                    plate = params.surface.plate,
                    lraForceN = params.source.forceN,
                    noiseDensityUgPerRtHz = params.source.noiseUg,
                    lraResonanceHz = params.resonanceHz
                )
            }
            _state.update { it.copy(isRunning = false, lastReport = report) }
        }
    }

    /**
     * Barrido de distancia horizontal en la losa (0 a MAX_DISTANCE_M = 6 m) para la
     * curva de rendimiento. Mas alla es extrapolacion de placa infinita sin validar.
     */
    fun runDistanceSweep(params: SimParams) {
        _state.update { it.copy(isRunning = true) }
        viewModelScope.launch {
            val reports = withContext(Dispatchers.Default) {
                simulator.sweepDistance(
                    triage = testTriage,
                    distancesMeters = (0..SeismicChannelSimulator.MAX_DISTANCE_M.toInt()).map { it.toDouble() },
                    slabThicknessMeters = params.surface.thicknessM,
                    plate = params.surface.plate,
                    lraForceN = params.source.forceN,
                    noiseDensityUgPerRtHz = params.source.noiseUg,
                    lraResonanceHz = params.resonanceHz
                )
            }
            _state.update { it.copy(isRunning = false, sweepReports = reports) }
        }
    }

    /**
     * Mapa de casos: cada superficie con cada frecuencia del motor, a la
     * distancia y con el motor/sensor elegidos. Cada casilla corre
     * [MAP_TRIALS] veces con ruido distinto; verde solo si llega en todas.
     */
    fun runCaseMap(horizontalDistanceMeters: Int, source: SimSource) {
        _state.update { it.copy(isRunning = true) }
        viewModelScope.launch {
            val cells = withContext(Dispatchers.Default) {
                SimSurface.entries.flatMap { surface ->
                    SIM_RESONANCES_HZ.map { fr ->
                        val ok = (1..MAP_TRIALS).count { trial ->
                            simulator.simulate(
                                triage = testTriage,
                                horizontalDistanceMeters = horizontalDistanceMeters.toDouble(),
                                slabThicknessMeters = surface.thicknessM,
                                plate = surface.plate,
                                lraForceN = source.forceN,
                                noiseDensityUgPerRtHz = source.noiseUg,
                                lraResonanceHz = fr,
                                seed = trial * 7919L
                            ).success
                        }
                        CaseResult(surface, fr, ok, MAP_TRIALS)
                    }
                }
            }
            _state.update {
                it.copy(isRunning = false, caseMap = CaseMap(horizontalDistanceMeters, source, cells))
            }
        }
    }

    companion object {
        /** Resonancias de LRA de telefono que cubre el barrido (Hz). */
        val SIM_RESONANCES_HZ = listOf(150.0, 175.0, 200.0, 235.0)
        const val MAP_TRIALS = 3
    }
}

data class SimulationState(
    val isRunning: Boolean = false,
    val lastReport: PipelineReport? = null,
    val sweepReports: List<PipelineReport> = emptyList(),
    val caseMap: CaseMap? = null
)
