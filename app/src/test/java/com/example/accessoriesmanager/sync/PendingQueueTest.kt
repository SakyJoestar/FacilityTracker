package com.example.accessoriesmanager.sync

import com.example.accessoriesmanager.local.dao.PendingOperationDao
import com.example.accessoriesmanager.local.entity.PendingEntityType
import com.example.accessoriesmanager.local.entity.PendingEntityType.HEADQUARTER
import com.example.accessoriesmanager.local.entity.PendingEntityType.INSTALLATION
import com.example.accessoriesmanager.local.entity.PendingOperationEntity
import com.example.accessoriesmanager.local.entity.PendingOperationType
import com.example.accessoriesmanager.local.entity.PendingOperationType.CREATE
import com.example.accessoriesmanager.local.entity.PendingOperationType.DELETE
import com.example.accessoriesmanager.local.entity.PendingOperationType.UPDATE
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingQueueTest {

    private fun op(
        localId: Long,
        type: PendingOperationType,
        targetId: String?,
        entity: PendingEntityType = INSTALLATION,
        payload: String = ""
    ) = PendingOperationEntity(
        localId = localId,
        entityType = entity.name,
        operationType = type.name,
        targetId = targetId,
        payloadJson = payload,
        createdAt = localId,
        status = "PENDING",
        lastError = null
    )

    /** Recorre la cola haciendo fallar los cambios de [failing] y devuelve los que se intentaron enviar. */
    private fun attempted(ops: List<PendingOperationEntity>, vararg failing: Long): List<Long> = runBlocking {
        val sent = mutableListOf<Long>()
        replayInOrder(ops) { op ->
            sent += op.localId
            op.localId !in failing
        }
        sent
    }

    // ---------- Orden de envío ----------

    @Test
    fun `si falla la creacion, la edicion del mismo registro espera`() {
        val ops = listOf(op(1, CREATE, "a"), op(2, UPDATE, "a"), op(3, UPDATE, "a"))
        assertEquals(listOf(1L), attempted(ops, 1L))
    }

    @Test
    fun `si falla la creacion, el borrado del mismo registro espera`() {
        val ops = listOf(op(1, CREATE, "a"), op(2, DELETE, "a"))
        assertEquals(listOf(1L), attempted(ops, 1L))
    }

    @Test
    fun `un fallo no detiene los cambios de otros registros`() {
        val ops = listOf(op(1, CREATE, "a"), op(2, CREATE, "b"), op(3, UPDATE, "a"), op(4, UPDATE, "b"))
        assertEquals(listOf(1L, 2L, 4L), attempted(ops, 1L))
    }

    @Test
    fun `el mismo id en otro tipo de registro no se bloquea`() {
        val ops = listOf(op(1, UPDATE, "a", INSTALLATION), op(2, UPDATE, "a", HEADQUARTER))
        assertEquals(listOf(1L, 2L), attempted(ops, 1L))
    }

    @Test
    fun `sin fallos se envian todos en orden`() {
        val ops = listOf(op(1, CREATE, "a"), op(2, UPDATE, "a"), op(3, DELETE, "a"))
        assertEquals(listOf(1L, 2L, 3L), attempted(ops))
    }

    @Test
    fun `solo cuenta como fallidos los que se intentaron`() = runBlocking {
        val ops = listOf(op(1, CREATE, "a"), op(2, UPDATE, "a"), op(3, CREATE, "b"))
        assertEquals(2, replayInOrder(ops) { false })
    }

    // ---------- A qué registro pertenece cada cambio ----------

    @Test
    fun `una creacion antigua sin targetId se reconoce por el id de su contenido`() {
        val create = op(1, CREATE, null, HEADQUARTER, """{"id":"local_1","name":"Sede"}""")
        val update = op(2, UPDATE, "local_1", HEADQUARTER)
        assertEquals(update.recordKey(), create.recordKey())
        assertEquals(listOf(1L), attempted(listOf(create, update), 1L))
    }

    @Test
    fun `detecta si un registro tiene cambios pendientes`() = runBlocking {
        val queue = queueOf(op(1, CREATE, "a"))
        assertTrue(queue.hasPendingFor(INSTALLATION, "a"))
        assertFalse(queue.hasPendingFor(INSTALLATION, "b"))
        assertFalse(queue.hasPendingFor(HEADQUARTER, "a"))
    }

    private fun queueOf(vararg ops: PendingOperationEntity) = object : PendingOperationDao {
        override suspend fun getAllPending() = ops.toList()
        override fun observeAll(): Flow<List<PendingOperationEntity>> = flowOf(ops.toList())
        override fun observeFailedCount(): Flow<Int> = flowOf(0)
        override suspend fun insert(op: PendingOperationEntity) = 0L
        override suspend fun update(op: PendingOperationEntity) = Unit
        override suspend fun delete(id: Long) = Unit
    }
}
