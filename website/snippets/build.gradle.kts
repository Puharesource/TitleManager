import java.util.Properties

plugins {
    kotlin("jvm") version "2.5.0"
}

val versions = Properties().apply {
    file("../../gradle.properties").inputStream().use { load(it) }
}
val snippets = file("../../build/site-snippets")
check(snippets.resolve("java/JavaSamples.java").isFile && snippets.resolve("kotlin/KotlinSamples.kt").isFile) {
    "Run bun verify-snippets.ts from website first"
}

kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDir(snippets.resolve("kotlin")) }
}
sourceSets.main { java.srcDir(snippets.resolve("java")) }

dependencies {
    compileOnly(platform("dev.tarkan.titlemanager:titlemanager-bom:${versions.getProperty("titleManagerJvmVersion")}"))
    compileOnly("dev.tarkan.titlemanager:titlemanager-bukkit-api")
    compileOnly("io.papermc.paper:paper-api:${versions.getProperty("titleManagerPaperApiVersion")}")
}
