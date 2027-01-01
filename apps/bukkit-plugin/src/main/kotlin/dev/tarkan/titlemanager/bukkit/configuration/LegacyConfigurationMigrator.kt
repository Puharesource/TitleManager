package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.authoring.SplitWelcomeSource
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.isRegularFile
import kotlin.io.path.isSymbolicLink
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

internal class LegacyConfigurationMigrator(
    private val resourceProvider: ConfigurationResourceProvider,
    private val dataFolder: Path,
) {
    internal class Plan(
        val original: String,
        val files: Map<String, String>,
        val warnings: List<String>,
    )

    private val source = dataFolder.resolve(LEGACY_CONFIGURATION_FILE_NAME)

    fun prepare(inputs: ConfigurationInputs): Plan? {
        if (inputs.modern || !source.exists() || source.fileSize() == 0L) return null
        val missing = missingTargets(inputs)
        if (missing.isEmpty()) return null
        val original = source.readText()
        try {
            val root = loadYaml(original)
            rejectEnabledUnsupportedFeatures(root)
            val options = options(root)
            val modern = options.usingConfig && canVersionGlobal(inputs)
            val warnings = warnings(root)
            val files = convert(root, options, inputs, missing, modern, warnings)
            return Plan(original, files, warnings)
        } catch (failure: Exception) {
            // Preserve a malformed legacy source for manual recovery.
            runCatching { createBackup(source) }.onFailure(failure::addSuppressed)
            throw ConfigurationMigrationException(failure)
        }
    }

    private fun missingTargets(inputs: ConfigurationInputs): List<String> {
        val targets = buildList {
            add(ConfigurationFiles.ADVANCED_CONFIGURATION_FILE_NAME)
            add(ConfigurationFiles.PLACEHOLDERS_FILE_NAME)
            add(ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME)
            add(ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME)
            add(ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME)
            val split = listOf(ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME, ConfigurationFiles.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME)
            val welcome = dataFolder.resolve(ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME)
            if (!welcome.exists() || welcome.fileSize() == 0L) {
                if (split.any { it in inputs.supplied }) addAll(split) else add(welcome.name)
            }
        }
        return targets.filter { inputs[it] !in inputs.supplied }
    }

    private fun warnings(legacyRoot: Map<String, Any?>): MutableList<String> {
        val warnings = mutableListOf<String>()
        for (hook in legacyRoot["hooks"].asStringMap().keys) {
            warnings += "$LEGACY_CONFIGURATION_FILE_NAME: Unsupported 2.x hook 'hooks.$hook' was skipped. The original remains in the backup."
        }
        if ("messages" in legacyRoot) reportCommandMessages(legacyRoot["messages"], warnings)
        fun inspect(path: String, data: Map<String, Any?>, keys: Set<String>) {
            for (key in data.keys - keys) {
                val name = if (path.isEmpty()) key else "$path.$key"
                warnings += "$LEGACY_CONFIGURATION_FILE_NAME: Unsupported 2.x setting '$name' was skipped. The original remains in the backup."
            }
        }
        inspect("", legacyRoot, knownSettings)
        for ((path, keys) in knownSections) {
            val value = path.split('.').fold(legacyRoot) { parent, key -> parent[key].asStringMap() }
            inspect(path, value, keys)
        }
        for ((name, value) in legacyRoot["announcer"].asStringMap()["announcements"].asStringMap()) {
            val path = "announcer.announcements.$name"
            val entry = value.asStringMap()
            inspect(path, entry, setOf("interval", "titles", "actionbar", "timings"))
            inspect("$path.timings", entry["timings"].asStringMap(), phases)
        }
        return warnings
    }

    private fun convert(
        legacyRoot: Map<String, Any?>,
        options: AdvancedConfiguration,
        inputs: ConfigurationInputs,
        missing: List<String>,
        modern: Boolean,
        warnings: MutableList<String>,
    ): Map<String, String> = buildMap {
            if (modern) put(LEGACY_CONFIGURATION_FILE_NAME, buildGlobalConfiguration(legacyRoot, options))
            val gradients = ConfigurationFiles.GRADIENTS_CONFIGURATION_FILE_NAME
            if (gradients !in inputs.supplied) put(gradients, resourceProvider.readDefaultConfiguration(gradients))
            for (file in missing) {
                when (file) {
                    ConfigurationFiles.ADVANCED_CONFIGURATION_FILE_NAME -> if (!modern) put(file, buildAdvancedConfiguration(options))

                    ConfigurationFiles.PLACEHOLDERS_FILE_NAME -> if (modern) {
                        put(file, "aliases: {}")
                    } else {
                        put(ConfigurationFiles.PLACEHOLDER_CONFIGURATION_FILE_NAME, formatting(legacyRoot) + "\naliases: {}")
                    }

                    ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME -> put(file, buildWelcome(legacyRoot))

                    ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME -> put(file, buildWelcomeTitleConfiguration(legacyRoot))

                    ConfigurationFiles.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME -> put(file, buildWelcomeActionbarConfiguration(legacyRoot))

                    ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME -> put(file, buildPlayerListConfiguration(legacyRoot))

                    ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME -> put(file, buildScoreboardConfiguration(legacyRoot, warnings))

                    ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME -> put(file, buildAnnouncerConfiguration(legacyRoot))
                }
            }
        }

    fun commit(plan: Plan) {
        try {
            val backup = createBackup(source)
            require(backup.readText() == plan.original) { "Legacy config.yml changed during validation. Retry migration." }
            for ((file, contents) in plan.files) {
                if (file != LEGACY_CONFIGURATION_FILE_NAME) installMissing(dataFolder.resolve(file), contents)
            }
            // A failed import can resume from the unmarked source.
            plan.files[LEGACY_CONFIGURATION_FILE_NAME]?.let { source.replaceValidated(plan.original, it) }
        } catch (failure: Exception) {
            throw ConfigurationMigrationException(failure)
        }
    }

    private fun createBackup(legacyConfigFile: Path): Path {
        var backupFile = dataFolder.resolve(ConfigurationFiles.legacyBackupFileName())
        var index = 1

        while (backupFile.exists()) {
            if (!backupFile.isSymbolicLink() && backupFile.isRegularFile() && Files.mismatch(legacyConfigFile, backupFile) == -1L) return backupFile
            backupFile = dataFolder.resolve(ConfigurationFiles.legacyBackupFileName(index))
            index++
        }

        Files.copy(legacyConfigFile, backupFile, StandardCopyOption.COPY_ATTRIBUTES)

        return backupFile
    }

    private fun loadYaml(contents: String): Map<String, Any?> {
        val loaded = loadYamlValues(contents)

        require(loaded is Map<*, *>) { "Legacy ${ConfigurationFiles.LEGACY_CONFIGURATION_FILE_NAME} must contain a YAML object at the root." }

        return loaded.entries.associate { (key, value) ->
            key.toString() to value
        }
    }

    private fun reportCommandMessages(messages: Any?, warnings: MutableList<String>) {
        // Compare supplied responses with 2.3.6, without logging any message text.
        val stream = checkNotNull(resourceProvider.openResource("migration/messages-2.3.6.yml"))
        val defaults = stream.bufferedReader().use { loadYaml(it.readText()) }
        fun compare(path: String, supplied: Any?, original: Any?) {
            if (supplied is Map<*, *> && original is Map<*, *>) {
                for ((key, value) in supplied) compare("$path.$key", value, original[key])
            } else if (original == null || supplied != original) {
                val kind = if (original == null) "Unsupported" else "Customised"
                warnings += "$LEGACY_CONFIGURATION_FILE_NAME: $kind 2.x command response '$path' was skipped. The original remains in the backup."
            }
        }
        compare("messages", messages, defaults["messages"])
    }

    private fun rejectEnabledUnsupportedFeatures(legacyRoot: Map<String, Any?>) {
        require(!legacyRoot.boolean("legacy-client-support", false)) {
            "Legacy 1.7 client actionbar support is not supported in TitleManager Next. Disable legacy-client-support before migrating."
        }
    }

    private fun canVersionGlobal(inputs: ConfigurationInputs): Boolean {
        // Existing switch and world semantics require an explicit conversion.
        if (ConfigurationFiles.ADVANCED_CONFIGURATION_FILE_NAME in inputs.supplied ||
            ConfigurationFiles.PLACEHOLDER_CONFIGURATION_FILE_NAME in inputs.supplied ||
            ConfigurationFiles.BOSS_BARS_CONFIGURATION_FILE_NAME in inputs.supplied
        ) {
            return false
        }

        // An interrupted import may already have written these targets. Explicit empty worlds
        // and structured rows work identically in both layouts. Omitted worlds need split mode.
        val list = ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME
        if (list in inputs.supplied) {
            val worlds = loadYaml(dataFolder.resolve(list).readText())["worlds"]
            if (worlds !is Map<*, *> || worlds.isNotEmpty()) return false
        }
        val sidebar = inputs[ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME]
        return sidebar !in inputs.supplied || "rows" in loadYaml(dataFolder.resolve(sidebar).readText())
    }

    private fun options(root: Map<String, Any?>) = AdvancedConfiguration(
        configVersion = root.int("config-version", 0),
        debug = root.boolean("debug", false),
        usingConfig = root.booleanAny(listOf("using-config", "usingConfig"), true),
        usingBungeeCord = root.boolean("using-bungeecord", false),
        checkForUpdates = root.boolean("check-for-updates", root.map("updater").boolean("check-automatically", false)),
    )

    private fun buildGlobalConfiguration(root: Map<String, Any?>, options: AdvancedConfiguration): String = """
        schemaVersion: $GLOBAL_SCHEMA_VERSION
        configVersion: ${options.configVersion}
        mode: standard
        general:
          debug: ${options.debug}
          checkForUpdates: ${options.checkForUpdates}
        integrations:
          bungeeCord: ${options.usingBungeeCord}
        formatting:
          textFormat: legacy
    """.trimIndent() + "\n" + formatting(root).prependIndent("  ")

    private fun buildAdvancedConfiguration(options: AdvancedConfiguration): String = """
        configVersion: ${options.configVersion}
        debug: ${options.debug}
        usingConfig: ${options.usingConfig}
        usingBungeeCord: ${options.usingBungeeCord}
        checkForUpdates: ${options.checkForUpdates}
    """.trimIndent()

    private fun buildPlayerListConfiguration(legacyRoot: Map<String, Any?>): String {
        val section = legacyRoot.mapAny("player-list", "tabmenu")
        val bandwidthSection = legacyRoot.map("bandwidth")

        return """
            textFormat: legacy
            enabled: ${section.boolean("enabled", section.isNotEmpty())}
            updateInterval: ${bandwidthSection.long("player-list-ms-per-tick", 50)}ms
            header: ${quoted(section.multilineString("header", ""))}
            footer: ${quoted(section.multilineString("footer", ""))}
            worlds: {}
        """.trimIndent()
    }

    private fun formatting(legacyRoot: Map<String, Any?>): String {
        val section = legacyRoot.map("placeholders")
        val numberFormatSection = section.mapAny("number-format").ifEmpty { legacyRoot.map("number-format") }
        val legacyDateFormatSection = legacyRoot.map("date-format")

        return """
            locale: ${quoted(section.string("locale", legacyRoot.string("locale", "en-US")))}
            numberFormat:
              enabled: ${numberFormatSection.boolean("enabled", true)}
              format: ${quoted(numberFormatSection.string("format", "#,###.##"))}
            dateFormat: ${quoted(section.string("date-format", legacyDateFormatSection.string("format", "EEE, dd MMM yyyy HH:mm:ss z")))}
        """.trimIndent()
    }

    private fun buildWelcome(root: Map<String, Any?>): String {
        val title = SplitWelcomeSource(YamlReader.read(LEGACY_CONFIGURATION_FILE_NAME, buildWelcomeTitleConfiguration(root))).titles()
        val bar = SplitWelcomeSource(YamlReader.read(LEGACY_CONFIGURATION_FILE_NAME, buildWelcomeActionbarConfiguration(root))).actionbars()
        if (!title.main.enabled && !bar.main.enabled) return "enabled: false"
        return convertWelcome(SplitTitles(title), SplitActionbars(bar), TextFormat.LEGACY, emptyMap())
    }

    private fun buildWelcomeTitleConfiguration(legacyRoot: Map<String, Any?>): String {
        val section = legacyRoot.mapAny("welcome-title", "welcome_message")
        val firstJoinSection = section.map("first-join")
        val fadeIn = section.intAny(listOf("fade-in", "fadeIn"), 20)
        val fadeOut = section.intAny(listOf("fade-out", "fadeOut"), 20)

        return """
            textFormat: legacy
            enabled: ${section.boolean("enabled", section.isNotEmpty())}
            delay: ${section.long("delay", 20)}t
            title: ${quoted(section.string("title", ""))}
            subtitle: ${quoted(section.string("subtitle", ""))}
            fadeIn: ${fadeIn}t
            stay: ${section.int("stay", 40)}t
            fadeOut: ${fadeOut}t
            firstJoin:
              enabled: ${section.boolean("enabled", section.isNotEmpty())}
              delay: ${section.long("delay", 20)}t
              title: ${quoted(firstJoinSection.string("title", section.string("title", "")))}
              subtitle: ${quoted(firstJoinSection.string("subtitle", section.string("subtitle", "")))}
              fadeIn: ${fadeIn}t
              stay: ${section.int("stay", 40)}t
              fadeOut: ${fadeOut}t
            worlds: {}
        """.trimIndent()
    }

    private fun buildWelcomeActionbarConfiguration(legacyRoot: Map<String, Any?>): String {
        val section = legacyRoot.mapAny("welcome-actionbar", "actionbar-welcome")
        val title = section.stringAny(listOf("title", "message"), "")
        val firstJoinTitle = when (val firstJoinValue = section["first-join"]) {
            is Map<*, *> ->
                firstJoinValue.entries
                    .associate { (key, value) -> key.toString() to value }
                    .string("message", title)

            null -> title

            else -> firstJoinValue.toString()
        }

        return """
            textFormat: legacy
            enabled: ${section.boolean("enabled", section.isNotEmpty())}
            delay: ${section.long("delay", 20)}t
            title: ${quoted(title)}
            firstJoin:
              enabled: ${section.boolean("enabled", section.isNotEmpty())}
              delay: ${section.long("delay", 20)}t
              title: ${quoted(firstJoinTitle)}
            worlds: {}
        """.trimIndent()
    }

    private fun buildScoreboardConfiguration(legacyRoot: Map<String, Any?>, warnings: MutableList<String>): String {
        val section = legacyRoot.map("scoreboard")
        val bandwidthSection = legacyRoot.map("bandwidth")
        val disabledWorlds = section.stringList("disabled-worlds").filter(String::isNotBlank)
        val lines = when (val input = section["lines"]) {
            is List<*> -> input
            null -> emptyList<String>()
            else -> section.multilineString("lines", "").lines()
        }
        if (lines.size > MAX_SCOREBOARD_LINES) {
            val extra = lines.size - MAX_SCOREBOARD_LINES
            warnings += "$LEGACY_CONFIGURATION_FILE_NAME: scoreboard.lines has ${lines.size} entries. Imported the first $MAX_SCOREBOARD_LINES and skipped $extra."
        }

        return buildString {
            appendLine("textFormat: legacy")
            appendLine("enabled: ${section.boolean("enabled", section.isNotEmpty())}")
            appendLine("updateInterval: ${bandwidthSection.long("scoreboard-ms-per-tick", 50)}ms")
            appendLine("title: ${quoted(section.string("title", ""))}")
            appendLine("showScores: true")
            if (lines.isEmpty()) {
                appendLine("rows: []")
            } else {
                appendLine("rows:")
                for (line in lines.take(MAX_SCOREBOARD_LINES)) appendLine("  - ${quoted(line?.toString().orEmpty())}")
            }
            append("worlds: ${disabledWorlds.disabledWorldsMap()}")
        }
    }

    private fun buildAnnouncerConfiguration(legacyRoot: Map<String, Any?>): String {
        val section = legacyRoot.map("announcer")
        val announcements = section.map("announcements")

        val messages = StringBuilder()
        val schedules = StringBuilder()
        for ((name, value) in announcements) {
            val announcement = value.asStringMap()
            val timings = announcement.map("timings")
            val titles = announcement.stringList("titles")
            val bars = announcement.stringList("actionbar")
            val count = maxOf(titles.size, bars.size)
            if (count == 0) continue
            schedules.appendLine("  ${quoted(name)}:")
            // Automatic migration preserves the old Bukkit scheduler's twenty ticks per second.
            schedules.appendLine("    interval: ${announcement.int("interval", 60) * 20L}t")
            schedules.appendLine("    messages:")
            // 2.3.6 advances one shared index, even for empty or unmatched slots.
            for (index in 0 until count) {
                writeSlot(name, index, titles.getOrNull(index), bars.getOrNull(index), timings, messages, schedules)
            }
        }
        return buildString {
            appendLine("textFormat: legacy")
            appendLine("enabled: ${section.boolean("enabled", false)}")
            appendLine("messages:${if (messages.isEmpty()) " {}" else ""}")
            append(messages)
            appendLine("schedules:${if (schedules.isEmpty()) " {}" else ""}")
            append(schedules)
        }
    }

    private fun writeSlot(
        name: String,
        index: Int,
        lines: String?,
        bar: String?,
        timings: Map<String, Any?>,
        messages: StringBuilder,
        schedules: StringBuilder,
    ) {
        val parts = lines?.replace("\\n", "\n")?.split('\n', limit = 2)
        val title = parts?.first()
        val subtitle = parts?.getOrNull(1)
        // Only rotation entries allow empty content. Keep those slots inline.
        val inline = (title.isNullOrBlank() && subtitle.isNullOrBlank() && bar.isNullOrBlank()) || bar?.isBlank() == true
        val output = if (inline) schedules else messages
        val indent = if (inline) "        " else "    "
        if (inline) {
            schedules.appendLine("      - title: ${quoted(title.orEmpty())}")
        } else {
            val id = quoted("$name-${index + 1}")
            schedules.appendLine("      - $id")
            messages.appendLine("  $id:")
            if (!title.isNullOrEmpty()) messages.appendLine("    title: ${quoted(title)}")
        }
        if (!subtitle.isNullOrEmpty()) output.appendLine("${indent}subtitle: ${quoted(subtitle)}")
        if (bar != null) output.appendLine("${indent}actionbar: ${quoted(bar)}")
        if (!title.isNullOrEmpty() || !subtitle.isNullOrEmpty()) {
            output.appendLine("${indent}timings:")
            output.appendLine("$indent  fadeIn: ${timings.intAny(listOf("fade-in", "fadeIn"), 20)}t")
            output.appendLine("$indent  stay: ${timings.int("stay", 40)}t")
            output.appendLine("$indent  fadeOut: ${timings.intAny(listOf("fade-out", "fadeOut"), 20)}t")
        }
    }

    private fun installMissing(target: Path, contents: String) {
        if (target.exists()) {
            require(target.isRegularFile() && target.isEmptyConfiguration()) { "Cannot fill ${target.name}. Check the target file and retry." }
            val comments = target.readText()
            target.replaceValidated(comments, if (comments.isEmpty()) contents else "$comments\n$contents")
            return
        }
        val staged = Files.createTempFile(dataFolder, ".${target.name}-", ".tmp")
        try {
            staged.writeText(contents)
            Files.move(staged, target)
        } finally {
            staged.deleteIfExists()
        }
    }

    private fun Map<String, Any?>.map(key: String): Map<String, Any?> {
        if (key !in this) return emptyMap()
        val value = this[key]
        require(value is Map<*, *>) { "Expected a mapping for '$key'." }
        return value.asStringMap()
    }

    private fun Any?.asStringMap(): Map<String, Any?> {
        if (this !is Map<*, *>) {
            return emptyMap()
        }

        return entries.associate { (entryKey, entryValue) ->
            entryKey.toString() to entryValue
        }
    }

    private fun Map<String, Any?>.mapAny(vararg keys: String): Map<String, Any?> {
        for (key in keys) {
            val value = map(key)

            if (value.isNotEmpty()) {
                return value
            }
        }

        return emptyMap()
    }

    private fun Map<String, Any?>.string(key: String, default: String): String = this[key]?.toString() ?: default

    private fun Map<String, Any?>.stringAny(keys: List<String>, default: String): String {
        for (key in keys) {
            val value = this[key] ?: continue

            return value.toString()
        }

        return default
    }

    private fun Map<String, Any?>.boolean(key: String, default: Boolean): Boolean {
        if (key !in this) return default
        return this[key].toString().lowercase().toBooleanStrictOrNull() ?: error("Expected true or false for '$key'.")
    }

    private fun Map<String, Any?>.booleanAny(keys: List<String>, default: Boolean): Boolean {
        for (key in keys) {
            if (key in this) {
                return boolean(key, default)
            }
        }

        return default
    }

    private fun Map<String, Any?>.int(key: String, default: Int): Int {
        if (key !in this) return default
        return this[key].toString().toIntOrNull() ?: error("Expected a whole number for '$key'.")
    }

    private fun Map<String, Any?>.long(key: String, default: Long): Long {
        if (key !in this) return default
        return this[key].toString().toLongOrNull() ?: error("Expected a whole number for '$key'.")
    }

    private fun Map<String, Any?>.intAny(keys: List<String>, default: Int): Int {
        for (key in keys) {
            if (key in this) {
                return int(key, default)
            }
        }

        return default
    }

    private fun Map<String, Any?>.multilineString(key: String, default: String): String = when (val value = this[key]) {
        is Iterable<*> -> value.joinToString("\n") { it?.toString().orEmpty() }
        null -> default
        else -> value.toString().replace("\\n", "\n")
    }

    private fun Map<String, Any?>.stringList(key: String): List<String> = when (val value = this[key]) {
        is Iterable<*> -> value.map { it?.toString().orEmpty() }
        is String -> listOf(value).filter { it.isNotBlank() }
        else -> emptyList()
    }

    private fun List<String>.disabledWorldsMap(): String {
        if (isEmpty()) {
            return "{}"
        }

        return buildString {
            appendLine()
            for (worldName in this@disabledWorldsMap) {
                append("  ")
                append(quoted(worldName))
                appendLine(":")
                appendLine("    enabled: false")
            }
        }.trimEnd()
    }

    private fun quoted(value: String): String = buildString {
        append('"')

        for (character in value) {
            when (character) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(character)
            }
        }

        append('"')
    }

    private companion object {
        const val LEGACY_CONFIGURATION_FILE_NAME = ConfigurationFiles.LEGACY_CONFIGURATION_FILE_NAME
        const val MAX_SCOREBOARD_LINES = ConfigurationFiles.MAX_LEGACY_SCOREBOARD_LINES
        val phases = setOf("fade-in", "fadeIn", "stay", "fade-out", "fadeOut")
        val knownSections = buildMap {
            put("bandwidth", setOf("player-list-ms-per-tick", "scoreboard-ms-per-tick"))
            put("scoreboard", setOf("enabled", "title", "lines", "disabled-worlds"))
            put("updater", setOf("check-automatically"))
            put("placeholders", setOf("locale", "number-format", "date-format"))
            put("date-format", setOf("format"))
            put("announcer", setOf("enabled", "announcements"))
            for (key in listOf("number-format", "placeholders.number-format")) put(key, setOf("enabled", "format"))
            for (key in listOf("player-list", "tabmenu")) put(key, setOf("enabled", "header", "footer"))
            for (key in listOf("welcome-title", "welcome_message")) {
                put(key, phases + setOf("enabled", "title", "subtitle", "delay", "first-join"))
                put("$key.first-join", setOf("title", "subtitle"))
            }
            for (key in listOf("welcome-actionbar", "actionbar-welcome")) {
                put(key, setOf("enabled", "title", "message", "delay", "first-join"))
                put("$key.first-join", setOf("message"))
            }
        }
        val knownSettings = setOf(
            "config-version", "debug", "using-config", "usingConfig", "using-bungeecord", "legacy-client-support",
            "check-for-updates", "updater", "locale", "placeholders", "number-format", "date-format", "bandwidth",
            "player-list", "tabmenu", "welcome-title", "welcome_message", "welcome-actionbar", "actionbar-welcome",
            "scoreboard", "announcer", "hooks", "messages",
        )
    }
}

class ConfigurationMigrationException(cause: Throwable) :
    ConfigurationException(
        "Failed to migrate legacy ${ConfigurationFiles.LEGACY_CONFIGURATION_FILE_NAME}: ${cause.message}",
        cause,
    )
