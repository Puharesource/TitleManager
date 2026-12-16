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
        content { includeVersion("org.spigotmc", "spigot", "1.17.1-R0.1-SNAPSHOT") }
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

val spigot = configurations.create("spigot") { isTransitive = false }

// Spigot 1.8.8 is a fat jar containing a second Bukkit API, Guava, Gson and Netty.
val legacyPackets = tasks.register<Jar>("legacyPackets") {
    archiveClassifier.set("legacy-packets")
    from(provider { spigot.map { zipTree(it) } }) {
        include("net/minecraft/server/v1_8_R3/**", "com/mojang/authlib/**")
        exclude("**/EntityPlayer.class", "**/PlayerConnection.class")
    }
}

val paperJson = configurations.create("paperJson")
val paper = configurations.create("paper")
val sidebarServers = mapOf("1.8.8" to spigot) + listOf("1.12.2", "1.13", "1.17.1").associateWith { version ->
    configurations.create("sidebar$version") { isTransitive = false }.also {
        dependencies.add(it.name, "org.spigotmc:spigot:$version-R0.1-SNAPSHOT")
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
    paperJson(project(path = ":modules:hud-paper-json", configuration = "server"))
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
    runtimeOnly(libs.vault.api)
    runtimeOnly(libs.placeholderapi)
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

tasks.test {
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
    classpath = sourceSets.main.get().runtimeClasspath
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
