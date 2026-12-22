plugins {
    java
}

repositories {
    exclusiveContent {
        forRepository { maven(providers.gradleProperty("repository").get()) }
        filter { includeGroup("dev.tarkan.titlemanager") }
    }
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

val versionUnderTest = providers.gradleProperty("titleManagerJvmVersion").get()
val pluginJar = file(providers.gradleProperty("pluginJar").get())
val binaries = file(providers.gradleProperty("binaries").get())
val server = listOf(
    "io.papermc.paper:paper-api:${providers.gradleProperty("titleManagerPaperApiVersion").get()}",
    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.134.1",
)

fun published(module: String) = "dev.tarkan.titlemanager:$module:$versionUnderTest"

// No source files or compilation tasks in the replay graph. Give each JVM only its own runtime.
fun replay(name: String, entry: String, libraries: List<String>, vararg jars: String, arguments: List<File> = emptyList()) {
    val runtime = sourceSets.create(name)
    libraries.forEach { dependencies.add(runtime.runtimeOnlyConfigurationName, it) }
    val dependencies = configurations.getByName(runtime.runtimeClasspathConfigurationName)
    val run = tasks.register<JavaExec>("run${name.replaceFirstChar { it.uppercase() }}") {
        classpath = files(jars.map { binaries.resolve("$it.jar") }) + dependencies
        mainClass.set(entry)
        enableAssertions = true
        args(arguments)
    }
    tasks.check { dependsOn(run) }
}

replay("effects", "JavaEffect", listOf(published("engine-animation-jvm")), "animation")
replay("platform", "ConformanceKt", listOf(published("platform-conformance-jvm")), "conformance")
replay("installed", "RunPlugin", server + "org.jetbrains.kotlin:kotlin-stdlib:2.5.0", "runner", arguments = listOf(pluginJar, binaries.resolve("bukkit.jar")))
replay("embedded", "CheckArena", server + published("bukkit-titles"), "verification", "Arena")
replay("coexistence", "CheckCoexistence", server, "verification", "Arena-all", arguments = listOf(pluginJar))
