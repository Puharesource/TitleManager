@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.minecraft.yaml

import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionField
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionSection
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionSettings
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import kotlin.test.Test
import kotlin.test.assertEquals

class ExtensionSettingsTest {
    @Test
    fun `missing sections stay opaque even when they resemble active text`() {
        val document = """
            enabled: false
            rows: []
            extensions:
              shop:wave:
                title: '${'$'}{absent}'
                list: [null, {color: red}]
        """.trimIndent()
        val sidebar = YamlReader.sidebar("shop.yml", document)
        val finding = DesignValidator().sidebar { sidebar }.single()
        assertEquals("extension.unavailable", finding.code)
        assertEquals("shop:wave", finding.context)
        assertEquals(Severity.WARNING, finding.severity)
        assertEquals("extensions.shop:wave", finding.location.path)
        val sections = sidebar.source.mapping().getValue("extensions").mapping()
        val list = sections.getValue("shop:wave").mapping().getValue("list").sequence()
        assertEquals("red", list[1].mapping().getValue("color").text())
    }

    @Test
    fun `same short name resolves typed settings and completions only in the owning engine`() {
        val engine = AnimationEngine()
        val preview = AnimationEngine()
        val owner = engine.owner()
        val speed = ExtensionField("speed", ExtensionField.Kind.INTEGER, true, "Steps per second")
        val rain = ExtensionSection("sky:wave", listOf(speed)) { it.mapping().getValue("speed").integer() }
        val snow = ExtensionSection("ice:wave", emptyList()) { "slow" }
        rain.register(owner)
        snow.register(engine.owner())
        val source = YamlReader.read("weather.yml", "extensions: {'sky:wave': {speed: 2}, 'ice:wave': {}}")
        val settings = ExtensionSettings(source, engine)
        assertEquals(2, settings[rain])
        assertEquals("slow", settings[snow])
        assertEquals("Steps per second", ExtensionSettings.schema(engine).getValue("sky:wave").single().description)
        assertEquals(2, ExtensionSettings(source, preview).diagnostics.size)
        owner.close()
        assertEquals(setOf("ice:wave"), ExtensionSettings.schema(engine).keys)
        assertEquals("sky:wave", ExtensionSettings(source, engine).diagnostics.single().context)
    }

    @Test
    fun `reopening validates declared fields before running provider rules`() {
        val engine = AnimationEngine()
        fun inspect(fields: String) = DesignValidator(engine).sidebar {
            YamlReader.sidebar("shop.yml", "enabled: false\nrows: []\nextensions:\n  shop:wave: {$fields}")
        }
        assertEquals("extension.unavailable", inspect("speed: -1").single().code)
        val speed = ExtensionField("speed", ExtensionField.Kind.INTEGER, true, "Steps per second")
        ExtensionSection("shop:wave", listOf(speed)) {
            val value = it.mapping().getValue("speed")
            if (value.integer() < 1) value.fail("shop.slow", "Speed must be positive", "Use 1")
            value.integer()
        }.register(engine.owner())
        val extra = inspect("speed: 1, typo: false").single()
        assertEquals(Severity.ERROR, extra.severity)
        assertEquals("extensions.shop:wave.typo", extra.location.path)
        assertEquals(4, extra.location.line)
        assertEquals("source.invalid", inspect("").single().code)
        assertEquals("source.invalid", inspect("speed: true").single().code)
        assertEquals("shop.slow", inspect("speed: -1").single().code)
        assertEquals(emptyList(), inspect("speed: 2"))
    }

    @Test
    fun `section registration cannot shadow shorthand or select the expression grammar`() {
        val engine = AnimationEngine()
        val builtin = engine.effect("typewriter")
        val owner = engine.owner()
        owner.effect("sky:typewriter", checkNotNull(builtin), "wave")
        ExtensionSection("sky:typewriter", emptyList()) { Unit }.register(owner)
        val validator = DesignValidator(engine)
        fun errors(id: String) = validator.sidebar {
            YamlReader.sidebar("book.yml", "title: '\${sky::typewriter}'\nrows: []\nextensions: {'$id': {}}")
        }.filter { it.severity == Severity.ERROR }
        assertEquals("sky", errors("sky:typewriter").single().context)
        validator.grammar(MinecraftGrammar.QUALIFIED)
        assertEquals(emptyList(), errors("sky:typewriter"))
        for (alias in listOf("wave", "typewriter", "threadPoolSize", "sky::typewriter")) {
            assertEquals("source.invalid", errors(alias).single().code)
        }
        assertEquals(builtin, engine.effect("typewriter"))
        assertEquals(builtin, engine.effect("wave"))
        owner.close()
        assertEquals("sky:typewriter", errors("sky:typewriter").single().context)
    }
}
