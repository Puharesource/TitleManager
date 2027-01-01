import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarStyle
import dev.tarkan.titlemanager.bukkit.configuration.ActionFields
import dev.tarkan.titlemanager.bukkit.configuration.AdvancedConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementChatLine
import dev.tarkan.titlemanager.bukkit.configuration.BarFields
import dev.tarkan.titlemanager.bukkit.configuration.BossBarDefinitionFile
import dev.tarkan.titlemanager.bukkit.configuration.BossBarProgress
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationFiles
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.bukkit.configuration.CountdownSettings
import dev.tarkan.titlemanager.bukkit.configuration.EntryFields
import dev.tarkan.titlemanager.bukkit.configuration.GLOBAL_SCHEMA_VERSION
import dev.tarkan.titlemanager.bukkit.configuration.GlobalConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.MAX_SCOREBOARD_LINES
import dev.tarkan.titlemanager.bukkit.configuration.NamedIcon
import dev.tarkan.titlemanager.bukkit.configuration.ScheduleEntryFields
import dev.tarkan.titlemanager.bukkit.configuration.ShadowSettings
import dev.tarkan.titlemanager.bukkit.configuration.SidebarRow
import dev.tarkan.titlemanager.bukkit.configuration.TimeUnit
import dev.tarkan.titlemanager.bukkit.configuration.dynamic
import dev.tarkan.titlemanager.bukkit.configuration.loadYamlValues
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.DisconnectPolicy
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.serializer
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.writeText

private val json = Json { prettyPrint = true }

private val schemaFiles = configurationModels.keys + ConfigurationFiles.historicalNames.filterKeys { it in configurationModels }.values

fun main(args: Array<String>) {
    val output = Path.of(args[1])
    // A previous release may have generated schemas for retired inputs in this build directory.
    for (file in ConfigurationFiles.acceptedNames - schemaFiles) output.resolve(schemaName(file)).deleteIfExists()
    generateConfigurationSchemas(args[0], output)
    val settings = buildJsonObject {
        putJsonObject("yaml.schemas") {
            for (file in schemaFiles) {
                put("./${args[2]}/${schemaName(file)}", "**/plugins/TitleManager/$file")
            }
        }
    }
    output.resolve("vscode-settings.json").writeText(json.encodeToString(settings) + "\n")
}

private fun schemaName(file: String) = file.removeSuffix(".yml") + ".schema.json"

fun generateConfigurationSchemas(version: String, output: Path) {
    output.createDirectories()
    val aliases = ConfigurationFiles.historicalNames.entries.associate { (current, historical) -> historical to current }
    for (file in schemaFiles) {
        val current = if (file in configurationModels) file else aliases.getValue(file)
        val model = configurationModels.getValue(current)
        val path = ConfigurationFiles.defaultResourcePath(current)
        val example = ConfigurationFiles::class.java.classLoader.getResourceAsStream(path)?.bufferedReader()?.use { loadYamlValues(it.readText()) }
        val schema = buildJsonObject {
            put("\$schema", "http://json-schema.org/draft-07/schema#")
            put("title", "TitleManager $version $file")
            model.descriptor.schema(example = example, root = true).forEach(::put)
        }
        output.resolve(schemaName(file)).writeText(json.encodeToString(schema) + "\n")
    }
}

private fun SerialDescriptor.schema(field: String = "", example: Any? = null, root: Boolean = false): JsonObject = buildJsonObject {
    if (serialName.removeSuffix("?").substringAfterLast('.') == "JsonElement") {
        yamlAlternatives(field)
        return@buildJsonObject
    }
    when (kind) {
        StructureKind.CLASS -> objectSchema(this@schema, example, root)

        StructureKind.MAP -> {
            put("type", "object")
            put("additionalProperties", getElementDescriptor(1).schema(field))
        }

        StructureKind.LIST -> {
            put("type", "array")
            put("items", getElementDescriptor(0).schema(field))
            if (field == "rows") put("maxItems", MAX_SCOREBOARD_LINES)
            if (field == "colors") put("minItems", 2)
        }

        SerialKind.ENUM -> putJsonArray("enum") { elementNames.forEach { add(it) } }

        PrimitiveKind.STRING -> put("type", "string")

        PrimitiveKind.BOOLEAN -> put("type", "boolean")

        PrimitiveKind.DOUBLE -> put("type", "number")

        PrimitiveKind.INT, PrimitiveKind.LONG -> put("type", "integer")

        else -> error("Unsupported schema type $serialName")
    }
}

