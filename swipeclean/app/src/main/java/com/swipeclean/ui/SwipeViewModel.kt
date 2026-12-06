package com.swipeclean.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.swipeclean.data.Gallery
import com.swipeclean.data.KeptEntity
import com.swipeclean.data.MediaItem
import com.swipeclean.data.MediaRef
import com.swipeclean.data.Mode
import com.swipeclean.data.PendingEntity
import com.swipeclean.data.Prefs
import com.swipeclean.data.SwipeDao
import com.swipeclean.util.Access
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/** Máximo de URIs por solicitud de papelera: evita superar el límite de transacción de Binder. */
const val TRASH_BATCH = 250

/** Acciones que se pueden deshacer (el enunciado pide al menos 20). */
const val HISTORY = 50

data class UiState(
    val loading: Boolean = true,
    val mode: Mode = Mode.MIXED,
    val current: MediaItem? = null,
    val next: MediaItem? = null,
    val reviewed: Int = 0,
    val total: Int = 0,
    val canUndo: Boolean = false,
    val soundOn: Boolean = true,
    val sessionKept: Int = 0,
    val sessionTrashed: Int = 0,
    val sessionTrashedBytes: Long = 0,
    /** Pendientes que quedaron de una sesión anterior (aviso al abrir). */
    val leftoverPending: Int = 0,
    /** Lote que la UI debe enviar ahora a createTrashRequest, o null. */
    val trashBatch: List<PendingEntity>? = null,
    val message: String? = null,
) {
    val finished get() = !loading && current == null
}

