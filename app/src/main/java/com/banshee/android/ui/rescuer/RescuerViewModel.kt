package com.banshee.android.ui.rescuer

import android.annotation.SuppressLint
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.banshee.android.core.seismic.SeismicReceiver
import com.banshee.android.core.seismic.TriagePacketResult
import com.banshee.android.core.triage.TriageDecoder
import com.banshee.android.data.firebase.DetectedVictim
import com.banshee.android.data.firebase.VictimSyncRepository
import com.google.android.gms.location.LocationServices
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel del modo rescatista.
 *
 * Orquesta el SeismicReceiver (geófono de contacto via acelerómetro MEMS),
 * decodifica los paquetes de triaje recibidos, los sube a Firestore para
 * coordinación entre rescatistas, y observa el mapa compartido de víctimas.
 */
@HiltViewModel
class RescuerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val seismicReceiver: SeismicReceiver,
    private val victimSync: VictimSyncRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RescuerUiState())
    val uiState: StateFlow<RescuerUiState> = _uiState.asStateFlow()

    init {
        // 1. Recolectar paquetes demodulados → decodificar → subir a Firestore
        viewModelScope.launch {
            seismicReceiver.detectedPackets.collect { packet ->
                handleDetectedPacket(packet)
            }
        }

        // 2. Observar el mapa compartido de víctimas en tiempo real
        viewModelScope.launch {
            victimSync.observeVictims().collect { victims ->
                _uiState.update { it.copy(sharedVictims = victims) }
            }
        }
    }

    /**
     * Procesa un paquete sísmico detectado: lo decodifica, valida consistencia
     * y lo sube a Firestore con la ubicación del rescatista.
     */
    @SuppressLint("MissingPermission")
    private suspend fun handleDetectedPacket(packet: TriagePacketResult) {
        _uiState.update { current ->
            current.copy(
                detectedVictims = current.detectedVictims + packet,
                currentSignalLevel = packet.signalStrength.toFloat().coerceIn(0f, 1f)
            )
        }

        // Decodificar el paquete de triaje
        val triage = TriageDecoder.decode(packet.rawBytes)
        if (triage == null) {
            Timber.w("RescuerViewModel: paquete inválido, no se puede decodificar")
            return
        }

        if (!TriageDecoder.isConsistent(triage)) {
            Timber.w("RescuerViewModel: paquete inconsistente — posible error de demodulación")
        }

        // Obtener ubicación del rescatista (aproxima la de la víctima)
        val location = getRescuerLocation()
        if (location != null) {
            victimSync.reportVictim(
                triage = triage,
                rescuerLat = location.first,
                rescuerLon = location.second,
                signalSnrDb = packet.signalStrength
            )
        } else {
            Timber.w("RescuerViewModel: sin ubicación, víctima no sincronizada")
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun getRescuerLocation(): Pair<Double, Double>? {
        return try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val loc = client.lastLocation.await()
            loc?.let { Pair(it.latitude, it.longitude) }
        } catch (e: Exception) {
            Timber.e(e, "RescuerViewModel: error al obtener ubicación")
            null
        }
    }

    fun startListening() {
        seismicReceiver.startListening()
        _uiState.update { it.copy(isListening = true, currentSignalLevel = 0f) }
    }

    fun stopListening() {
        seismicReceiver.stopListening()
        _uiState.update { it.copy(isListening = false, currentSignalLevel = 0f) }
    }

    /**
     * Actualiza el estado del rescate de una víctima en el mapa compartido.
     * Ciclo: LOCATED → RESCUING → RESCUED
     */
    fun advanceVictimStatus(victimId: String, currentStatus: String) {
        val nextStatus = when (currentStatus) {
            "LOCATED"  -> "RESCUING"
            "RESCUING" -> "RESCUED"
            else       -> return  // RESCUED es estado final
        }
        viewModelScope.launch {
            victimSync.updateVictimStatus(victimId, nextStatus)
        }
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
    val currentSignalLevel: Float = 0f,
    val detectedVictims: List<TriagePacketResult> = emptyList(),
    val sharedVictims: List<DetectedVictim> = emptyList()  // Mapa compartido Firestore
)
