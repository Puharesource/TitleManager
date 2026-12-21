import java.util.Properties

// Applied to the disposable Bukkit build only. Model today's two locales and positional slots.
val catalog = layout.projectDirectory.dir("src/main/i18n")
val output = layout.buildDirectory.dir("generated/commandMessages")
tasks.register("generateMessages") {
    inputs.dir(catalog)
    outputs.dir(output)
    doLast {
        fun read(language: String) = catalog.dir(language).asFile.walk()
            .filter { it.extension == "properties" }
            .associate { file ->
                val properties = Properties()
                file.reader(Charsets.UTF_8).use(properties::load)
                file.nameWithoutExtension.removeSuffix("_$language") to properties
            }

        fun literal(value: String) = "\"" + value.replace("\\", "\\\\")
            .replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n") + "\""

        val english = read("en")
        val danish = read("da")
        val source = output.get().file("Messages.kt").asFile
        source.parentFile.mkdirs()
        source.printWriter().use { writer ->
            writer.println("package dev.tarkan.titlemanager.bukkit.localization")
            writer.println("import java.util.Locale")
            writer.println("open class Message(private val en: String, private val da: String?) {")
            writer.println("    fun toString(locale: Locale) = if (locale.language == \"da\") da ?: en else en")
            writer.println("}")
            for (count in 0..10) {
                writer.println("class Message$count(en: String, da: String?) : Message(en, da)")
            }
            for ((bundle, properties) in english.toSortedMap()) {
                writer.println("object $bundle {")
                for (key in properties.stringPropertyNames().sorted()) {
                    val text = properties.getProperty(key)
                    val translation = danish[bundle]?.getProperty(key)
                    val slots = Regex("""\{(\d)}""").findAll(text).map { it.value }.toSet()
                    writer.println("    @JvmField val $key = Message${slots.size}(${literal(text)}, ${translation?.let(::literal)})")
                }
                writer.println("}")
            }
        }
    }
}
