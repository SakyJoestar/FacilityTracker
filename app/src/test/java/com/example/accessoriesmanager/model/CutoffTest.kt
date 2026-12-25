package com.example.accessoriesmanager.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CutoffTest {

    private fun day(d: Int) = LocalDate.of(2026, 12, d)
    private val march = Cutoff(LocalDate.of(2026, 3, 1), day(9))
    private val december = Cutoff(day(10), day(17))
    private val january = Cutoff(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 15))
    private val all = listOf(march, december, january)

    // ---------- Corte vigente (regla b) ----------

    @Test
    fun `el vigente es el que contiene a hoy`() {
        assertEquals(december, currentCutoff(all, day(17)))
        assertEquals(march, currentCutoff(all, day(5)))
    }

    @Test
    fun `en un hueco entre cortes sigue vigente el ultimo que ya empezo`() {
        assertEquals(december, currentCutoff(all, day(25)))
    }

    @Test
    fun `un corte futuro no es vigente hasta que empieza`() {
        assertEquals(january, currentCutoff(all, LocalDate.of(2027, 1, 1)))
        assertNull(currentCutoff(listOf(january), day(17)))
        assertNull(currentCutoff(emptyList(), day(17)))
    }

    @Test
    fun `estado de cada corte en la lista`() {
        assertEquals(CutoffStatus.CURRENT, cutoffStatus(december, all, day(17)))
        assertEquals(CutoffStatus.UPCOMING, cutoffStatus(january, all, day(17)))
        assertEquals(CutoffStatus.PAST, cutoffStatus(march, all, day(17)))
    }

    // ---------- Solapes al crear y al editar ----------

    @Test
    fun `cortes seguidos no se solapan pero compartir un dia si`() {
        assertNull(findCutoffConflict(listOf(Cutoff(day(1), day(15))), Cutoff(day(16), day(31))))
        assertEquals(
            Cutoff(day(1), day(15)),
            findCutoffConflict(listOf(Cutoff(day(1), day(15))), Cutoff(day(15), day(31)))
        )
    }

    @Test
    fun `un corte que contiene a otro o queda dentro se solapa`() {
        val used = listOf(Cutoff(day(5), day(10)))
        assertEquals(used[0], findCutoffConflict(used, Cutoff(day(1), day(31))))
        assertEquals(used[0], findCutoffConflict(used, Cutoff(day(6), day(7))))
    }

    @Test
    fun `crear encima de cualquier corte se rechaza, tambien de uno futuro`() {
        assertEquals(december, findCutoffConflict(all, Cutoff(day(15), day(20))))
        assertEquals(january, findCutoffConflict(all, Cutoff(day(20), LocalDate.of(2027, 1, 3))))
        assertNull(findCutoffConflict(all, Cutoff(day(18), day(31))))
    }

    @Test
    fun `editar no choca consigo mismo pero si con los demas`() {
        // El caso que reportó el usuario: estirar diciembre hasta el 03/12 pisa a marzo
        assertEquals(march, findCutoffConflict(all, Cutoff(day(3), day(17)), replacing = december))
        assertNull(findCutoffConflict(all, Cutoff(day(10), day(20)), replacing = december))
    }

    // ---------- Guardado y migración ----------

    @Test
    fun `rango invertido se ordena`() {
        assertEquals(Cutoff(day(1), day(9)), cutoffOf(day(9), day(1)))
    }

    @Test
    fun `codificar y decodificar devuelve el mismo corte`() {
        assertEquals(december, decodeCutoff(encodeCutoff(december)))
        assertNull(decodeCutoff("basura"))
    }

    @Test
    fun `migrar une el vigente viejo con el historial, mas reciente primero`() {
        assertEquals(listOf(december, march), mergeLegacyCutoffs(december, listOf(march)))
        assertEquals(listOf(march), mergeLegacyCutoffs(null, listOf(march)))
        assertEquals(listOf(december), mergeLegacyCutoffs(december, listOf(december)))
    }

    // ---------- Cortes que llegan de otro teléfono ----------

    private fun cutoff(id: String, from: Int, to: Int) = Cutoff(day(from), day(to), id)

    @Test
    fun `se marcan los cortes que se cruzan y no los demas`() {
        val a = cutoff("a", 1, 15)
        val b = cutoff("b", 10, 20)
        val c = cutoff("c", 21, 31)
        assertEquals(setOf(a, b), overlappingCutoffs(listOf(a, b, c)))
        assertEquals(emptySet<Cutoff>(), overlappingCutoffs(listOf(a, c)))
    }

    @Test
    fun `dos cortes con las mismas fechas y distinto id tambien se cruzan`() {
        val a = cutoff("a", 1, 15)
        val b = cutoff("b", 1, 15)
        assertEquals(setOf(a, b), overlappingCutoffs(listOf(a, b)))
    }

    @Test
    fun `sin cambios pendientes manda lo que dice Firestore`() {
        val remote = listOf(cutoff("a", 1, 10), cutoff("b", 11, 20))
        val local = listOf(cutoff("a", 1, 15), cutoff("viejo", 21, 31))
        assertEquals(remote.reversed(), mergeRemoteCutoffs(remote, local, emptySet()))
    }

    @Test
    fun `un corte creado o editado sin enviar no lo pisa Firestore`() {
        val edited = cutoff("a", 1, 15)
        val created = cutoff("nuevo", 21, 31)
        assertEquals(
            listOf(created, edited),
            mergeRemoteCutoffs(listOf(cutoff("a", 1, 10)), listOf(edited, created), setOf("a", "nuevo"))
        )
    }

    @Test
    fun `un corte eliminado sin enviar no reaparece`() {
        assertEquals(
            emptyList<Cutoff>(),
            mergeRemoteCutoffs(listOf(cutoff("a", 1, 10)), local = emptyList(), pendingIds = setOf("a"))
        )
    }

    @Test
    fun `una lista vacia solo significa que no hay cortes cuando ya cargo`() {
        val starting = CutoffsState()
        assertEquals(false, starting.loaded)
        assertEquals(false, starting.copy(localReady = true).loaded) // falta Firestore
        assertEquals(true, starting.copy(localReady = true, remoteReady = true).loaded)
        assertEquals(true, starting.copy(localReady = true, online = false).loaded) // no hay a quién esperar
        assertEquals(true, starting.copy(localReady = true, cutoffs = listOf(cutoff("a", 1, 10))).loaded)
    }

    @Test
    fun `el id de un corte antiguo depende solo de sus fechas`() {
        assertEquals(encodeCutoff(Cutoff(day(1), day(15))), encodeCutoff(cutoff("otro", 1, 15)))
    }
}