class SwipeViewModel(
    private val gallery: Gallery,
    private val dao: SwipeDao,
    private val prefs: Prefs,
    private val random: Random = Random.Default,
) : ViewModel() {

    private val _state = MutableStateFlow(UiState(mode = prefs.mode, soundOn = prefs.soundOn))
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Lista viva de pendientes (Room), para el contador de MB y la pantalla de revisión. */
    val pending: StateFlow<List<PendingEntity>> =
        dao.pendingFlow().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private data class Action(val item: MediaItem, val kept: Boolean)

    // Mazo barajado de lo que queda por revisar: [0] es la tarjeta actual, [1] la siguiente.
    private val remaining = ArrayList<MediaRef>()
    private val history = ArrayDeque<Action>()
    private var total = 0
    private var firstLoad = true

    // Todas las operaciones pasan por aquí, en orden, para que un gesto rápido no pise una carga.
    private val mutex = Mutex()
    private fun op(block: suspend () -> Unit) = viewModelScope.launch {
        mutex.withLock {
            block()
            publish()
        }
    }

    private var loadedAccess: Access? = null

    /**
     * Carga la galería cuando cambia el nivel de acceso. Girar la pantalla no recarga (se perdería
     * el orden y el historial); [force] sirve tras una nueva selección parcial de fotos.
     */
    fun onAccess(access: Access, force: Boolean = false) {
        if (access == Access.NONE || (!force && access == loadedAccess)) return
        loadedAccess = access
        reload()
    }

    fun reload() = op {
        // Quita de pendientes los archivos que ya no existen (borrados desde otra app).
        val gone = dao.pending().filter { gallery.resolve(MediaRef(it.id, it.isVideo)) == null }
        if (gone.isNotEmpty()) dao.removePending(gone.map { it.id })
        if (firstLoad) {
            firstLoad = false
            _state.update { it.copy(leftoverPending = dao.pending().size) }
        }
        rebuild()
    }

    fun setMode(mode: Mode) = op {
        if (mode == _state.value.mode) return@op
        prefs.mode = mode
        _state.update { it.copy(mode = mode) }
        rebuild()
    }

    fun swipe(keep: Boolean) = op {
        val item = front(0) ?: return@op
        remaining.removeAt(0)
        if (keep) {
            dao.keep(KeptEntity(item.id))
            _state.update { it.copy(sessionKept = it.sessionKept + 1) }
        } else {
            dao.addPending(PendingEntity(item.id, item.isVideo, item.size))
        }
        history.addLast(Action(item, keep))
        if (history.size > HISTORY) history.removeFirst()
    }

    fun undo() = op {
        val last = history.removeLastOrNull() ?: return@op
        if (last.kept) {
            dao.unkeep(last.item.id)
            _state.update { it.copy(sessionKept = it.sessionKept - 1) }
        } else {
            dao.removePending(listOf(last.item.id))
        }
        remaining.add(0, MediaRef(last.item.id, last.item.isVideo))
    }

    /** Desde la revisión: el archivo deja de estar pendiente y vuelve al mazo para decidir otra vez. */
    fun unmarkPending(p: PendingEntity) = op {
        dao.removePending(listOf(p.id))
        history.removeAll { it.item.id == p.id }
        val m = _state.value.mode
        if ((m == Mode.MIXED || (m == Mode.VIDEOS) == p.isVideo) && remaining.none { it.id == p.id }) {
            remaining += MediaRef(p.id, p.isVideo)
        }
    }

    /** Prepara el primer lote. La UI lanza la solicitud del sistema y llama a [onTrashResult]. */
    fun startTrash() = op {
        val all = dao.pending()
        // createTrashRequest falla con URIs que ya no existen: se descartan antes.
        val gone = all.filter { gallery.resolve(MediaRef(it.id, it.isVideo)) == null }
        if (gone.isNotEmpty()) dao.removePending(gone.map { it.id })
        val batch = (all - gone.toSet()).take(TRASH_BATCH)
        _state.update { it.copy(trashBatch = batch.ifEmpty { null }) }
    }

    fun onTrashResult(accepted: Boolean) = op {
        val batch = _state.value.trashBatch ?: return@op
        if (!accepted) {
            // Cancelado: nada se borra y todo sigue pendiente.
            _state.update { it.copy(trashBatch = null, message = "Cancelado. Los archivos siguen pendientes.") }
            return@op
        }
        val ids = batch.map { it.id }.toSet()
        dao.removePending(ids.toList())
        // Lo que ya está en la papelera no se puede deshacer desde aquí.
        history.removeAll { !it.kept && it.item.id in ids }
        val next = dao.pending().take(TRASH_BATCH)
        _state.update {
            it.copy(
                sessionTrashed = it.sessionTrashed + batch.size,
                sessionTrashedBytes = it.sessionTrashedBytes + batch.sumOf { p -> p.size },
                trashBatch = next.ifEmpty { null },
                message = if (next.isEmpty()) "Enviado a la papelera. Puedes recuperarlo ~30 días desde tu galería." else null,
            )
        }
    }

    fun resetKept() = op {
        dao.clearKept()
        rebuild()
        _state.update { it.copy(message = "Se reiniciaron los archivos conservados.") }
    }

    fun setSound(on: Boolean) {
        prefs.soundOn = on
        _state.update { it.copy(soundOn = on) }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
    fun leftoverShown() = _state.update { it.copy(leftoverPending = 0) }

    private suspend fun rebuild() {
        _state.update { it.copy(loading = true) }
        val all = gallery.refs(_state.value.mode)
        val skip = dao.keptIds().toHashSet().apply { dao.pending().forEach { add(it.id) } }
        total = all.size
        remaining.clear()
        remaining += all.filter { it.id !in skip }.shuffled(random)
        // El historial apunta a otro mazo: al cambiar de modo deja de tener sentido.
        history.clear()
    }

    /** Devuelve el archivo en la posición [i], saltando (y descontando) los que ya no existen. */
    private suspend fun front(i: Int): MediaItem? {
        while (remaining.size > i) {
            gallery.resolve(remaining[i])?.let { return it }
            remaining.removeAt(i)
            total--
        }
        return null
    }

    private suspend fun publish() {
        val current = front(0)
        val next = front(1)
        _state.update {
            it.copy(
                loading = false,
                current = current,
                next = next,
                total = total,
                reviewed = total - remaining.size,
                canUndo = history.isNotEmpty(),
            )
        }
    }
}
