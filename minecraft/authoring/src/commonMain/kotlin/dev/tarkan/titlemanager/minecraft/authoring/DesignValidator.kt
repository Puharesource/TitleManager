package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Expression
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.expressions.LocatedExpression
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.hud.sidebar.Sidebars
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel

/** Replace the default live checks when the host resolves its own aliases and transformations. */
@ExperimentalTitleManagerApi
fun interface ProviderChecks {
    fun check(reachable: List<SourceValue.Scalar>): List<Diagnostic>
}

@ExperimentalTitleManagerApi
fun interface SidebarReader {
    fun read(): SidebarSource
}

/** A host supplies document contents. Names are used for identification only. */
@OptIn(ExperimentalTitleManagerApi::class)
class DesignValidator(private val engine: AnimationEngine?) {
    constructor() : this(null)

    private val animations = mutableMapOf<String, List<SourceValue.Scalar>>()
    private val effects = builtinEffects.toMutableSet()
    private val evidence = mutableMapOf<String, Support>()
    private var providers: ProviderChecks? = null
    private var grammar = MinecraftGrammar.LEGACY

    /** Register a compiled effect by canonical identifier, for example "fx:rain". */
    fun effect(id: String) = apply { effects.add(id.lowercase()) }

    @ExperimentalTitleManagerApi
    fun providers(value: ProviderChecks) = apply { providers = value }

    fun support(name: String, value: Support) = apply { evidence[name] = value }

    private fun evidence(name: String) = evidence[name] ?: Support(SupportLevel.UNKNOWN, "Verify $name on the server.")

    fun grammar(value: MinecraftGrammar) = apply { grammar = value }

    fun animation(name: String, source: String) = apply {
        val id = name.substringAfterLast('/').removeSuffix(".txt").lowercase()
        animations[id] = source.lines().mapIndexed { index, text ->
            SourceValue.Scalar(SourceLocation(name, "frame ${index + 1}", index + 1, 1), text)
        }
    }

    @ExperimentalTitleManagerApi
    fun sidebar(reader: SidebarReader): List<Diagnostic> = buildList {
        try {
            val source = reader.read()
            addAll(ExtensionSettings(source.source, engine).diagnostics)
            val fields = mutableListOf<SourceValue.Scalar>()
            val active = mutableSetOf<SourceValue.Scalar>()
            val frame = AnimationFrame(RichText(""), null)
            val layout = source.resolve(TextMode.LEGACY) { text, _, at ->
                val field = at?.let { SourceValue.Scalar(it, text) }
                if (field != null) fields.add(field)
                Content { _, _ ->
                    if (field != null) active.add(field)
                    frame
                }
            }
            val enabled = (listOf(layout.main) + layout.worlds.values).filter { it.enabled }
            if (enabled.isNotEmpty()) checkPlatform(enabled, source.source.location)
            inspect(fields, active)
        } catch (failure: SourceException) {
            add(failure.diagnostic)
        }
    }

    private fun MutableList<Diagnostic>.checkPlatform(layouts: List<ResolvedSidebar>, at: SourceLocation) {
        val delivery = evidence(Sidebars.delivery.name)
        requirement(Stage.PLATFORM, Sidebars.delivery.name, delivery, at)?.let { add(it) }
        if (delivery.level == SupportLevel.UNAVAILABLE) return

        // Ask the Definition which fields would be displayed. No live values or animations run.
        val inputs = Placeholders<Unit>().evaluate(Unit)
        val values = evidence(Sidebars.customValues.name)
        var fallback: String? = null
        for (board in layouts) {
            if (values.level == SupportLevel.FULL || values.level == SupportLevel.UNKNOWN) {
                board.definition.frameAt(0, inputs, true)
            }
            if (values.level != SupportLevel.FULL) {
                fallback = board.definition.frameAt(0, inputs, false).warning ?: fallback
            }
        }
        if (fallback == null) return
        val level = if (values.level == SupportLevel.UNKNOWN) values.level else SupportLevel.DEGRADED
        val support = Support(level, "$fallback ${values.reason}")
        requirement(Stage.PLATFORM, Sidebars.customValues.name, support, at)?.let { add(it) }
    }

    /** Other readers can supply a list of enabled text fields with their original locations. */
    fun expressions(fields: List<SourceValue.Scalar>): List<Diagnostic> = buildList { inspect(fields, fields) }

    private fun MutableList<Diagnostic>.inspect(fields: List<SourceValue.Scalar>, active: Collection<SourceValue.Scalar>) {
        val references = mutableMapOf<SourceValue.Scalar, List<String>>()
        val reachable = mutableListOf<SourceValue.Scalar>()
        val requirements = mutableMapOf<SourceValue.Scalar, List<String>>()
        fun collect(field: SourceValue.Scalar, frame: Boolean) {
            val parts = grammar.located(field.value)
            checkSyntax(field, frame, parts)
            references[field] = parts.mapNotNull { (it.expression as? AnimationCall)?.id?.lowercase() }
            if (providers == null) requirements[field] = parts.mapNotNull { (it.expression as? Variable)?.let(::provider) }.distinct()
        }
        for (field in fields) collect(field, false)
        for (frames in animations.values) frames.forEach { collect(it, true) }
        addAll(cycles(animations, references))
        val pending = ArrayDeque(active)
        val seen = mutableSetOf<String>()
        while (pending.isNotEmpty()) {
            val field = pending.removeFirst()
            reachable.add(field)
            for (provider in requirements[field].orEmpty()) {
                requirement(Stage.LIVE, provider, evidence(provider), field.location)?.let { add(it) }
            }
            for (id in references.getValue(field)) {
                if (seen.add(id)) pending.addAll(animations[id].orEmpty())
            }
        }
        providers?.let { addAll(it.check(reachable)) }
    }

