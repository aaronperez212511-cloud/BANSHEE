package com.banshee.android.ui.beacon

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.banshee.android.core.triage.TriageEngine
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageState
import com.banshee.android.service.BansheeBeaconService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * ViewModel del modo baliza.
 *
 * Reconecta la UI con el estado REAL del sistema: combina el estado del motor
 * de triaje ([TriageEngine.triageState] + la pregunta en curso) con el estado
 * de transmisión del [BansheeBeaconService] para derivar una fase observable
 * (READY -> TRIAGE -> TRANSMITTING). La pantalla ya no mantiene estado falso
 * local: refleja lo que el servicio y el motor están haciendo de verdad.
 *
 * El arranque de la baliza (y del modo demo) usa startForegroundService(), que
 * da "legitimidad operativa" al servicio ante el OS; el STOP usa startService()
 * porque actúa sobre un servicio ya activo.
 */
@HiltViewModel
class BeaconViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val triageEngine: TriageEngine
) : ViewModel() {

    val uiState: StateFlow<BeaconUiState> = combine(
        triageEngine.triageState,
        triageEngine.currentQuestion,
        BansheeBeaconService.transmittingState
    ) { triageState, currentQuestion, transmitting ->
        // Con el triaje activo la fase es TRIAGE aunque se transmita: el paquete
        // "sin respuesta" (D1) sale mientras Q1 se sigue preguntando.
        val phase = when {
            triageState is TriageState.Completed -> BeaconPhase.TRANSMITTING
            triageState is TriageState.Active -> BeaconPhase.TRIAGE
            transmitting -> BeaconPhase.TRANSMITTING
            else -> BeaconPhase.READY
        }

        val priority = (triageState as? TriageState.Completed)?.result?.priority

        BeaconUiState(
            phase = phase,
            active = phase != BeaconPhase.READY,
            currentQuestionPromptRes = currentQuestion?.promptRes,
            priority = priority
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BeaconUiState()
    )

    /** Inicia la baliza real via ForegroundService. */
    fun startBeacon() {
        context.startForegroundService(beaconIntent(BansheeBeaconService.ACTION_START_BEACON))
    }

    /** Inicia el modo demo guionizado via ForegroundService. */
    fun startDemo() {
        context.startForegroundService(beaconIntent(BansheeBeaconService.ACTION_START_DEMO))
    }

    /** Detiene el servicio ya activo (startService, no ForegroundService). */
    fun stop() {
        context.startService(beaconIntent(BansheeBeaconService.ACTION_STOP_BEACON))
    }

    private fun beaconIntent(action: String): Intent =
        Intent(context, BansheeBeaconService::class.java).apply { this.action = action }
}

/**
 * Estado inmutable de la UI del modo baliza, derivado del estado real del
 * sistema (no hay estado falso que nunca avanza).
 */
data class BeaconUiState(
    val phase: BeaconPhase = BeaconPhase.READY,
    val active: Boolean = false,
    @get:androidx.annotation.StringRes val currentQuestionPromptRes: Int? = null,
    val priority: TriagePriority? = null
)
