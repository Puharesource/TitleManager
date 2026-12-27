plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "Parse Minecraft animation and Placeholder references without consulting providers."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("minecraft-expressions")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(25)
    jvm()
    if (providers.gradleProperty("verifyMacosArm64").isPresent) macosArm64()
    js { nodejs() }

    sourceSets.commonMain.dependencies {
        api(project(":engine:placeholder"))
    }
    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
    }
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))
