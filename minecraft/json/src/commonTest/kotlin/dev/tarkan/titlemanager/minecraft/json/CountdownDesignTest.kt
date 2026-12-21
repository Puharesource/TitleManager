package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class CountdownDesignTest {
    @Test
    fun labelsAndMilestonesKeepTheChosenClock() {
        val sources = listOf(
            YamlReader.read("events.yml", "countdowns: {race: {duration: 40, format: compact, milestones: {20t: end}}}"),
            JsonReader.read("events.json", """{"countdowns":{"race":{"duration":40,"format":"compact","milestones":{"20t":"end"}}}}"""),
        )
        for (source in sources) {
            val clock = object : CountdownClock {
                override var serverTicks = 0L
                override var elapsedMillis = 0L
                override val epochMillis = 0L
            }
            val race = CountdownSource(source).resolve().definitions.getValue("race")
            assertEquals(TitleManagerDuration.ticks(20), race.milestones.keys.single())
            val timer = race.timing.create(clock)
            timer.start()
            clock.serverTicks = 20
            clock.elapsedMillis = 2500
            assertEquals("1s", race.remainingText(timer.snapshot()))
        }
    }
}
