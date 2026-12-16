import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import java.util.jar.JarFile

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.elmakers.com/repository/") {
        content { includeModule("org.spigotmc", "spigot") }
    }
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://jitpack.io") {
        content { includeModule("com.github.MilkBowl", "VaultAPI") }
    }
    maven("https://repo.extendedclip.com/releases/")
}

val spigot = configurations.create("spigot") { isTransitive = false }

// Spigot 1.8.8 is a fat jar containing a second Bukkit API, Guava, Gson and Netty.
val legacyPackets = tasks.register<Jar>("legacyPackets") {
    archiveClassifier.set("legacy-packets")
    from(provider { spigot.map { zipTree(it) } }) {
        include("net/minecraft/server/v1_8_R3/**", "com/mojang/authlib/**")
        exclude("**/EntityPlayer.class", "**/PlayerConnection.class")
    }
}

val paper = configurations.create("paper")
val sidebarServers = mapOf("1.8.8" to spigot) + listOf("1.12.2", "1.13").associateWith { version ->
    configurations.create("sidebar$version") { isTransitive = false }.also {
        dependencies.add(it.name, "org.spigotmc:spigot:$version-R0.1-SNAPSHOT")
    }
}

// Compile the connection fixture against the actual packet signature. The server
// jar only enters the isolated class loader at runtime.
val paperServer = paper.filter { file ->
    file.isFile && JarFile(file).use { it.getEntry("net/minecraft/network/protocol/Packet.class") != null }
}

fun File.serverBuild(): String = JarFile(this).use {
    it.manifest.mainAttributes.getValue("Implementation-Version")
}

dependencies {
    compileOnly(paperServer)
    paper(project(path = ":modules:hud-paper", configuration = "server"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    spigot("org.spigotmc:spigot:1.8.8-R0.1-SNAPSHOT")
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
    inputs.files(sidebarServers.values, paper)
    doFirst {
        workingDir.mkdirs()
        systemProperty("hud.paper", paper.asPath)
        sidebarServers.forEach { (version, server) -> systemProperty("hud.spigot.$version", server.asPath) }
        sidebarServers.forEach { (version, server) ->
            systemProperty("hud.build.$version", server.singleFile.serverBuild())
        }
        systemProperty("hud.build.1.20.4", paperServer.singleFile.serverBuild())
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
    inputs.files(paper, sidebarServers.values)
    doFirst {
        workingDir.mkdirs()
        systemProperty("hud.paper", paper.asPath)
        sidebarServers.forEach { (version, server) -> systemProperty("hud.spigot.$version", server.asPath) }
    }
}
