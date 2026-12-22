package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarLine
import dev.tarkan.titlemanager.minecraft.hud.sidebar.literal

private val commonFields = setOf("enabled", "updateIntervalMilliseconds", "title", "content", "rows", "showScores", "scoreStyle")
private val mainFields = commonFields + setOf("schemaVersion", "configVersion", "textFormat", "worlds", "extensions")
private val worldFields = commonFields + "inheritScoreStyle"
private val rowFields = setOf("text", "value", "showScore", "scoreStyle", "fallback")

/** Compile each authored field once. Defaults and empty labels can have no location. */
fun interface ContentCompiler {
    fun compile(source: String, mode: TextMode, location: SourceLocation?): Content
}

/** Parse the formatted score sample with the host's named styles, before checking for visible text. */
fun interface ScoreStyleParser {
    fun parse(sample: String, mode: TextMode): RichText
}

private val defaultParser = ScoreStyleParser { sample, mode -> MinecraftText.parse(sample, mode) }

class SidebarSource(val source: SourceValue) {
    private val fields = source.mapping(mainFields)
    val configVersion = fields["configVersion"]?.integer()
    val schemaVersion = fields["schemaVersion"]?.let {
        val version = it.integer()
        if (version != 1) it.fail("Unsupported schemaVersion $version. Expected 1.")
        version
    }
    val textFormat = fields["textFormat"]?.let { mode ->
        TextMode.entries.find { it.name.lowercase() == mode.text() } ?: mode.fail("Expected legacy, mixed or minimessage")
    }
    val main = SidebarSettings(fields)
    val worlds = fields["worlds"]?.mapping()?.mapValues { SidebarSettings(it.value.mapping(worldFields)) }

    fun resolve() = resolve(TextMode.LEGACY)

    fun resolve(global: TextMode) = resolve(global) { text, mode, _ -> literal(MinecraftText.parse(text, mode)) }

    fun resolve(global: TextMode, compiler: ContentCompiler) = resolve(global, compiler, defaultParser)

    fun resolve(global: TextMode, compiler: ContentCompiler, parser: ScoreStyleParser): ResolvedSidebars {
        val mode = textFormat ?: global
        val root = ResolvedSidebar(main, null, mode, compiler, parser)
        val parent = root.takeIf { main.rows != null }
        val overrides = worlds?.mapValues { ResolvedSidebar(it.value, parent, mode, compiler, parser) }
            ?: if (parent == null) mapOf("world_nether" to ResolvedSidebar(SidebarSettings(emptyMap()), null, mode, compiler, parser)) else emptyMap()
        return ResolvedSidebars(root, overrides)
    }
}

class SidebarSettings internal constructor(private val fields: Map<String, SourceValue>) {
    val enabled = fields["enabled"]?.boolean()
    val updateIntervalMilliseconds = fields["updateIntervalMilliseconds"]?.long()
    val title = fields["title"]?.text()
    val content = fields["content"]?.text()
    val rows = fields["rows"]?.sequence()?.map(::SidebarRowSource)
    val showScores = fields["showScores"]?.boolean()
    val inheritScoreStyle = fields["inheritScoreStyle"]?.boolean()
    val scoreStyle = fields["scoreStyle"]?.text()

    internal fun location(key: String) = fields[key]?.location
    internal fun style(mode: TextMode, parser: ScoreStyleParser) = fields["scoreStyle"]?.scoreStyle(mode, parser)

    init {
        if (content != null && rows != null) fields.getValue("content").fail("settings.conflict", "Choose either content or rows", "Choose either content or rows")
        if (updateIntervalMilliseconds != null && updateIntervalMilliseconds <= 0) {
            fields.getValue("updateIntervalMilliseconds").fail("duration.invalid", "Expected a positive interval in milliseconds", "Use a whole number above zero")
        }
        val count = rows?.size ?: content?.lines()?.size ?: 0
        if (count > SidebarDefinition.MAX_ROWS) {
            val field = if (rows == null) "content" else "rows"
            fields.getValue(field).fail("sidebar.limit", "Configured scoreboard has $count lines, maximum ${SidebarDefinition.MAX_ROWS}.", null)
        }
    }
}

