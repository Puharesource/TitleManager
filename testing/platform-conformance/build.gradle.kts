plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "Test Minecraft adapters against the platform and HUD contracts."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("platform-conformance")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(25)
    jvm()
    js { nodejs() }

    sourceSets.commonMain.dependencies {
        api(project(":minecraft:sidebar"))
    }
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))
