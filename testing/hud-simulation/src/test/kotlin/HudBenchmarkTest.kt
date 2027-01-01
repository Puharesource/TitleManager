package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HudBenchmarkTest {
    @Test
    fun `the shipped workload activates fresh defaults including MiniMessage animations`() {
        BenchmarkWorkload("shipped", 1).run { inputs ->
            fun shipped(path: String) = checkNotNull(javaClass.getResource("/$path")).readText()
            for (file in listOf("config.yml", "placeholders.yml", "sidebar.yml", "player-list.yml", "welcome.yml", "boss-bars.yml", "styles.yml", "icons.yml", "gradients.yml", "announcements.yml", "countdowns.yml", "actionbar.yml")) {
                assertEquals(shipped("DefaultConfigs/$file"), inputs[file])
            }
            for (file in listOf("left-to-right.txt", "right-to-left.txt")) {
                assertEquals(shipped("DefaultAnimations/$file"), inputs["animations/$file"])
            }
        }
    }

    @Test
    fun `comparison workload activation files match the original target reports`() {
        // Raw hudBenchmark SHA-256 values recorded on 4c4dcaaa.
        val expected = mapOf(
            "idle" to "ca478e1a0ea848b8d7bc24ceda9ad6aab9d5bf1e5c843da24b1f9aeaf196c9cb",
            "static" to "e37d730aba9181de1d604e5824f21838d63007b8c58ff0b0271c8ed54b7f8c75",
            "default" to "ca478e1a0ea848b8d7bc24ceda9ad6aab9d5bf1e5c843da24b1f9aeaf196c9cb",
            "heavy" to "60627905285383f95d5af2744e0094e319e9555e2323caa2bccc5a57d0be8b1a",
            "placeholders" to "30a3622db1b4817e9261588f7077069fe3c94e36cce63200fa1f1ff758066359",
        )
        val report = Json.parseToJsonElement(runBenchmark("test", benchmarkWorkloads(1), 1, 2)).jsonObject
        val shipped = report.getValue("shipped").jsonObject
        assertEquals("shipped", shipped.getValue("name").jsonPrimitive.content)
        assertEquals(1, shipped.getValue("players").jsonPrimitive.int)
        assertEquals(2, shipped.getValue("samples").jsonArray.size)
        assertTrue(shipped.getValue("configuration").jsonPrimitive.content !in expected.values)
        assertEquals(
            expected,
            report.getValue("workloads").jsonArray.associate {
                it.jsonObject.getValue("name").jsonPrimitive.content to it.jsonObject.getValue("configuration").jsonPrimitive.content
            },
        )
    }

    @Test
    fun `benchmark validates idle and configured HUDs before sampling with the selected player count`() {
        val workloads = benchmarkWorkloads(2)
        assertEquals(
            mapOf("idle" to 0, "static" to 2, "default" to 2, "heavy" to 2, "placeholders" to 2),
            workloads.associate { it.name to it.players },
        )
        workloads.forEach { it.validate() }
        visibilityWorkload(3).validate()
        BenchmarkWorkload("shipped", 3).validate()
    }

    @Test
    fun `a duplicated static row fails validation before timings can be reported`() {
        val broken = BenchmarkWorkload(
            "static",
            1,
            mapOf(
                "player-list.yml" to "header: Welcome\nfooter: Lobby\n",
                "scoreboard.yml" to "title: Welcome\ncontent: |-\n  News\n  Rules\n  Rules\n",
            ),
        )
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
