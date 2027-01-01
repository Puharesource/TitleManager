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
import java.io.File
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertEquals

class AdventureTest {
    @Test
    fun bundledParserMatchesPaper() {
        // Share the portable result types. Load HudText and its relocated dependencies from the actual JAR.
        val parent = object : ClassLoader(javaClass.classLoader) {
            override fun loadClass(name: String): Class<*> {
                if (name.startsWith("dev.tarkan.titlemanager.bukkit.") || name.startsWith("net.kyori.")) {
                    throw ClassNotFoundException(name)
                }
                return super.loadClass(name)
            }
        }
        val jar = File(System.getProperty("hud.plugin")).toURI().toURL()
        URLClassLoader(arrayOf(jar), parent).use { loader ->
            val parse = loader.loadClass(HudText::class.java.name).getMethod("parse", String::class.java)
            for (source in examples.keys) {
                val bundled = parse.invoke(null, source) as dev.tarkan.titlemanager.text.RichText
                assertEquals(HudText.parse(source).runs(), bundled.runs(), source)
            }
        }
    }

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
