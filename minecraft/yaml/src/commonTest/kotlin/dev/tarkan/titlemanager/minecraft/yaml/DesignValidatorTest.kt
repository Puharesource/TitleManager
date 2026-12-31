@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.minecraft.yaml

import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class DesignValidatorTest {
    @Test
    fun `refresh aliases only conflict in the same layout`() {
        fun findings(world: String) = DesignValidator().sidebar {
            YamlReader.sidebar("sidebar.yml", "updateInterval: 1.5s\nenabled: false\nrows: []\nworlds: {arena: {$world}}")
        }
        assertEquals(emptyList(), findings("updateIntervalMilliseconds: 20"))
        val conflict = findings("updateIntervalMilliseconds: 20, updateInterval: 20").single()
        assertEquals("settings.conflict", conflict.code)
        assertEquals("worlds.arena.updateInterval", conflict.location.path)
        assertEquals("Choose either updateInterval or updateIntervalMilliseconds", conflict.correction)
        assertEquals("duration.invalid", findings("updateInterval: 0t").single().code)
    }

    @Test
    fun `a missing nested animation points into the supplied asset`() {
        val validator = DesignValidator().animation("animations/Banner.txt", "[2]Hi\n[4]\${absent}")
        val findings = validator.sidebar { YamlReader.sidebar("shop.yml", "title: '\${banner}'\nrows: []") }
        val error = findings.single { it.code == "animation.missing" }
        assertEquals("SEMANTIC", error.stage.name)
        assertEquals("ERROR", error.severity.name)
        assertEquals("absent", error.context)
        assertEquals("animations/Banner.txt", error.location.name)
        assertEquals(2, error.location.line)
        assertEquals(4, error.location.column)
        assertEquals("Include animations/absent.txt", error.correction)
    }

    @Test
    fun `structural findings retain field coordinates and actionable corrections`() {
        val validator = DesignValidator()
        fun problem(source: String) = validator.sidebar { YamlReader.sidebar("legacy.yml", source) }.single()
        val conflict = problem("rows: []\ncontent: Hi")
        assertEquals("settings.conflict", conflict.code)
        assertEquals("STRUCTURAL", conflict.stage.name)
        assertEquals("legacy.yml", conflict.location.name)
        assertEquals("content", conflict.location.path)
        assertEquals(2, conflict.location.line)
        assertEquals("Choose either content or rows", conflict.correction)
        assertEquals("duration.invalid", problem("updateIntervalMilliseconds: -1").code)
        assertEquals("source.invalid", problem("rows: [").code)
    }

    @Test
    fun `strict expression checks use the selected grammar even in animation files`() {
        val validator = DesignValidator()
            .animation("animations/flag.txt", "[2]Hi\n[4]\${wave::text}\n[3]bad %{name\n[99999999999]wait\n[2]\${ok}\${gone}")
            .animation("animations/ok.txt", "[3]ok")
        fun check() = validator.sidebar { YamlReader.sidebar("sidebar.yml", "title: '\${flag}'\nrows: []") }
            .filter { it.severity.name == "ERROR" }
        val errors = check()
        assertEquals(listOf("expression.malformed", "duration.invalid", "animation.missing"), errors.map { it.code })
        assertEquals(listOf(3, 4, 5), errors.map { it.location.line })
        assertEquals(listOf(8, 1, 9), errors.map { it.location.column })
        validator.grammar(MinecraftGrammar.QUALIFIED)
        assertEquals("wave:text", check().first().context)
    }

    @Test
    fun `only reachable files and selected row alternatives require providers`() {
        val validator = DesignValidator()
            .animation("animations/one.txt", "[2]\${two}")
            .animation("animations/two.txt", "[2]%{balance}")
            .animation("animations/unused.txt", "[2]%{group}")
        val source = """
            enabled: false
            title: '%{money|default:0}'
            rows:
              - {text: Shop, value: '${'$'}{one}', fallback: '%{name}'}
            worlds:
              shop: {enabled: true}
              closed: {title: '%{group}'}
        """.trimIndent()
        fun findings() = validator.sidebar { YamlReader.sidebar("shop.yml", source) }
        val unknown = findings().single { it.stage.name == "LIVE" }
        assertEquals("provider.unknown", unknown.code)
        assertEquals("vault-economy", unknown.context)
        assertEquals("animations/two.txt", unknown.location.name)
        assertEquals("UNCHECKED", unknown.severity.name)
        validator.support("vault-economy", Support(SupportLevel.UNAVAILABLE, "No Vault"))
        assertEquals("provider.unavailable", findings().single { it.severity.name == "ERROR" }.code)
        validator.support("minecraft:sidebar", Support(SupportLevel.FULL, "Sidebar"))
            .support("minecraft:sidebar_values", Support(SupportLevel.UNAVAILABLE, "Use basic scores"))
        val warning = findings().single()
        assertEquals("platform.degraded", warning.code)
        assertEquals("WARNING", warning.severity.name)
        validator.support("minecraft:sidebar", Support(SupportLevel.UNAVAILABLE, "No display"))
        val error = findings().single()
        assertEquals("platform.unavailable", error.code)
        assertEquals("ERROR", error.severity.name)
    }

    @Test
    fun `registered effects do not reinterpret a leading colon in legacy arguments`() {
        val validator = DesignValidator().effect("fx:rain")
        fun errors() = validator.sidebar {
            YamlReader.sidebar("book.yml", "title: '\${fx::rain}'\nrows: []")
        }.filter { it.severity.name == "ERROR" }
        assertEquals("fx", errors().single().context)
        validator.grammar(MinecraftGrammar.QUALIFIED)
        assertEquals(emptyList(), errors())
    }

    @Test
    fun `circular file references identify the closing edge without recursive expansion`() {
        val validator = DesignValidator()
            .animation("animations/one.txt", "[2]\${two}")
            .animation("animations/two.txt", "[2]Hi\n[2]\${one}")
        val error = validator.expressions(emptyList()).single()
        assertEquals("animation.cycle", error.code)
        assertEquals("animations/two.txt", error.location.name)
        assertEquals(2, error.location.line)
    }

    @Test
    fun `a default after another transformation makes the provider optional`() {
        val validator = DesignValidator().support("vault-economy", Support(SupportLevel.UNAVAILABLE, "No Vault"))
        val findings = validator.sidebar { YamlReader.sidebar("shop.yml", "rows: ['%{balance|trim|default:0}']") }
        assertEquals(emptyList(), findings.filter { it.stage.name == "LIVE" })
    }
}
