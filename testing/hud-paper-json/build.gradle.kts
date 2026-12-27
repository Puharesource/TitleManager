plugins {
    kotlin("jvm")
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    paperweight.paperDevBundle("1.20.2-R0.1-SNAPSHOT")
}

// Compile the same reference writer against each server in its own versioned package.
val paperWriter = tasks.register<Sync>("paperWriter") {
    from("../hud-paper/src/shared/kotlin")
    into(layout.buildDirectory.dir("generated/paperWriter"))
    filter { line -> line.replace("package dev.tarkan.titlemanager.simulation.v1p20r3", "package dev.tarkan.titlemanager.simulation.v1p20r2") }
}

kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDir(paperWriter) }
}

// Resolve this with the target Paper API, isolated from MockBukkit's newer API.
configurations.create("server") {
    isCanBeResolved = false
    outgoing.artifact(tasks.jar)
    outgoing.artifacts(configurations.compileClasspath)
}
