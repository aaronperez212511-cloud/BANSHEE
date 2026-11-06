package com.banshee.android.ui.rescuer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.banshee.android.core.seismic.SeismicReceiver
import com.banshee.android.core.seismic.TriagePacketResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel del modo rescatista.
 *
 * Orquesta el SeismicReceiver (geófono de contacto via acelerómetro MEMS)
 * y expone el estado de la UI como StateFlow para Compose.
 */
@HiltViewModel
class RescuerViewModel @Inject constructor(
    private val seismicReceiver: SeismicReceiver
) : ViewModel() {

    private val _uiState = MutableStateFlow(RescuerUiState())
    val uiState: StateFlow<RescuerUiState> = _uiState.asStateFlow()

    init {
        // Recolectar paquetes de triaje demodulados del receptor sísmico
        viewModelScope.launch {
            seismicReceiver.detectedPackets.collect { packet ->
                _uiState.update { current ->
                    current.copy(
                        detectedVictims = current.detectedVictims + packet,
                        currentSignalLevel = packet.signalStrength.toFloat().coerceIn(0f, 1f)
                    )
                }
            }
        }
    }

    /**
     * Inicia el modo geófono de contacto.
     * El usuario debe presionar físicamente el teléfono contra la estructura.
     */
    fun startListening() {
        seismicReceiver.startListening()
        _uiState.update { it.copy(isListening = true, currentSignalLevel = 0f) }
    }

    /**
     * Detiene el muestreo del acelerómetro.
     */
    fun stopListening() {
        seismicReceiver.stopListening()
        _uiState.update { it.copy(isListening = false, currentSignalLevel = 0f) }
    }

    override fun onCleared() {
        super.onCleared()
        seismicReceiver.stopListening()
    }
}

/**
 * Estado inmutable de la UI del modo rescatista.
 */
data class RescuerUiState(
    val isListening: Boolean = false,
    val currentSignalLevel: Float = 0f,        // 0.0–1.0 para el visualizador
    val detectedVictims: List<TriagePacketResult> = emptyList()
)
