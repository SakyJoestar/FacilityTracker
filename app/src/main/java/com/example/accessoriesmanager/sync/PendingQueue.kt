package com.example.accessoriesmanager.sync

import com.example.accessoriesmanager.local.dao.PendingOperationDao
import com.example.accessoriesmanager.local.entity.PendingEntityType
import com.example.accessoriesmanager.local.entity.PendingOperationEntity
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Identifica el registro (accesorio, vehículo, sede o instalación) al que pertenece un cambio de la cola. */
data class RecordKey(val entityType: String, val id: String?)

/** Las creaciones que quedaron en cola con versiones anteriores no tienen `targetId`: su id está en el contenido. */
fun PendingOperationEntity.recordKey(): RecordKey =
    RecordKey(entityType, targetId ?: (JsonParser.parseString(payloadJson) as? JsonObject)?.get("id")?.asString)

/** Si es verdadero, un cambio nuevo a este registro debe ir a la cola y no directo a Firestore. */
suspend fun PendingOperationDao.hasPendingFor(entityType: PendingEntityType, id: String): Boolean =
    getAllPending().any { it.recordKey() == RecordKey(entityType.name, id) }

/**
 * Envía los cambios en orden con [send], que devuelve si se pudo enviar. Si uno falla, los siguientes
 * del mismo registro esperan al próximo intento: enviarlos antes haría que, al reintentar el que
 * falló, los datos viejos quedaran encima de los nuevos. Los demás registros no se detienen.
 *
 * @return cuántos cambios fallaron, sin contar los que quedaron esperando.
 */
suspend fun replayInOrder(
    operations: List<PendingOperationEntity>,
    send: suspend (PendingOperationEntity) -> Boolean
): Int {
    val blocked = mutableSetOf<RecordKey>()
    for (op in operations) {
        val record = op.recordKey()
        if (record in blocked) continue
        if (!send(op)) blocked += record
    }
    return blocked.size // cada registro se bloquea con su primer fallo, así que hay uno por registro
}
