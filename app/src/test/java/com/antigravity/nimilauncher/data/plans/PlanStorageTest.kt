package com.antigravity.nimilauncher.data.plans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PlanStorageTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val plans = TravelPlans(
        activeId = "p",
        plans = listOf(
            TravelPlan(
                "p",
                "Sur \"2027\" \\ \n ñ \u0001",
                listOf(TravelDay("d", "", listOf(TravelStop("s", "A", -13.1631, -72.545, visited = true)))),
            ),
        ),
    )

    @Test
    fun codecRoundTrips() {
        assertEquals(plans, PlanCodec.decode(PlanCodec.encode(plans)))
        assertEquals(TravelPlans(), PlanCodec.decode(PlanCodec.encode(TravelPlans())))
    }

    private fun withPlaceId(placeId: String?) = TravelPlans(
        activeId = "p",
        plans = listOf(
            TravelPlan("p", "P", listOf(TravelDay("d", "", listOf(TravelStop("s", "A", 1.0, 2.0, false, placeId))))),
        ),
    )

    @Test
    fun codecKeepsPlaceIdsAndReadsFilesWithoutThem() {
        val kept = withPlaceId("ChIJ-abc")
        assertEquals(kept, PlanCodec.decode(PlanCodec.encode(kept)))
        val old = """{"version":1,"activeId":"p","plans":[{"id":"p","name":"P","days":[{"id":"d","title":"",""" +
            """"stops":[{"id":"s","name":"A","lat":1.0,"lon":2.0,"visited":false}]}]}]}"""
        assertEquals(withPlaceId(null), PlanCodec.decode(old))
        assertEquals(old, PlanCodec.encode(withPlaceId(null)))
        assertEquals(withPlaceId(null), PlanCodec.decode(old.replace("false}", "false,\"googlePlaceId\":null}")))
    }

    @Test
    fun codecRejectsBadPlaceIds() {
        val text = PlanCodec.encode(withPlaceId("ID"))
        listOf("5", "\"\"", "\"  \"", "\"${"x".repeat(MAX_PLACE_ID_LENGTH + 1)}\"").forEach {
            assertThrows(it.take(20), IllegalArgumentException::class.java) {
                PlanCodec.decode(text.replace("\"ID\"", it))
            }
        }
    }

    @Test
    fun codecRejectsDamagedDocuments() {
        listOf(
            "",
            "{",
            "[]",
            "{\"version\":2,\"plans\":[]}",
            "{\"version\":1}",
            "[".repeat(100_000),
            PlanCodec.encode(plans).replace("-13.1631", "1000.0"),
            PlanCodec.encode(plans) + "x",
        ).forEach { assertThrows(it.take(40), IllegalArgumentException::class.java) { PlanCodec.decode(it) } }
    }

    @Test
    fun storeSavesReplacesAndReloads() {
        val store = PlanStore(File(folder.root, "plans.json"))
        assertEquals(TravelPlans(), store.load().plans)
        store.save(plans)
        store.save(plans.open("p"))
        assertEquals(plans, store.load().plans)
        assertEquals(listOf("plans.json", "plans.json.bak"), folder.root.list()?.sorted())
    }

    @Test
    fun corruptFileIsKeptAsideAndNotOverwritten() {
        val file = File(folder.root, "plans.json").apply { writeText("{broken") }
        val store = PlanStore(file, now = { 42L })
        val result = store.load()
        assertEquals("plans.corrupt-42.json", result.keptAside)
        assertTrue(result.writable)
        assertFalse(file.exists())
        store.save(plans)
        assertEquals("{broken", File(folder.root, "plans.corrupt-42.json").readText())
        assertNull(store.load().keptAside)
    }

    private val main get() = File(folder.root, "plans.json")
    private val older = plans.open("older")

    /** Two saves leave [plans] in the main file and [older] in the backup. */
    private fun savedTwice(): PlanStore = PlanStore(main, now = { 42L }).apply {
        save(older)
        save(plans)
    }

    @Test
    fun missingMainFileIsRestoredFromTheBackup() {
        val store = savedTwice()
        main.delete()
        val result = store.load()
        assertEquals(older, result.plans)
        assertTrue(result.restored)
        assertTrue(result.writable)
    }

    @Test
    fun damagedMainFileIsKeptAsideAndRestoredFromTheBackup() {
        val store = savedTwice()
        main.writeText("{broken")
        val result = store.load()
        assertEquals(older, result.plans)
        assertTrue(result.restored)
        assertEquals("plans.corrupt-42.json", result.keptAside)
        // The next save must not replace the good backup with nothing.
        store.save(plans)
        assertEquals(older, PlanCodec.decode(File(folder.root, "plans.json.bak").readText()))
    }

    @Test
    fun savingOverADamagedMainFileKeepsTheGoodBackup() {
        val store = savedTwice()
        main.writeText("{broken")
        store.save(plans.open("new"))
        assertEquals(older, PlanCodec.decode(File(folder.root, "plans.json.bak").readText()))
    }

    @Test
    fun unreadableMainFileIsLeftAloneAndReadOnly() {
        val store = savedTwice()
        main.delete()
        main.mkdir()
        val result = store.load()
        assertFalse(result.writable)
        assertNull(result.keptAside)
        assertEquals(older, result.plans)
        assertTrue(main.isDirectory)
    }
}