private fun JsonObjectBuilder.objectSchema(model: SerialDescriptor, example: Any?, root: Boolean) = with(model) {
    put("type", "object")
    put("additionalProperties", false)
    val required = (0 until elementsCount).filterNot(::isElementOptional)
    if (required.isNotEmpty()) putJsonArray("required") { required.forEach { add(getElementName(it)) } }
    objectConstraints(model)
    putJsonObject("properties") {
        if (root) {
            putJsonObject("extensions") {
                put("description", EXTENSION_HELP)
                put("type", "object")
                put("additionalProperties", false)
                putJsonObject("patternProperties") {
                    putJsonObject("^${AnimationEngine.IDENTIFIER_PATTERN}$") {}
                }
            }
        }
        for (i in 0 until elementsCount) {
            val key = getElementName(i)
            put(key, propertySchema(i, (example as? Map<*, *>)?.get(key)))
        }
    }
}

private fun JsonObjectBuilder.objectConstraints(model: SerialDescriptor) = with(model) {
    for (key in listOf("delay", "updateInterval", "refreshIntervals")) {
        if ("${key}Milliseconds" in elementNames) {
            putJsonObject("dependencies") {
                putJsonObject(key) {
                    putJsonObject("not") { putJsonArray("required") { add("${key}Milliseconds") } }
                }
            }
        }
    }
    if (isModel<CountdownSettings>()) {
        exactlyOne("duration", "deadline")
        putJsonObject("dependencies") {
            putJsonArray("timezone") { add("deadline") }
            putJsonArray("startsAt") { add("deadline") }
        }
    }
    if (isModel<BossBarDefinitionFile>()) timedLifetime()
    if (isModel<NamedIcon>()) {
        exactlyOne("sprite", "head")
        putJsonObject("dependencies") { putJsonArray("atlas") { add("sprite") } }
    }
    if (isModel<BossBarProgress>()) {
        exactlyOne("value", "countdown", "current")
        putJsonObject("dependencies") {
            putJsonArray("current") { add("max") }
            putJsonArray("max") { add("current") }
        }
    }
    if ("variants" in elementNames) {
        putJsonObject("not") {
            putJsonArray("required") { add("variants") }
            putJsonArray("anyOf") {
                for (part in listOf("title", "subtitle", "actionbar", "bossBar")) {
                    addJsonObject { putJsonArray("required") { add(part) } }
                }
            }
        }
    }
    if ("rows" in elementNames && "content" in elementNames) {
        putJsonObject("not") {
            putJsonArray("required") {
                add("rows")
                add("content")
            }
        }
    }
    // Accept retired settings in existing files without suggesting them on completion.
    if (isModel<AdvancedConfiguration>()) {
        putJsonObject("patternProperties") {
            putJsonObject("^(threadPoolSize|preventDuplicatePackets)$") { put("deprecated", true) }
        }
    }
}

private fun SerialDescriptor.propertySchema(i: Int, example: Any?): JsonObject = buildJsonObject {
    val key = getElementName(i)
    val unit = getElementAnnotations(i).filterIsInstance<TimeUnit>().singleOrNull()?.name
    if (key == "schemaVersion") put("const", if (isModel<GlobalConfiguration>()) GLOBAL_SCHEMA_VERSION else sidebarVersion)
    if (key == "updateIntervalMilliseconds") put("minimum", 1)
    if (key == "delayMilliseconds") put("minimum", 0)
    if (key == "weight") put("exclusiveMinimum", 0)
    if (key == "interval" && unit == "seconds") put("minimum", 1)
    // Fresh-install values can differ from the fallback used when an existing file omits a key.
    when (example) {
        is String -> putJsonArray("examples") { add(example) }
        is Boolean -> putJsonArray("examples") { add(example) }
        is Number -> putJsonArray("examples") { add(example) }
    }
    put("description", configurationHelp(serialName.substringAfterLast('.').removeSuffix("?"), key, unit))
    propertyType(this@propertySchema, key, unit, i, example)
}

