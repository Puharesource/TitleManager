plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "Resolve host-supplied designs into Minecraft Definitions."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("minecraft-authoring")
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
        api(project(":minecraft:formatting"))
        api(project(":minecraft:expressions"))
        api(project(":minecraft:time"))
    }
    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
    }
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))
