import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import java.util.jar.JarFile

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

apply(from = "servers.gradle.kts")
@Suppress("UNCHECKED_CAST")
val spigotRevisions = extra["spigotRevisions"] as Map<String, String>

@Suppress("UNCHECKED_CAST")
val sidebarServers = extra["sidebarServers"] as Map<String, Configuration>
val paperJson = configurations.getByName("paperJson")
val paper = configurations.getByName("paper")
val legacyPackets = tasks.named<Jar>("legacyPackets")

// Each production adapter links to a revision-specific CraftPlayer and connection.
// Compile the same boundary against each matching set of packet classes.
val legacyFixtures = tasks.register<Sync>("legacyFixtures") {
    into(layout.buildDirectory.dir("generated/legacy"))
    spigotRevisions.forEach { (version, revision) ->
        from("src/legacy") {
            into(revision)
            expand(
                "revision" to revision,
                "version" to version,
                "packetType" to if (version == "1.8") "Packet" else "Packet<*>",
                "infoScope" to if (version == "1.8") "" else "PacketPlayOutPlayerInfo.",
                "infoConstructor" to if (version == "1.8") "PlayerInfoData(packet, " else "packet.PlayerInfoData(",
                "gameModeScope" to if (version in listOf("1.8.3", "1.8.8", "1.9", "1.9.4")) "WorldSettings." else "",
            )
        }
    }
}

// Compile the connection fixture against the actual packet signature. The server
// jar only enters the isolated class loader at runtime.
fun Configuration.serverJar() = filter { file ->
    file.isFile && JarFile(file).use { it.getEntry("net/minecraft/network/protocol/Packet.class") != null }
}

fun File.serverBuild(): String = JarFile(this).use {
    it.manifest.mainAttributes.getValue("Implementation-Version")
}

dependencies {
    compileOnly(paper.serverJar())
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation(files(legacyPackets))
    testImplementation("org.apache.commons:commons-compress:1.28.0")
    implementation("io.netty:netty-codec:4.2.22.Final")
    implementation(project(":testing:hud-client"))
    implementation(project(":apps:bukkit-plugin"))
    implementation(project(":platforms:bukkit:api"))
    implementation(project(":platforms:bukkit:runtime-contracts"))
    implementation(project(":minecraft:core"))
    testImplementation(project(":minecraft:authoring"))
    implementation(libs.mockbukkit)
    implementation(libs.kotlinx.coroutines.test)
    implementation("io.papermc.paper:paper-api:${providers.gradleProperty("titleManagerPaperApiVersion").get()}")
    implementation(libs.vault.api)
    implementation(libs.placeholderapi)
    testImplementation(kotlin("test"))
    testImplementation(project(":engine:playback"))
    testImplementation(project(":minecraft:platform"))
    testImplementation(project(":testing:platform-conformance"))
}

kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDir(legacyFixtures) }
}

// MockBukkit supplies a LegacyComponentSerializer provider that preserves RGB.
// The shaded plugin cannot see it. Use Adventure's own defaults in both runs.
val standaloneMock = tasks.register<Jar>("standaloneMock") {
    archiveClassifier.set("standalone-mock")
    from(provider { zipTree(configurations.runtimeClasspath.get().single { it.name.startsWith("mockbukkit-") }) })
    exclude("META-INF/services/net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer\$Provider")
}

fun FileCollection.withStandaloneAdventure() = filter { !it.name.startsWith("mockbukkit-") } + files(standaloneMock)

tasks.test {
    classpath = classpath.withStandaloneAdventure()
    useJUnitPlatform()
    failOnNoDiscoveredTests = true
    testLogging.exceptionFormat = TestExceptionFormat.FULL
    workingDir = layout.buildDirectory.dir("test-server").get().asFile
    val pluginJar = project(":apps:bukkit-plugin").tasks.named<Jar>("shadowJar").flatMap { it.archiveFile }
    inputs.file(pluginJar)
    systemProperty("hud.plugin", pluginJar.get().asFile.absolutePath)
    inputs.files(sidebarServers.values, paper, paperJson)
    doFirst {
        workingDir.mkdirs()
        systemProperty("hud.paper", paper.asPath)
        systemProperty("hud.paperJson", paperJson.asPath)
        sidebarServers.forEach { (version, server) -> systemProperty("hud.spigot.$version", server.asPath) }
        sidebarServers.forEach { (version, server) ->
            systemProperty("hud.build.$version", server.singleFile.serverBuild())
        }
        systemProperty("hud.build.1.20.4", paper.serverJar().singleFile.serverBuild())
        systemProperty("hud.build.1.20.2", paperJson.serverJar().singleFile.serverBuild())
    }
}

