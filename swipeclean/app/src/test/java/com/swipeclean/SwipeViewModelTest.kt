package com.swipeclean

import com.swipeclean.data.Gallery
import com.swipeclean.data.KeptEntity
import com.swipeclean.data.MediaItem
import com.swipeclean.data.MediaRef
import com.swipeclean.data.Mode
import com.swipeclean.data.PendingEntity
import com.swipeclean.data.Prefs
import com.swipeclean.data.SwipeDao
import com.swipeclean.ui.HISTORY
import com.swipeclean.ui.SwipeViewModel
import com.swipeclean.ui.TRASH_BATCH
import com.swipeclean.util.Access
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class SwipeViewModelTest {

    /** Galería falsa: ids 1..n, los pares son videos. `gone` simula archivos borrados fuera de la app. */
    private class FakeGallery(n: Int) : Gallery {
        val items = (1L..n).map { MediaRef(it, it % 2 == 0L) }
        val gone = mutableSetOf<Long>()
        override suspend fun refs(mode: Mode) = items.filter {
            mode == Mode.MIXED || (mode == Mode.VIDEOS) == it.isVideo
        }
        override suspend fun resolve(ref: MediaRef) =
            if (ref.id in gone) null else MediaItem(ref.id, ref.isVideo, size = 1_000)
    }

    private class FakeDao : SwipeDao {
        val kept = mutableSetOf<Long>()
        val pendingState = MutableStateFlow<List<PendingEntity>>(emptyList())
        override suspend fun keptIds() = kept.toList()
        override suspend fun keep(item: KeptEntity) { kept += item.id }
        override suspend fun unkeep(id: Long) { kept -= id }
        override suspend fun clearKept() = kept.clear()
        override fun pendingFlow() = pendingState
        override suspend fun pending() = pendingState.value
        override suspend fun addPending(item: PendingEntity) {
            pendingState.value = pendingState.value.filter { it.id != item.id } + item
        }
        override suspend fun removePending(ids: List<Long>) {
            pendingState.value = pendingState.value.filter { it.id !in ids }
        }
    }

    private class FakePrefs : Prefs {
        override var mode = Mode.MIXED
        override var soundOn = true
    }

    private lateinit var gallery: FakeGallery
    private lateinit var dao: FakeDao
    private val prefs = FakePrefs()

    private fun vm(n: Int = 30, seed: Int = 7): SwipeViewModel {
        if (!::gallery.isInitialized) gallery = FakeGallery(n)
        return SwipeViewModel(gallery, dao, prefs, Random(seed)).also { it.reload() }
    }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        dao = FakeDao()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun recorre_todo_al_azar_sin_repetir() {
        val vm = vm(n = 40)
        val seen = mutableListOf<Long>()
        while (!vm.state.value.finished) {
            seen += vm.state.value.current!!.id
            vm.swipe(keep = seen.size % 2 == 0)
        }
        assertEquals("sin repeticiones", seen.size, seen.toSet().size)
        assertEquals("todos vistos", gallery.items.map { it.id }.toSet(), seen.toSet())
        assertNotEquals("barajado", seen.sorted(), seen)
        assertEquals(40, vm.state.value.reviewed)
    }

    @Test fun modo_filtra_por_tipo() {
        val vm = vm(n = 10)
        vm.setMode(Mode.VIDEOS)
        assertEquals(5, vm.state.value.total)
        while (!vm.state.value.finished) {
            assertTrue(vm.state.value.current!!.isVideo)
            vm.swipe(keep = true)
        }
        assertEquals(Mode.VIDEOS, prefs.mode)
    }

    @Test fun conservadas_y_pendientes_no_vuelven_a_salir() {
        val first = vm(n = 10)
        repeat(3) { first.swipe(keep = true) }
        repeat(2) { first.swipe(keep = false) }
        val excluded = dao.kept + dao.pendingState.value.map { it.id }

        val second = vm()
        val seen = mutableListOf<Long>()
        while (!second.state.value.finished) {
            seen += second.state.value.current!!.id
            second.swipe(keep = true)
        }
        assertTrue(seen.none { it in excluded })
        assertEquals(5, seen.size)

        second.resetKept()
        assertFalse(second.state.value.finished)
    }

    @Test fun deshacer_revierte_conservar_y_eliminar() {
        val vm = vm()
        val a = vm.state.value.current!!.id
        vm.swipe(keep = true)
        val b = vm.state.value.current!!.id
        vm.swipe(keep = false)
        assertEquals(listOf(b), vm.pending.value.map { it.id })

        vm.undo()
        assertEquals(b, vm.state.value.current!!.id)
        assertTrue(vm.pending.value.isEmpty())
        vm.undo()
        assertEquals(a, vm.state.value.current!!.id)
        assertTrue(dao.kept.isEmpty())
        assertFalse(vm.state.value.canUndo)
        assertEquals(0, vm.state.value.reviewed)
    }

    @Test fun historial_guarda_al_menos_20() {
        val vm = vm(n = 30)
        repeat(25) { vm.swipe(keep = it % 2 == 0) }
        repeat(20) { vm.undo() }
        assertEquals(5, vm.state.value.reviewed)
        assertTrue(HISTORY >= 20)
    }

    @Test fun cancelar_papelera_mantiene_pendientes() {
        val vm = vm()
        repeat(3) { vm.swipe(keep = false) }
        vm.startTrash()
        assertEquals(3, vm.state.value.trashBatch!!.size)
        vm.onTrashResult(accepted = false)
        assertNull(vm.state.value.trashBatch)
        assertEquals(3, vm.pending.value.size)
        assertEquals(0, vm.state.value.sessionTrashed)

        vm.startTrash()
        vm.onTrashResult(accepted = true)
        assertTrue(vm.pending.value.isEmpty())
        assertEquals(3, vm.state.value.sessionTrashed)
        assertEquals(3_000, vm.state.value.sessionTrashedBytes)
        // Lo que ya fue a la papelera no se deshace: el historial lo olvidó.
        assertFalse(vm.state.value.canUndo)
    }

    @Test fun papelera_en_lotes() {
        val vm = vm(n = 600)
        repeat(600) { vm.swipe(keep = false) }
        val sizes = mutableListOf<Int>()
        vm.startTrash()
        while (vm.state.value.trashBatch != null) {
            sizes += vm.state.value.trashBatch!!.size
            vm.onTrashResult(accepted = true)
        }
        assertEquals(listOf(TRASH_BATCH, TRASH_BATCH, 100), sizes)
        assertEquals(600, vm.state.value.sessionTrashed)
    }

    @Test fun archivos_que_ya_no_existen_se_saltan() {
        gallery = FakeGallery(10).apply { gone += setOf(3L, 4L) }
        val vm = vm()
        val seen = mutableListOf<Long>()
        while (!vm.state.value.finished) {
            seen += vm.state.value.current!!.id
            vm.swipe(keep = false)
        }
        assertFalse(3L in seen || 4L in seen)
        assertEquals(8, vm.state.value.total)

        gallery.gone += seen.first() // borrado desde otra app mientras estaba pendiente
        vm.startTrash()
        assertEquals(7, vm.state.value.trashBatch!!.size)
    }

    @Test fun sacar_de_pendientes_lo_devuelve_al_mazo() {
        val vm = vm(n = 2)
        vm.swipe(keep = false)
        vm.swipe(keep = true)
        assertTrue(vm.state.value.finished)
        vm.unmarkPending(vm.pending.value.single())
        assertTrue(vm.pending.value.isEmpty())
        assertFalse(vm.state.value.finished)
    }

    @Test fun avisa_de_pendientes_de_la_sesion_anterior() {
        vm().swipe(keep = false)
        assertEquals(1, vm().state.value.leftoverPending)
    }

    @Test fun girar_pantalla_no_rebaraja() {
        val vm = SwipeViewModel(FakeGallery(20).also { gallery = it }, dao, prefs, Random(1))
        vm.onAccess(Access.FULL)
        vm.swipe(keep = true)
        val current = vm.state.value.current
        vm.onAccess(Access.FULL) // la Activity se recrea y vuelve a avisar del mismo acceso
        assertEquals(current, vm.state.value.current)
        assertTrue(vm.state.value.canUndo)
        vm.onAccess(Access.PARTIAL)
        assertFalse(vm.state.value.canUndo)
    }
}
