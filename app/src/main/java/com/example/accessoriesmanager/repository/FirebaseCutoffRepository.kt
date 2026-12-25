package com.example.accessoriesmanager.repository

import com.example.accessoriesmanager.model.Cutoff
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import javax.inject.Inject

/** Cortes en Firestore: /users/{uid}/cutoffs. Las fechas van como "2026-12-31", sin zona horaria. */
class FirebaseCutoffRepository @Inject constructor(
    firestore: FirebaseFirestore,
    auth: FirebaseAuth
) : BaseRepository(firestore, auth) {

    private fun cutoffsRef() = userCollection("cutoffs")

    /** Reserva un id de Firestore sin usar la red. */
    fun newId(): String = cutoffsRef().document().id

    /**
     * Crea el corte solo si no existe. Si otro teléfono ya subió el mismo y luego lo editó, volver a
     * enviarlo no debe deshacer esa edición.
     *
     * No es una transacción a propósito: con set() el corte aparece en el listener antes de que esta
     * función termine, así que ningún aviso atrasado lo quita de la lista mientras tanto.
     */
    suspend fun addIfMissing(cutoff: Cutoff) {
        val ref = cutoffsRef().document(cutoff.id)
        if (ref.get(Source.SERVER).await().exists()) return
        ref.set(
            mapOf(
                FIELD_FROM to cutoff.from.toString(),
                FIELD_TO to cutoff.to.toString(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    /** Con merge, y no update(): si otro teléfono lo eliminó, la edición no se queda fallando en la cola. */
    suspend fun update(cutoff: Cutoff) {
        cutoffsRef().document(cutoff.id).set(
            mapOf(
                FIELD_FROM to cutoff.from.toString(),
                FIELD_TO to cutoff.to.toString(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun delete(id: String) {
        cutoffsRef().document(id).delete().await()
    }

    /**
     * @param onChange recibe la lista y si viene de la caché de Firestore en vez del servidor. Se
     * piden también los cambios de metadatos para enterarse de cuándo el servidor confirma la caché.
     */
    fun listen(
        onChange: (cutoffs: List<Cutoff>, fromCache: Boolean) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration =
        cutoffsRef().addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                onError(error)
            } else if (snapshot != null) {
                onChange(snapshot.documents.mapNotNull { it.toCutoff() }, snapshot.metadata.isFromCache)
            }
        }

    /** null si el documento no tiene dos fechas válidas: uno dañado no debe tumbar la lista. */
    private fun DocumentSnapshot.toCutoff(): Cutoff? = runCatching {
        Cutoff(LocalDate.parse(getString(FIELD_FROM)), LocalDate.parse(getString(FIELD_TO)), id)
    }.getOrNull()

    private companion object {
        const val FIELD_FROM = "from"
        const val FIELD_TO = "to"
    }
}