val spigot17 = sourceSets.create("spigot17") {
    compileClasspath = sidebarServers.getValue("1.17.1")
}
tasks.withType<JavaExec>().configureEach {
    dependsOn(spigot17.classesTaskName)
    inputs.files(spigot17.output.classesDirs)
    systemProperty("hud.spigot17.bridge", spigot17.output.classesDirs.asPath)
}
tasks.test {
    dependsOn(spigot17.classesTaskName)
    inputs.dir("capture")
    systemProperty("captureExamples", file("capture").absolutePath)
    val examples = rootProject.layout.projectDirectory.dir("skills/titlemanager-minecraft-config/examples")
    inputs.dir(examples.dir("columns"))
    inputs.dir(examples.dir("dispatch"))
    inputs.dir(examples.dir("countdowns"))
    inputs.dir(examples.dir("account"))
    inputs.dir(examples.dir("rich-text"))
    inputs.dir(examples.dir("shadows"))
    inputs.dir(examples.dir("mining"))
    inputs.dir(examples.dir("actionbar"))
    inputs.dir(examples.dir("announcements"))
    inputs.dir(examples.dir("boss-bars"))
    inputs.dir(examples.dir("designs"))
    inputs.dir(examples.dir("player-status"))
    inputs.dir(examples.dir("ravenhold"))
    inputs.dir(examples.dir("ravenhold-vault"))
    systemProperty("hudExamples", examples.asFile.absolutePath)
    inputs.files(spigot17.output.classesDirs)
    systemProperty("hud.spigot17.bridge", spigot17.output.classesDirs.asPath)
}

tasks.register<JavaExec>("hudBenchmark") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Measure CPU, allocations and retained heap for validated HUD workloads."
    classpath = sourceSets.main.get().runtimeClasspath.withStandaloneAdventure()
    mainClass.set("dev.tarkan.titlemanager.simulation.HudBenchmarkKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
    maxHeapSize = "2g"
    systemProperty("hud.visibility", providers.gradleProperty("benchmarkVisibility").getOrElse("false"))
    jvmArgs("-XX:+UseG1GC", "-XX:-DisableExplicitGC", "-XX:-ExplicitGCInvokesConcurrent")
    workingDir = layout.buildDirectory.dir("benchmark-server").get().asFile
    val revision = providers.exec {
        commandLine("git", "rev-parse", "HEAD")
    }.standardOutput.asText
    val status = providers.exec {
        commandLine("git", "status", "--porcelain")
    }.standardOutput.asText
    val output = layout.buildDirectory.file("reports/hud-benchmark.json")
    args(
        providers.gradleProperty("benchmarkPlayers").getOrElse("100"),
        providers.gradleProperty("benchmarkWarmups").getOrElse("3"),
        providers.gradleProperty("benchmarkSamples").getOrElse("7"),
        output.get().asFile.absolutePath,
    )
    inputs.files(paper)
    doFirst {
        workingDir.mkdirs()
        systemProperty("hud.paper", paper.asPath)
        systemProperty("hud.build.1.20.4", paper.serverJar().singleFile.serverBuild())
        args(revision.get().trim() + if (status.get().isBlank()) "" else "-dirty")
    }
}

tasks.register<JavaExec>("captureHud") {
    description = "Replay a local Scenario for the website's headless screenshot command."
    classpath = sourceSets.main.get().runtimeClasspath.withStandaloneAdventure()
    mainClass.set("dev.tarkan.titlemanager.simulation.HudCaptureKt")
    workingDir = layout.buildDirectory.dir("capture-server").get().asFile
    systemProperty("java.awt.headless", "true")
    val request = listOf("design", "scenario", "recipient", "server", "client", "tick", "output").map {
        providers.gradleProperty("capture.$it")
    }
    doFirst { args(request.map { it.get() }) }
}

tasks.register<JavaExec>("recordShowcase") {
    description = "Record fresh plugin defaults with only the public Showcase sample."
    classpath = sourceSets.main.get().runtimeClasspath.withStandaloneAdventure()
    mainClass.set("dev.tarkan.titlemanager.simulation.RecordShowcaseKt")
    workingDir = layout.buildDirectory.dir("capture-server").get().asFile
    systemProperty("java.awt.headless", "true")
    args(file("capture/skyhaven.json").absolutePath)
    val output = providers.gradleProperty("showcaseOutput")
    doFirst { args(output.get()) }
}