class SidebarRowSource internal constructor(source: SourceValue) {
    private val fields = if (source is SourceValue.Scalar) mapOf("text" to source) else source.mapping(rowFields)
    val text = fields["text"]?.text()
    val value = fields["value"]?.text()
    val showScore = fields["showScore"]?.boolean()
    val scoreStyle = fields["scoreStyle"]?.text()
    val fallback = fields["fallback"]?.text()

    internal fun line(mode: TextMode, compiler: ContentCompiler, parser: ScoreStyleParser) = SidebarLine(
        compiler.compile(text.orEmpty(), mode, fields["text"]?.location),
        value?.let { compiler.compile(it, mode, fields["value"]?.location) },
        showScore,
        fields["scoreStyle"]?.scoreStyle(mode, parser),
        fallback?.let { compiler.compile(it, mode, fields["fallback"]?.location) },
    )
}

class ResolvedSidebars internal constructor(val main: ResolvedSidebar, val worlds: Map<String, ResolvedSidebar>)

class ResolvedSidebar internal constructor(settings: SidebarSettings, parent: ResolvedSidebar?, val mode: TextMode, compiler: ContentCompiler, parser: ScoreStyleParser) {
    val enabled: Boolean = settings.enabled ?: parent?.enabled ?: true
    val updateIntervalMilliseconds: Long = settings.updateIntervalMilliseconds ?: parent?.updateIntervalMilliseconds ?: 50L
    val title: String = settings.title ?: parent?.title ?: "\${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}"
    val rows: List<SidebarRowSource>? = settings.rows ?: parent?.rows?.takeIf { settings.content == null }
    val showScores: Boolean = settings.showScores ?: parent?.showScores ?: (rows == null)

    val content: String = settings.content ?: defaultContent
    val scoreStyleSource: String? = settings.scoreStyle ?: parent?.scoreStyleSource?.takeUnless { settings.inheritScoreStyle == false }
    val scoreStyle: RichStyle? = settings.style(mode, parser) ?: parent?.scoreStyle?.takeUnless { settings.inheritScoreStyle == false }
    private val heading: Content = parent?.heading?.takeIf { settings.title == null }
        ?: compiler.compile(title, mode, settings.location("title"))
    private val lines: List<SidebarLine> = when {
        rows == null -> content.lines().map {
            SidebarLine(compiler.compile(it, mode, settings.location("content")))
        }

        settings.rows != null -> rows.map { it.line(mode, compiler, parser) }

        else -> checkNotNull(parent).lines
    }

    val lineCount get() = lines.size

    /** Inspect every compiled alternative in authored order, including unused fallbacks. */
    fun line(index: Int): SidebarLine = lines[index]

    val definition: SidebarDefinition = run {
        val builder = if (rows == null) SidebarDefinition.legacyBuilder() else SidebarDefinition.builder()
        builder.heading(heading).showScores(showScores)
        scoreStyle?.let(builder::scoreStyle)
        lines.forEach(builder::row)
        builder.build()
    }
}

private val rgb = Regex("""%\{(?:color|colour|c):#([0-9a-fA-F]{6})\}""")

fun SourceValue.scoreStyle(mode: TextMode, parser: ScoreStyleParser): RichStyle {
    val codes = rgb.replace(text()) { match -> "§x" + match.groupValues[1].map { "§$it" }.joinToString("") }
    val run = try {
        parser.parse(codes + "0", mode).runs().singleOrNull()
    } catch (failure: IllegalArgumentException) {
        throw SourceException(location, failure.message ?: "Invalid scoreStyle", failure)
    }
    if (run == null || run.plainText() != "0") fail("Expected only formatting in scoreStyle. Use value for visible text.")
    return run.style
}

private val defaultContent = """
    &b&m----------------------------------
    &b> &3&lPlayer Name:
    &b%{name}
    &r
    &b> &3&lOnline:
    &b%{online} players
    &r&r
    &b> &3&lServer Time:
    &b%{server-time}
    &b&m----------------------------------&r
""".trimIndent()
