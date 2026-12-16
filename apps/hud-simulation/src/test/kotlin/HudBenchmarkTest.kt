package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HudBenchmarkTest {
    @Test
    fun `benchmark validates idle and configured HUDs before sampling with the selected player count`() {
        val workloads = benchmarkWorkloads(2)
        assertEquals(
            mapOf("idle" to 0, "static" to 2, "default" to 2, "heavy" to 2, "placeholders" to 2),
            workloads.associate { it.name to it.players }
        )
        workloads.forEach { it.validate() }
        visibilityWorkload(3).validate()
    }

    @Test
    fun `a duplicated static row fails validation before timings can be reported`() {
        val broken = BenchmarkWorkload("static", 1, mapOf(
            "player-list.yml" to "header: Welcome\nfooter: Lobby\n",
            "scoreboard.yml" to "title: Welcome\ncontent: |-\n  News\n  Rules\n  Rules\n"
        ))
        val failure = assertFailsWith<IllegalStateException> { broken.validate() }
        assertTrue("unexpected HUD for Player1" in failure.message.orEmpty())
    }

    @Test
    fun `raw results identify the run and exclude warmups while keeping each measurement separate`() {
        val report = runBenchmark("test-revision", benchmarkWorkloads(1).filter { it.name == "heavy" }, 1, 2)
        val root = Json.parseToJsonElement(report).jsonObject
        assertEquals("test-revision", root.getValue("revision").jsonPrimitive.content)
        for (field in listOf("server", "jvm", "hardware")) assertTrue(root.getValue(field).jsonPrimitive.content.isNotBlank())
        assertEquals(1, root.getValue("warmups").jsonPrimitive.int)
        assertEquals(60, root.getValue("ticks").jsonPrimitive.int)
        val workload = root.getValue("workloads").jsonArray.single().jsonObject
        assertEquals("heavy", workload.getValue("name").jsonPrimitive.content)
        assertEquals(1, workload.getValue("players").jsonPrimitive.int)
        assertTrue(workload.getValue("configuration").jsonPrimitive.content.isNotBlank())
        val samples = workload.getValue("samples").jsonArray
        assertEquals(2, samples.size)
        for (sample in samples) {
            fun metric(key: String) = sample.jsonObject.getValue(key).jsonPrimitive.long
            assertTrue(metric("mainThreadCpuNanos") in 1..metric("totalCpuNanos"))
            assertTrue(metric("allocatedBytes") > 0)
            metric("retainedBytes")
        }
    }
}
