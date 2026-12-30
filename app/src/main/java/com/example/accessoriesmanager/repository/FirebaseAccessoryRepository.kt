package com.example.accessoriesmanager.repository

import com.example.accessoriesmanager.model.Accessory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.tasks.await
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

class FirebaseAccessoryRepository @Inject constructor(
    firestore: FirebaseFirestore,
    auth: FirebaseAuth
) : BaseRepository(firestore, auth), AccessoryRepository {

    // ✅ Ruta por usuario: /users/{uid}/accessories
    private fun accessoriesRef() = userCollection("accessories")

    override suspend fun existsByName(name: String): Boolean {
        val snap = accessoriesRef()
            .whereEqualTo("name", name)
            .limit(1)
            .get()
            .await()

        return !snap.isEmpty
    }

    /** Reserva un id de Firestore sin usar la red, para que el registro tenga desde el inicio su id definitivo. */
    fun newId(): String = accessoriesRef().document().id

    /** Usa el id de [accessory] si ya lo trae: así, repetir el envío reescribe el mismo documento y no crea otro. */
    override suspend fun add(accessory: Accessory): String {
        val id = accessory.id.ifBlank { newId() }
        val data = hashMapOf(
            "name" to accessory.name,
            "price" to accessory.price,
            "vehiclePrefixes" to accessory.vehiclePrefixes,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        accessoriesRef().document(id).set(data).await()
        return id
    }

    override suspend fun update(id: String, accessory: Accessory) {
        val updates = hashMapOf(
            "name" to accessory.name,
            "price" to accessory.price, // Long
            "vehiclePrefixes" to accessory.vehiclePrefixes,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        accessoriesRef()
            .document(id)
            .update(updates)
            .await()
    }

    override fun listenAccessories(
        onChange: (List<Accessory>) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration {

        val collator = Collator.getInstance(Locale("es", "ES"))

        return accessoriesRef()
            .orderBy("name")
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    onError(e)
                    return@addSnapshotListener
                }

                val list = snapshot
                    ?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(Accessory::class.java)?.apply {
                            this.id = doc.id
                        }
                    }
                    .orEmpty()

                val sorted = list.sortedWith { a, b ->
                    collator.compare(a.name.trim(), b.name.trim())
                }

                onChange(sorted)
            }
    }

    override suspend fun deleteAccessory(id: String) {
        accessoriesRef()
            .document(id)
            .delete()
            .await()
    }

    override suspend fun getById(id: String): Accessory? {
        val doc = accessoriesRef()
            .document(id)
            .get()
            .await()

        return doc.toObject(Accessory::class.java)?.apply {
            this.id = doc.id
        }
    }

    override suspend fun existsByNameExcludingId(name: String, excludeId: String): Boolean {
        val snap = accessoriesRef()
            .whereEqualTo("name", name)
            .limit(5)
            .get()
            .await()

        return snap.documents.any { it.id != excludeId }
    }

    override suspend fun getAll(): List<Accessory> {
        val snap = accessoriesRef()
            .orderBy("name")
            .get()
            .await()

        return snap.documents.mapNotNull { doc ->
            doc.toObject(Accessory::class.java)?.apply {
                this.id = doc.id
            }
        }
    }
}
