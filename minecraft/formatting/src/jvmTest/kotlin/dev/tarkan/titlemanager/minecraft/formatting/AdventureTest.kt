package dev.tarkan.titlemanager.minecraft.formatting

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.text.toPortable
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import kotlin.test.Test
import kotlin.test.assertEquals

class AdventureTest {
    @Test
    fun compareWithAdventureAndTitleManagerVisualTags() {
        for ((source, expected) in examples) {
            val reference = HudText.parse(source)
            assertEquals(expected, reference.toPortable().runs(), "$source -> ${reference.runs()}")
        }
    }
}

class AdventureInsertionTest {
    @Test
    fun compareInsertedComponents() {
        val component = Component.text("<reset>&a", NamedTextColor.BLUE).decoration(TextDecoration.BOLD, false)
        val message = MiniMessage.miniMessage().deserialize(GREETING, Placeholder.component("tm_0", component))
        val reference = HudText.fromAdventureJson(GsonComponentSerializer.gson().serialize(message)).toPortable()
        assertEquals(reference.runs(), MinecraftText.parse(GREETING, values = arrayOf(value)).runs())
    }
}

class LegacyAdventureTest {
    @Test
    fun compareExistingLegacyTranslationsAndAdventureSerializer() {
        for ((source, expected) in legacyExamples) {
            val text = TitleManagerCoreApi.translateLegacyColorCodes(source)
            val reference = LegacyComponentSerializer.legacySection().deserialize(text)
            val json = GsonComponentSerializer.gson().serialize(reference)
            assertEquals(expected, HudText.fromAdventureJson(json).toPortable().runs(), source)
        }
    }
}
