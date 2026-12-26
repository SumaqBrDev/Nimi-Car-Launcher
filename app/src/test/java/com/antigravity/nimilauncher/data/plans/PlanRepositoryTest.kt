package com.antigravity.nimilauncher.data.plans

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.coroutines.CoroutineContext

class PlanRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Runs nothing until asked, so a test controls when coroutines and file access happen. */
    private class QueueDispatcher : CoroutineDispatcher() {
        private val queue = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue.addLast(block)
        }

        fun drain() {
            while (queue.isNotEmpty()) queue.removeFirst().run()
        }

        fun runNewest(): Boolean = queue.removeLastOrNull()?.also { it.run() } != null
    }

    private val main = QueueDispatcher()
    private val disk = QueueDispatcher()

    /**
     * Runs everything. Pending file access completes newest first, the worst order a thread pool could
     * choose, so overlapping loads or saves would lose changes.
     */
    private fun drain() {
        do main.drain() while (disk.runNewest())
    }

    private val file get() = File(folder.root, "plans.json")
    private val store get() = PlanStore(file)

    private fun repository() = PlanRepository(store, CoroutineScope(main), disk)

    private fun plan(id: String) = TravelPlan(id, id)

    private fun stored() = store.load().plans.plans.map { it.id }

    @Test
    fun editBeforeLoadIsAppliedOnTopOfTheStoredPlans() {
        store.save(TravelPlans().add(plan("old")))
        val repository = repository()
        repository.update { it.add(plan("a")) }
        repository.update { it.add(plan("b")) }
        // Both edits are queued while the file is still being read.
        main.drain()
        assertFalse(repository.state.value.loaded)
        drain()
        assertEquals(listOf("old", "a", "b"), stored())
    }

    @Test
    fun changesAreWrittenInTheOrderTheyWereMade() {
        val repository = repository()
        drain()
        repository.update { it.add(plan("a")) }
        repository.update { it.add(plan("b")) }
        repository.update { it.delete("a") }
        drain()
        assertEquals(listOf("b"), stored())
    }

    @Test
    fun failedSaveStaysVisibleUntilARetryWorks() {
        val repository = repository()
        drain()
        // A directory in place of the temporary file makes every write fail.
        val blocker = File(folder.root, "plans.json.tmp").apply { mkdir() }
        repository.update { it.add(plan("a")) }
        drain()
        repository.clearNotices()
        assertTrue(repository.state.value.saveFailed)
        blocker.delete()
        repository.retry()
        drain()
        assertFalse(repository.state.value.saveFailed)
        assertEquals(listOf("a"), stored())
    }

    @Test
    fun unreadableFileRefusesChangesUntilARetryReadsIt() {
        file.mkdir()
        val repository = repository()
        repository.update { it.add(plan("a")) }
        drain()
        assertTrue(repository.state.value.readOnly)
        assertTrue(repository.state.value.plans.plans.isEmpty())
        file.delete()
        store.save(TravelPlans().add(plan("old")))
        repository.retry()
        drain()
        assertFalse(repository.state.value.readOnly)
        assertEquals(listOf("old"), repository.state.value.plans.plans.map { it.id })
    }
}
