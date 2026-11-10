package com.banshee.android.ui.rescuer

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.banshee.android.core.seismic.SeismicReceiver
import com.banshee.android.core.seismic.TriagePacketResult
import com.banshee.android.core.triage.DecodedPacket
import com.banshee.android.core.triage.TriageDecoder
import com.banshee.android.data.firebase.DetectedVictim
import com.banshee.android.data.firebase.VictimSyncRepository
import com.banshee.android.service.BansheeRescuerService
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
        // 0. La escucha vive en SeismicReceiver (la inicia esta pantalla o el servicio de
        //    primer plano). La pantalla la refleja, nunca la supone: si el sensor no arranco
        //    o el servicio se detuvo, no dice que escucha.
        viewModelScope.launch {
            seismicReceiver.isListening.collect { listening ->
                _uiState.update {
                    it.copy(
                        isListening = listening,
                        currentSignalLevel = if (listening) it.currentSignalLevel else 0f
                    )
                }
            }
        }

        // 1. Recolectar paquetes demodulados → decodificar → subir a Firestore
        viewModelScope.launch {
            seismicReceiver.detectedPackets.collect { packet ->
                handleDetectedPacket(packet)
            }
        }

        // 2. Nivel en vivo del acelerometro (dB sobre el piso de ruido, medido)
        viewModelScope.launch {
            seismicReceiver.liveLevelDb.collect { levels ->
                _uiState.update {
                    it.copy(
                        signalHistory = levels.map { db -> (db / LEVEL_FULL_SCALE_DB).coerceIn(0f, 1f) },
                        currentSignalLevel = levels.lastOrNull()
                            ?.let { db -> (db / LEVEL_FULL_SCALE_DB).coerceIn(0f, 1f) } ?: 0f
                    )
                }
            }
        }

        // 3. Observar el mapa compartido de víctimas en tiempo real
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
            current.copy(detectedVictims = current.detectedVictims + packet)
        }

        // Decodificar el paquete de triaje. Un paquete invalido o inconsistente
        // se descarta ANTES de mostrarse o subirse (antes solo se registraba en
        // el log y se mostraba igual). La baliza repite cada 30 s.
        val decoded = TriageDecoder.decodeForRescuer(packet.rawBytes)
        if (decoded == null) {
            Timber.w("RescuerViewModel: paquete inválido o inconsistente, descartado")
            return
        }

        // La victima se muestra AQUI, de inmediato y sin red. Antes la pantalla
        // solo listaba el mapa de Firestore: sin red (o sin sesion: PERMISSION_DENIED,
        // NOTE 60 9 nov 2026) una trama decodificada con CRC valido no aparecia.
        // La baliza repite cada 30 s el MISMO paquete: se agrupa por sus bytes.
        val key = victimKey(decoded, packet.rawBytes)
        val isNew = _uiState.value.localVictims.none { it.key == key }
        _uiState.update { current ->
            val existing = current.localVictims.firstOrNull { it.key == key }
            val updated = if (existing != null) {
                existing.copy(
                    packet = decoded,  // "sin respuesta": minutos al dia
                    lastHeardAt = packet.timestamp,
                    timesHeard = existing.timesHeard + 1,
                    snrDb = packet.signalStrength
                )
            } else {
                LocalVictim(
                    key = key,
                    packet = decoded,
                    firstHeardAt = packet.timestamp,
                    lastHeardAt = packet.timestamp,
                    timesHeard = 1,
                    snrDb = packet.signalStrength,
                    sync = SyncState.PENDING
                )
            }
            current.copy(localVictims = listOf(updated) + current.localVictims.filter { it.key != key })
        }
        if (!isNew) return  // ya se intento compartir esta victima

        // Obtener ubicación del rescatista (aproxima la de la víctima)
        val location = getRescuerLocation()
        val sync = if (location != null) {
            victimSync.reportVictim(
                packet = decoded,
                rescuerLat = location.first,
                rescuerLon = location.second,
                signalSnrDb = packet.signalStrength
            ).fold(
                onSuccess = { docId -> SyncState.SYNCED to docId },
                onFailure = { SyncState.FAILED to null }
            )
        } else {
            Timber.w("RescuerViewModel: sin ubicación, víctima no sincronizada")
            SyncState.NO_LOCATION to null
        }
        _uiState.update { current ->
            current.copy(localVictims = current.localVictims.map {
                if (it.key == key) it.copy(sync = sync.first, sharedDocId = sync.second) else it
            })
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

    /**
     * Inicia la escucha con el servicio de primer plano, para que siga con la pantalla
     * apagada o la app en segundo plano (el servicio inicia el geofono). Si Android no
     * deja arrancar el servicio, se escucha igual pero solo con la app visible.
     */
    fun startListening() {
        try {
            context.startForegroundService(serviceIntent(BansheeRescuerService.ACTION_START_LISTENING))
        } catch (e: RuntimeException) {
            Timber.e(e, "RescuerViewModel: no arranco el servicio de primer plano; se escucha solo con la app visible")
            seismicReceiver.startListening()
        }
    }

    fun stopListening() {
        seismicReceiver.stopListening()
        // stopService solo actua si el servicio corre: no lo arranca para detenerlo
        context.stopService(serviceIntent(BansheeRescuerService.ACTION_STOP_LISTENING))
    }

    private fun serviceIntent(action: String) =
        Intent(context, BansheeRescuerService::class.java).setAction(action)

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
        // Salir del modo rescatista detiene la escucha y el servicio
        stopListening()
    }

    companion object {
        // 30 dB sobre el piso de ruido = barra llena
        const val LEVEL_FULL_SCALE_DB = 30f

        /**
         * Clave para agrupar las repeticiones de una baliza. El triaje se repite
         * idéntico: sus 3 bytes. "Sin respuesta" cambia los minutos cada vuelta,
         * así que se agrupa por los bytes 1-2 (inicio de la alerta), que no cambian.
         * shortcut: dos balizas cuya alerta empezó en el mismo segundo se juntan
         * en una tarjeta; hace falta un id de baliza en el paquete para separarlas.
         */
        fun victimKey(decoded: DecodedPacket, rawBytes: ByteArray): String = when (decoded) {
            is DecodedPacket.Triage -> rawBytes.joinToString("") { "%02x".format(it) }
            is DecodedPacket.NoResponse -> "noresp-" + rawBytes.drop(1).joinToString("") { "%02x".format(it) }
            // D1b: igual, por bytes 1-2 (contestadas + inicio de la alerta). Si
            // vuelve a callar tras contestar otra, es otra tarjeta: otro estado.
            is DecodedPacket.StoppedResponding -> "stopped-" + rawBytes.drop(1).joinToString("") { "%02x".format(it) }
        }
    }
}

/**
 * Estado inmutable de la UI del modo rescatista.
 */
data class RescuerUiState(
    val isListening: Boolean = false,
    val currentSignalLevel: Float = 0f,
    val signalHistory: List<Float> = emptyList(),    // 0-1, nivel real de los ultimos 4 s
    val localVictims: List<LocalVictim> = emptyList(), // decodificadas en ESTE telefono (sin red)
    val detectedVictims: List<TriagePacketResult> = emptyList(),
    val sharedVictims: List<DetectedVictim> = emptyList()  // Mapa compartido Firestore
)

/** Estado de la subida de una victima local al mapa compartido. */
enum class SyncState { PENDING, SYNCED, FAILED, NO_LOCATION }

/**
 * Victima decodificada por el geofono de ESTE telefono (CRC-16 valido).
 * Existe aunque no haya red: es la evidencia fisica, el mapa es secundario.
 */
data class LocalVictim(
    val key: String,
    val packet: DecodedPacket,
    val firstHeardAt: Long,
    val lastHeardAt: Long,
    val timesHeard: Int,
    val snrDb: Double,
    val sync: SyncState,
    val sharedDocId: String? = null
)