private fun JsonObjectBuilder.propertyType(model: SerialDescriptor, key: String, unit: String?, i: Int, example: Any?) {
    when {
        unit == "ticks or elapsed" || unit == "client ticks" -> {
            putJsonArray("type") {
                add("integer")
                add("string")
            }
            put("minimum", if (key == "interval" || key == "updateInterval") 1 else 0)
        }

        key == "refreshIntervals" -> {
            put("type", "object")
            putJsonObject("additionalProperties") {
                putJsonArray("type") {
                    add("integer")
                    add("string")
                }
                put("minimum", 2)
                put("maximum", 1728000)
            }
        }

        key == "selection" -> choices(SelectionStrategy.entries.map { it.name.lowercase() })

        key == "colorSpace" -> choices(listOf("HSL", "HSL Long", "OKLCH", "OKLCH Long"))

        key == "scope" -> putJsonArray("enum") { CountdownScope.entries.forEach { add(it.name.lowercase()) } }

        key == "start" -> putJsonArray("enum") {
            add("automatic")
            add("manual")
        }

        key == "onDisconnect" -> putJsonArray("enum") { DisconnectPolicy.entries.forEach { add(it.name.lowercase()) } }

        else -> displayProperty(model, key, i, example)
    }
}

private fun JsonObjectBuilder.displayProperty(model: SerialDescriptor, key: String, i: Int, example: Any?) = with(model) {
    when {
        key == "color" && "progress" in elementNames ->
            choices(BossBarColor.entries.map { it.name.lowercase() }, dynamic = true)

        key == "style" && "progress" in elementNames ->
            choices(BossBarStyle.entries.map { it.name.lowercase().replace('_', '-') }, dynamic = true)

        isModel<BossBarProgress>() && key in listOf("value", "current", "max") ->
            putJsonArray("type") {
                add("number")
                add("string")
            }

        else -> getElementDescriptor(i).schema(key, example).forEach(::put)
    }
}

// The authoring readers accept both scalar and object forms.
private fun JsonObjectBuilder.yamlAlternatives(field: String) {
    val model = when (field) {
        "progress" -> serializer<BossBarProgress>()
        "rows" -> serializer<SidebarRow>()
        "actionbar" -> serializer<ActionFields>()
        "bossBar" -> serializer<BarFields>()
        "chat" -> serializer<AnnouncementChatLine>()
        "messages" -> serializer<ScheduleEntryFields>()
        "milestones", "onCancel", "onComplete" -> serializer<EntryFields>()
        "shadow" -> serializer<ShadowSettings>()
        else -> error("No YAML alternatives for $field")
    }
    putJsonArray("oneOf") {
        if (field == "shadow") {
            addJsonObject { put("const", false) }
        } else {
            addJsonObject { put("type", "string") }
        }
        if (field == "progress") addJsonObject { put("type", "number") }
        add(model.descriptor.schema())
    }
}

private inline fun <reified T> SerialDescriptor.isModel() = serialName.removeSuffix("?") == serializer<T>().descriptor.serialName

private fun JsonObjectBuilder.timedLifetime() {
    putJsonObject("if") {
        putJsonArray("required") { add("type") }
        putJsonObject("properties") {
            putJsonObject("type") {
                put("description", "A timed bar needs a duration.")
                put("const", "timed")
            }
        }
    }
    putJsonObject("then") { putJsonArray("required") { add("duration") } }
    putJsonObject("else") { putJsonObject("not") { putJsonArray("required") { add("duration") } } }
}

private fun JsonObjectBuilder.exactlyOne(vararg keys: String) {
    putJsonArray("oneOf") {
        for (key in keys) addJsonObject { putJsonArray("required") { add(key) } }
    }
}

// Offer the usual spellings while accepting the parser's case-insensitive aliases.
private fun JsonObjectBuilder.choices(names: List<String>, dynamic: Boolean = false) {
    val alternatives = names.joinToString("|") { name ->
        name.map {
            when {
                it.isLetter() -> "[${it.lowercaseChar()}${it.uppercaseChar()}]"
                it == '-' -> "[-_]"
                else -> it.toString()
            }
        }.joinToString("")
    }
    put("type", "string")
    putJsonArray("anyOf") {
        addJsonObject { putJsonArray("enum") { names.forEach { add(it) } } }
        addJsonObject { put("pattern", "^($alternatives)$") }
        if (dynamic) addJsonObject { put("pattern", "[%$]\\{") }
    }
}
