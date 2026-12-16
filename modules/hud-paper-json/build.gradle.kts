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

kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDir("../hud-paper/src/shared/kotlin") }
}

// Resolve this with the target Paper API, isolated from MockBukkit's newer API.
configurations.create("server") {
    isCanBeResolved = false
    outgoing.artifact(tasks.jar)
    outgoing.artifacts(configurations.compileClasspath)
}
