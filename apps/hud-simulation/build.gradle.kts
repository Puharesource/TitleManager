import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import java.util.jar.JarFile

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

repositories {
    mavenCentral()
    // These server snapshots have unpublished parent POMs. Only their jars are needed.
    exclusiveContent {
        forRepository { maven("https://repo.codemc.io/repository/nms/") { metadataSources { artifact() } } }
        filter { includeVersion("org.spigotmc", "spigot", "1.16.5-R0.1-SNAPSHOT") }
    }
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.elmakers.com/repository/") {
        content {
            includeVersion("org.spigotmc", "spigot", "1.16.3-R0.1-SNAPSHOT")
            includeVersion("org.spigotmc", "spigot", "1.17.1-R0.1-SNAPSHOT")
        }
        metadataSources { artifact() }
    }
    maven("https://maven.elmakers.com/repository/") {
        content { includeModule("org.spigotmc", "spigot") }
    }
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://jitpack.io") {
        content { includeModule("com.github.MilkBowl", "VaultAPI") }
    }
    maven("https://repo.extendedclip.com/releases/")
}

val spigotRevisions = mapOf(
    "1.8" to "v1_8_R1",
    "1.8.3" to "v1_8_R2",
    "1.8.8" to "v1_8_R3",
    "1.9" to "v1_9_R1",
    "1.9.4" to "v1_9_R2",
    "1.10.2" to "v1_10_R1",
    "1.11.2" to "v1_11_R1",
    "1.12.2" to "v1_12_R1",
    "1.13" to "v1_13_R1",
    "1.13.2" to "v1_13_R2",
    "1.14.4" to "v1_14_R1",
    "1.15.2" to "v1_15_R1",
    "1.16.1" to "v1_16_R1",
    "1.16.3" to "v1_16_R2",
    "1.16.5" to "v1_16_R3",
)
val sidebarServers = (spigotRevisions.keys + "1.17.1").associateWith { version ->
    configurations.create("sidebar$version") { isTransitive = false }.also {
        dependencies.add(it.name, "org.spigotmc:spigot:$version-R0.1-SNAPSHOT")
    }
}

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
                "gameModeScope" to if (version in listOf("1.8.3", "1.8.8", "1.9", "1.9.4")) "WorldSettings." else ""
            )
        }
    }
}

// The full server jars also bundle incompatible Bukkit, Guava, Gson and Netty classes.
val legacyPackets = tasks.register<Jar>("legacyPackets") {
    archiveClassifier.set("legacy-packets")
    spigotRevisions.forEach { (version, revision) ->
        from(provider { zipTree(sidebarServers.getValue(version).singleFile) }) {
            include("net/minecraft/server/$revision/**")
            if (version == "1.8") include("org/bukkit/craftbukkit/libs/com/google/gson/**")
            if (version == "1.8.8") include("com/mojang/authlib/**")
            if (version == "1.16.1") include(
                "org/bukkit/craftbukkit/libs/it/unimi/dsi/fastutil/**",
                "org/bukkit/craftbukkit/libs/org/apache/commons/lang3/**",
                "com/mojang/datafixers/**", "com/mojang/serialization/**"
            )
            exclude("**/EntityPlayer.class", "**/PlayerConnection.class")
        }
    }
}

val paperJson = configurations.create("paperJson")
val paper = configurations.create("paper")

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
    paperJson(project(path = ":modules:hud-paper-json", configuration = "server"))
    paper(project(path = ":modules:hud-paper", configuration = "server"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation(files(legacyPackets))
    implementation("io.netty:netty-codec:4.1.97.Final")
    implementation(project(":modules:hud-client"))
    implementation(project(":apps:bukkit-plugin"))
    implementation(project(":modules:bukkit:api"))
    implementation(project(":modules:bukkit:runtime-contracts"))
    implementation(project(":modules:core"))
    implementation(libs.mockbukkit)
    implementation(libs.kotlinx.coroutines.test)
    implementation("io.papermc.paper:paper-api:${providers.gradleProperty("titleManagerPaperApiVersion").get()}")
    implementation(libs.koin)
    implementation(libs.vault.api)
    implementation(libs.placeholderapi)
    testImplementation(kotlin("test"))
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

val viewer = layout.buildDirectory.dir("viewer")

val prepareViewer = tasks.register<Sync>("prepareViewer") {
    dependsOn(":modules:hud-client:viewerDistribution")
    from(project(":modules:hud-client").layout.buildDirectory.dir("viewer"))
    into(viewer)
}

tasks.register<JavaExec>("runViewer") {
    group = "application"
    description = "Start the local TitleManager HUD viewer and packet inspector."
    dependsOn(prepareViewer)
    classpath = sourceSets.main.get().runtimeClasspath.withStandaloneAdventure()
    mainClass.set("dev.tarkan.titlemanager.simulation.ViewerKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
    workingDir = layout.buildDirectory.dir("viewer-server").get().asFile
    args(viewer.get().asFile.absolutePath, providers.gradleProperty("title").getOrElse("Hello"),
        providers.gradleProperty("openViewer").getOrElse("true"),
        providers.gradleProperty("viewerConfig").map { rootProject.file(it).absolutePath }
            .getOrElse(layout.buildDirectory.dir("viewer-config").get().asFile.absolutePath))
    inputs.files(paper, paperJson, sidebarServers.values)
    doFirst {
        workingDir.mkdirs()
        systemProperty("hud.paper", paper.asPath)
        systemProperty("hud.paperJson", paperJson.asPath)
        sidebarServers.forEach { (version, server) -> systemProperty("hud.spigot.$version", server.asPath) }
    }
}

val spigot17 = sourceSets.create("spigot17") {
    compileClasspath = sidebarServers.getValue("1.17.1")
}
tasks.withType<JavaExec>().configureEach {
    dependsOn(spigot17.classesTaskName)
    systemProperty("hud.spigot17.bridge", spigot17.output.classesDirs.asPath)
}
tasks.test {
    dependsOn(spigot17.classesTaskName)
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
        output.get().asFile.absolutePath
    )
    inputs.files(paper)
    doFirst {
        workingDir.mkdirs()
        systemProperty("hud.paper", paper.asPath)
        systemProperty("hud.build.1.20.4", paper.serverJar().singleFile.serverBuild())
        args(revision.get().trim() + if (status.get().isBlank()) "" else "-dirty")
    }
}
