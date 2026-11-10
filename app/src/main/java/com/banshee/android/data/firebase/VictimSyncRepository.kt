package com.banshee.android.data.firebase

import com.banshee.android.core.triage.DecodedPacket
import com.banshee.android.core.triage.NoResponsePacket
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repositorio de sincronización de víctimas detectadas.
 *
 * Cuando un rescatista localiza a una víctima vía señal sísmica, su estado
 * de triaje y ubicación aproximada se suben a Firestore. Esto permite:
 *   - Coordinación entre múltiples equipos de rescate sin duplicar esfuerzos
 *   - Un mapa compartido de víctimas priorizadas por triaje
 *   - Trazabilidad de la operación de rescate
 *
 * La colección "detected_victims" se agrupa por operación de desastre
 * (earthquakeId) para no mezclar eventos diferentes.
 */
@Singleton
class VictimSyncRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) {

    /**
     * Sube una víctima detectada a Firestore.
     *
     * @param packet       Triaje o "sin respuesta" decodificado de la señal sísmica
     * @param rescuerLat   Latitud del rescatista (aproxima la de la víctima)
     * @param rescuerLon   Longitud del rescatista
     * @param signalSnrDb  SNR de la señal recibida (indica cercanía/profundidad)
     * @param earthquakeId ID del sismo que originó la operación (opcional)
     */
    suspend fun reportVictim(
        packet: DecodedPacket,
        rescuerLat: Double,
        rescuerLon: Double,
        signalSnrDb: Double,
        earthquakeId: String? = null
    ): Result<String> {
        return try {
            val victim = hashMapOf<String, Any>(
                "priorityCode" to packet.priorityCode,
                "location" to GeoPoint(rescuerLat, rescuerLon),
                "signalSnrDb" to signalSnrDb,
                "earthquakeId" to (earthquakeId ?: "unknown"),
                "detectedAt" to com.google.firebase.Timestamp.now(),
                "status" to "LOCATED"  // LOCATED → RESCUING → RESCUED
            )
            when (packet) {
                is DecodedPacket.Triage -> {
                    val triage = packet.result
                    victim["priority"] = triage.priority.name
                    victim["conscious"] = triage.conscious
                    victim["breathing"] = triage.breathing
                    victim["chestPain"] = triage.chestPain
                    victim["canMove"] = triage.canMove
                    victim["othersNearby"] = triage.othersNearby
                }
                // Sin respuesta no hay estado que subir: no se manda ningún flag
                // de triaje (sería inventarlo). Las reglas los aceptan opcionales.
                is DecodedPacket.NoResponse -> victim["priority"] = NoResponsePacket.PRIORITY_NAME
                // D1b: mismo NO_RESPONSE (mismo orden en el mapa) + la marca de que
                // sí contestó antes. Sus respuestas no viajan en el paquete.
                is DecodedPacket.StoppedResponding -> {
                    victim["priority"] = NoResponsePacket.PRIORITY_NAME
                    victim["stoppedResponding"] = true
                }
            }
            // S4: quién reporta. Las reglas exigen que sea el uid de quien escribe.
            // Sin sesión no hay uid; la escritura la rechazan las reglas igual.
            auth.currentUser?.uid?.let { victim["reportedBy"] = it }

            val docRef = firestore
                .collection("detected_victims")
                .add(victim)
                .await()

            Timber.i("VictimSync: víctima reportada ${docRef.id} — prioridad ${victim["priority"]}")
            Result.success(docRef.id)
        } catch (e: Exception) {
            Timber.e(e, "VictimSync: fallo al reportar víctima")
            Result.failure(e)
        }
    }

    /**
     * Observa en tiempo real las víctimas detectadas, ordenadas por prioridad.
     * Permite que todos los rescatistas vean el mismo mapa actualizado.
     *
     * @param earthquakeId Filtra por operación específica (opcional)
     */
    fun observeVictims(earthquakeId: String? = null): Flow<List<DetectedVictim>> = callbackFlow {
        var query: Query = firestore
            .collection("detected_victims")
            .orderBy("priorityCode", Query.Direction.DESCENDING)

        if (earthquakeId != null) {
            query = query.whereEqualTo("earthquakeId", earthquakeId)
        }

        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Timber.e(error, "VictimSync: error en el listener de víctimas")
                return@addSnapshotListener
            }
            val victims = snapshot?.documents?.mapNotNull { doc ->
                try {
                    DetectedVictim(
                        id = doc.id,
                        priority = doc.getString("priority") ?: "UNKNOWN",
                        priorityCode = (doc.getLong("priorityCode") ?: 0).toInt(),
                        conscious = doc.getBoolean("conscious") ?: false,
                        stoppedResponding = doc.getBoolean("stoppedResponding") ?: false,
                        signalSnrDb = doc.getDouble("signalSnrDb") ?: 0.0,
                        status = doc.getString("status") ?: "LOCATED",
                        location = doc.getGeoPoint("location")
                    )
                } catch (e: Exception) {
                    null
                }
            } ?: emptyList()

            trySend(victims)
        }

        awaitClose { listener.remove() }
    }

    /**
     * Actualiza el estado de una víctima (LOCATED → RESCUING → RESCUED).
     */
    suspend fun updateVictimStatus(victimId: String, status: String): Result<Unit> {
        return try {
            firestore.collection("detected_victims")
                .document(victimId)
                .update("status", status)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

/**
 * Modelo de una víctima detectada para la UI del mapa compartido.
 */
data class DetectedVictim(
    val id: String,
    val priority: String,
    val priorityCode: Int,
    val conscious: Boolean,
    val stoppedResponding: Boolean,  // D1b: contestó antes y ahora calla
    val signalSnrDb: Double,
    val status: String,
    val location: GeoPoint?
)
