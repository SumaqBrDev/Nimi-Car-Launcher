package com.antigravity.nimilauncher.data.plans

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Plans as shown by the UI, with the storage problems the user has to know about. While [readOnly]
 * the stored file could not be read and changes are refused; [saveFailed] lasts until a save works.
 */
data class PlansState(
    val loaded: Boolean = false,
    val plans: TravelPlans = TravelPlans(),
    val keptAside: String? = null,
    val restored: Boolean = false,
    val readOnly: Boolean = false,
    val saveFailed: Boolean = false,
)

/**
 * Process-wide owner of the travel plans. Every change is applied after the file was read and is
 * written immediately, one at a time, because a head unit can lose power at any moment.
 */
class PlanRepository(
    private val store: PlanStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(PlansState())
    val state: StateFlow<PlansState> = _state.asStateFlow()

    init {
        scope.launch { mutex.withLock { ensureLoaded() } }
    }

    /** Applies [transform] and persists the result in the application scope. */
    fun update(transform: (TravelPlans) -> TravelPlans) {
        scope.launch {
            mutex.withLock {
                ensureLoaded()
                val current = _state.value
                if (current.readOnly) return@withLock
                val next = transform(current.plans)
                if (next == current.plans) return@withLock
                _state.update { it.copy(plans = next) }
                persist(next)
            }
        }
    }

    /** Tries again what failed: reading the file when read-only, otherwise saving the current plans. */
    fun retry() {
        scope.launch {
            mutex.withLock {
                ensureLoaded()
                if (_state.value.readOnly) load() else persist(_state.value.plans)
            }
        }
    }

    /** Hides the one-off notices about the last load; ongoing problems stay. */
    fun clearNotices() {
        _state.update { it.copy(keptAside = null, restored = false) }
    }

    private suspend fun persist(plans: TravelPlans) {
        val saved = withContext(io) {
            try {
                store.save(plans)
                true
            } catch (_: IOException) {
                false
            }
        }
        _state.update { it.copy(saveFailed = !saved) }
    }

    private suspend fun ensureLoaded() {
        if (!_state.value.loaded) load()
    }

    private suspend fun load() {
        val result = withContext(io) { store.load() }
        _state.value = PlansState(
            loaded = true,
            plans = result.plans,
            keptAside = result.keptAside,
            restored = result.restored,
            readOnly = !result.writable,
        )
    }
}
