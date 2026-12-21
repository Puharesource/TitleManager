plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "Minecraft tick and elapsed clocks, durations, formatting and Countdown playback."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("minecraft-time")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(25)
    jvm()
    if (providers.gradleProperty("verifyMacosArm64").isPresent) macosArm64()
    js { nodejs() }

    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
    }
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))
