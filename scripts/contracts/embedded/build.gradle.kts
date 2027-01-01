import java.util.zip.ZipFile

plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

repositories {
    exclusiveContent {
        forRepository { maven(providers.gradleProperty("repository").get()) }
        filter { includeGroup("dev.tarkan.titlemanager") }
    }
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(25))

val verification = sourceSets.create("verification")
val paper = "io.papermc.paper:paper-api:${providers.gradleProperty("titleManagerPaperApiVersion").get()}"

dependencies {
    compileOnly(paper)
    implementation("dev.tarkan.titlemanager:bukkit-titles:${providers.gradleProperty("titleManagerJvmVersion").get()}")
    add(verification.implementationConfigurationName, paper)
    add(verification.implementationConfigurationName, "org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.134.1")
    add(verification.implementationConfigurationName, files(tasks.shadowJar))
}

tasks.shadowJar {
    relocate("dev.tarkan.titlemanager", "arena.libs.titlemanager")
    relocate("kotlin", "arena.libs.kotlin")
    relocate("org.jetbrains", "arena.libs.jetbrains")
    relocate("org.intellij", "arena.libs.intellij")
    filesMatching("META-INF/*.kotlin_module") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
}

tasks.register<JavaExec>("verifyArena") {
    classpath = verification.runtimeClasspath
    mainClass.set("CheckArena")
    enableAssertions = true

    val jar = tasks.shadowJar.flatMap { it.archiveFile }
    val graph = configurations.runtimeClasspath.get().incoming.resolutionResult
    doFirst {
        val allowed = setOf(
            "dev.tarkan.titlemanager:minecraft-annotations",
            "dev.tarkan.titlemanager:minecraft-annotations-jvm",
            "dev.tarkan.titlemanager:bukkit-titles",
            "dev.tarkan.titlemanager:minecraft-platform",
            "dev.tarkan.titlemanager:minecraft-platform-jvm",
            "dev.tarkan.titlemanager:engine-text",
            "dev.tarkan.titlemanager:engine-text-jvm",
            "org.jetbrains.kotlin:kotlin-stdlib",
            "org.jetbrains:annotations",
        )
        val resolved = graph.allComponents.mapNotNull { it.id as? ModuleComponentIdentifier }
        val unexpected = resolved.map { "${it.group}:${it.module}" } - allowed
        check(unexpected.isEmpty()) { "Unexpected Arena dependencies: $unexpected" }
        ZipFile(jar.get().asFile).use { archive ->
            val classes = archive.entries().asSequence().map { it.name }.filter { it.endsWith(".class") }
            val leaked = classes.firstOrNull { !it.startsWith("arena/") && !it.startsWith("META-INF/") }
            check(leaked == null) { "Unisolated class in Arena: $leaked" }
        }
    }
}

tasks.register<JavaExec>("verifyCoexistence") {
    classpath = verification.runtimeClasspath
    mainClass.set("CheckCoexistence")
    enableAssertions = true
    args(providers.gradleProperty("pluginJar").orElse("").get())
}