    private fun MutableList<Diagnostic>.checkSyntax(field: SourceValue.Scalar, frame: Boolean, parts: List<LocatedExpression>) {
        val location = field.location
        fun at(offset: Int) = if (frame) SourceLocation(location.name, location.path, location.line, offset + 1) else location
        if (frame) timingProblem(field)?.let { add(it) }
        for (part in parts) {
            val value = part.expression
            val offset = malformedOffset(value)
            if (offset != null) {
                val message = "Malformed expression. Check the name and closing brace."
                add(error("expression.malformed", at(part.offset + offset), field.location.path, message, "Use %{name} or \${animation}"))
            } else if (value is AnimationCall) {
                val id = value.id.lowercase()
                if (id in animations || id in effects || engine?.effect(id) != null) continue
                val correction = "Include animations/${value.id}.txt"
                add(error("animation.missing", at(part.offset), value.id, "Missing animation '${value.id}'. $correction", correction))
            }
        }
    }
}

private fun error(code: String, at: SourceLocation, context: String, message: String, correction: String) = Diagnostic(code, Stage.SEMANTIC, Severity.ERROR, at, context, message, correction)

private fun malformedOffset(value: Expression): Int? = when (value) {
    is Literal -> opening.find(value.text)?.range?.first
    is Variable -> malformed(value.id)
    is AnimationCall -> malformed(value.id)
    else -> null
}

private fun malformed(id: String) = 0.takeIf { id.isBlank() || opening.containsMatchIn(id) || id.endsWith(':') }

private val opening = Regex("""[$%]\{""")
private val timing = Regex("""^\[(-?\d+(?:;-?\d+)*)\]""")

private fun timingProblem(field: SourceValue.Scalar): Diagnostic? {
    val prefix = timing.find(field.value)?.groupValues?.get(1) ?: return null
    val values = prefix.split(';')
    if ((values.size == 1 || values.size == 3) && values.all { (it.toUIntOrNull() ?: UInt.MAX_VALUE) <= UInt.MAX_VALUE / 50u }) return null
    val message = "Expected one or three non-negative tick durations that fit in milliseconds."
    return error("duration.invalid", field.location, prefix, message, "Use [stay] or [fadeIn;stay;fadeOut]")
}

private val builtinEffects = setOf(
    "countdown", "text_write", "text_delete", "marquee", "shine", "cycle", "gradient", "cgradient",
    "typewriter", "scramble", "split", "dissolve", "morph", "flipboard", "glitch", "bounce", "words",
    "decode", "flare", "aurora", "wave", "pulse", "sparkle", "comet", "embers", "ripple", "heartbeat",
    "lightning", "counter", "odometer", "progress", "equalizer", "radar", "roulette", "transfer", "spinner",
    "ticker", "timer", "enchanting", "mining", "regen", "shuffle", "projectile", "loot", "motion",
)

private val fallback = Regex("""(?:^|[^\\])(?:\\\\)*\|default:""")

private fun provider(variable: Variable): String? {
    if (variable.id.endsWith("|default") || fallback.containsMatchIn(variable.data.orEmpty())) return null
    return when (variable.id.substringBefore('|').lowercase().removePrefix("builtin:")) {
        "balance", "money" -> "vault-economy"
        "group", "group-name" -> "vault-groups"
        "server-name", "server", "bungeecord-online", "bungeecord-online-players" -> "bungeecord"
        "papi" -> "placeholderapi"
        else -> null
    }
}

// Use an explicit stack so a long chain of animation files cannot overflow the host stack.
private fun cycles(
    files: Map<String, List<SourceValue.Scalar>>,
    references: Map<SourceValue.Scalar, List<String>>,
): List<Diagnostic> = buildList {
    val visited = mutableSetOf<String>()
    val path = mutableSetOf<String>()
    val stack = ArrayDeque<Pair<String, Iterator<Pair<String, SourceLocation>>>>()
    fun enter(id: String) {
        visited.add(id)
        path.add(id)
        val edges = files.getValue(id).flatMap { field -> references.getValue(field).map { it to field.location } }
        stack.addLast(id to edges.iterator())
    }
    for (id in files.keys) {
        if (id in visited) continue
        enter(id)
        while (stack.isNotEmpty()) {
            val (current, edges) = stack.last()
            if (!edges.hasNext()) {
                path.remove(current)
                stack.removeLast()
                continue
            }
            val (next, location) = edges.next()
            if (next in path) {
                val message = "Circular animation reference from '$current' to '$next'."
                add(error("animation.cycle", location, next, message, "Remove one reference in the cycle."))
            } else if (next in files && next !in visited) {
                enter(next)
            }
        }
    }
}
