plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "Read Minecraft designs from JSON documents."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("minecraft-json")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(25)
    jvm()
    js { nodejs() }

    sourceSets.commonMain.dependencies {
        api(project(":minecraft:authoring"))
    }
    sourceSets.commonTest.dependencies {
        implementation(project(":minecraft:yaml"))
        implementation(kotlin("test"))
    }
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))
