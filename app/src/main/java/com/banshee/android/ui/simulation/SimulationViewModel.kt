package com.banshee.android.ui.simulation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.banshee.android.core.seismic.PipelineReport
import com.banshee.android.core.seismic.PipelineSimulator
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
    fun runSimulation(depthMeters: Double, hasRebarMesh: Boolean, sourceSnrDb: Double) {
        _state.update { it.copy(isRunning = true) }
        viewModelScope.launch {
            val report = withContext(Dispatchers.Default) {
                simulator.simulate(
                    triage = testTriage,
                    rubbleDepthMeters = depthMeters,
                    hasRebarMesh = hasRebarMesh,
                    sourceSnrDb = sourceSnrDb
                )
            }
            _state.update { it.copy(isRunning = false, lastReport = report) }
        }
    }

    /**
     * Ejecuta un barrido de profundidad para generar la curva de rendimiento.
     */
    fun runDepthSweep(hasRebarMesh: Boolean, sourceSnrDb: Double) {
        _state.update { it.copy(isRunning = true) }
        viewModelScope.launch {
            val reports = withContext(Dispatchers.Default) {
                simulator.sweepDepth(
                    triage = testTriage,
                    maxDepthMeters = 15,
                    hasRebarMesh = hasRebarMesh,
                    sourceSnrDb = sourceSnrDb
                )
            }
            _state.update { it.copy(isRunning = false, sweepReports = reports) }
        }
    }
}

data class SimulationState(
    val isRunning: Boolean = false,
    val lastReport: PipelineReport? = null,
    val sweepReports: List<PipelineReport> = emptyList()
)
