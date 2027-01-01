plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "Compose Minecraft platform capabilities and deliver timed Titles."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("minecraft-platform")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(25)
    jvm()
    js { nodejs() }

    sourceSets.commonMain.dependencies {
        api(project(":minecraft:annotations"))
        api(project(":engine:text"))
    }
    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
    }
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))
