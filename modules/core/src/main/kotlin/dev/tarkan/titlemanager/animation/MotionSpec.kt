package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.api.TitleManagerCoreApi

/** The same examples feed the configuration guide, the editor and plugin tests. */
enum class Motion(val example: String, val description: String) {
    TYPEWRITER("Welcome", "Write and erase a message with a cursor"),
    SCRAMBLE("Diamond", "Lock shifting symbols into place"),
    SPLIT("Victory", "Open the text from its centre"),
    DISSOLVE("Vanishing", "Scatter letters and bring them back"),
    MORPH("Knight;Night", "Replace a word while keeping matching letters"),
    FLIPBOARD("ARENA", "Turn through letters to reach a destination"),
    GLITCH("Signal", "Break the signal in short bursts"),
    BOUNCE("[width=9]Welcome to the lobby", "Pan to both ends of a long line"),
    WORDS("Ready Set Go", "Reveal one word at a time"),
    DECODE("Secret", "Pass a deciphering light over the letters"),
    FLARE("Victory", "Send twin highlights outwards"),
    AURORA("Aurora", "Drift mirrored colours through the text"),
    WAVE("Ocean", "Roll a colour wave through the text"),
    PULSE("Beacon", "Breathe through a palette"),
    SPARKLE("Enchanted", "Catch individual letters in the light"),
    COMET("Starfall", "Sweep a bright point and fading tail across text"),
    EMBERS("Nether", "Flicker between coals and sparks"),
    RIPPLE("Echo", "Send successive rings through a word"),
    HEARTBEAT("Revive", "Pulse twice and rest"),
    LIGHTNING("Thunder", "Flash a branching streak, then let it fade"),
    COUNTER("1250;1750", "Count between two values"),
    ODOMETER("198;205", "Roll the digits into a new number"),
    PROGRESS("7;10", "Fill a track toward a target"),
    EQUALIZER("Music", "Animate a bank of signal levels"),
    RADAR("2;6", "Scan a track for marked positions"),
    ROULETTE("Gold;Iron;Coal;Diamond", "Spin through choices and land on the last"),
    TRANSFER("<sprite:item/emerald>", "Send an item along a fading trail"),
    SPINNER("N;E;S;W", "Step through rotating symbols"),
    TICKER("Parkour;Sky Wars;Bow Duel", "Wipe between messages"),
    TIMER("10", "Count down through warning colours"),
    ENCHANTING("Fortune", "Translate shifting runes into a message"),
    MINING("<sprite:item/diamond_pickaxe>", "Mine a row of blocks"),
    REGEN("6", "Refill hearts with a highlight"),
    SHUFFLE("<sprite:item/bow>;<sprite:item/diamond>;<sprite:item/emerald>", "Shuffle items and return them to their slots"),
    PROJECTILE("<sprite:item/ender_pearl>", "Launch an item and show its impact"),
    LOOT("Diamond", "Reveal a hidden reward with a flash"),
    MOTION("[steps=scramble~sparkle~dissolve]Legendary", "Sequence effects with ~ and layer lighting with +"),
    ;

    val id get() = name.lowercase()

    companion object {
        val byId = entries.associateBy { it.id }
        val lighting = setOf(
            "flare", "aurora", "wave", "pulse", "sparkle", "comet", "embers", "ripple",
            "heartbeat", "lightning", "shine", "gradient", "cycle",
        )
    }
}

/** All bounds apply before expanding a timeline, also for player-dependent inputs. */
class MotionSpec(id: String, data: String) {
    private val header = data.startsWith("[") && '=' in data.substringBefore(']')
    private val options = if (!header) {
        emptyMap()
    } else {
        data.substringAfter('[').substringBefore(']').split(",")
            .associate { it.substringBefore('=') to it.substringAfter('=') }
    }
    val source = if (header) data.substringAfter(']', "") else data
    private fun number(key: String, default: Int, range: IntRange): Int {
        val raw = options[key] ?: return default
        return requireNotNull(raw.toIntOrNull()?.takeIf { it in range }) { "$key must be in $range" }
    }
    val ticks = number("ticks", 2, 1..100)
    val hold = number("hold", 12, 0..200)
    val delay = number("delay", 0, 0..200)
    val repeats = number("repeat", 1, 1..8)
    val width = number("width", 8, 1..48)
    val reverse = options["direction"] == "reverse"
    val intensity = number("intensity", 100, 0..100) / 100.0
    val easing = options["ease"] ?: "linear"
    val style = options["style"].orEmpty()
    val cursor = options["cursor"] != "off"
    val symbols = options["symbols"] ?: "X7?4#!9@"
    val phases = (if (id == "motion") options["steps"] ?: "scramble~sparkle" else id)
        .lowercase().split('~').map { it.split('+') }
    private val colors = options["colors"]?.split('/') ?: when (phases.first().first()) {
        "embers" -> listOf("#dc4942", "#ff992e", "#fff4b7")
        "heartbeat", "regen" -> listOf("#fa5068", "#ffc9be", "#ffffff")
        "loot", "enchanting", "sparkle" -> listOf("#ce87ff", "#ffcf63", "#ffffff")
        else -> listOf("#4fc7ff", "#6effc9", "#fff8bb")
    }

    init {
        require(source.length <= 2048 && data.length <= 3072) { "Motion input too long" }
        require(
            options.keys.all {
                it in setOf(
                    "ticks", "delay", "hold", "repeat", "width", "ease", "colors", "space",
                    "direction", "intensity", "steps", "cursor", "symbols", "style",
                )
            },
        ) { "Unknown motion option" }
        require(options["direction"] in listOf(null, "forward", "reverse") && easing in listOf("linear", "smooth", "in", "out"))
        require(symbols.isNotEmpty() && symbols.length <= 48 && symbols.all { it in '!'..'~' && it !in "&<>$" })
        require(
            phases.size <= 8 && phases.all { phase ->
                phase.size <= 4 && phase.first() != "motion" &&
                    (phase.first() in Motion.byId || phase.first() in Motion.lighting) &&
                    phase.drop(1).all { it in Motion.lighting }
            },
        ) { "Use up to eight steps and layer only lighting effects" }
        require(style.length <= 3 && style.all { it in "lon" })
        require(colors.size in 2..6)
    }

    private val palette = TitleManagerCoreApi.createGradient(colors.toTypedArray(), options["space"] ?: "OKLCH")
    private val samples = IntArray(65) { palette.sampleRgb(it / 64.0) }
    fun color(position: Double) = samples[(position.coerceIn(0.0, 1.0) * 64 + 0.5).toInt()]
}
