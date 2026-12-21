import org.jetbrains.kotlin.gradle.dsl.JsModuleKind

plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "The complete portable TitleManager presentation engine."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("engine")
}

repositories {
    mavenCentral()
}

kotlin {
    jvm()
    if (providers.gradleProperty("verifyMacosArm64").isPresent) macosArm64()
    js {
        binaries.library()
        generateTypeScriptDefinitions()
        nodejs()
        compilerOptions {
            moduleKind.set(JsModuleKind.MODULE_ES)
        }
        compilations["main"].packageJson {
            name = "@titlemanager/engine"
            customField("description", requireNotNull(project.description))
            customField("license", "Apache-2.0")
            customField("type", "module")
        }
    }

    sourceSets.commonMain.dependencies {
        api(project(":engine:color"))
        api(project(":engine:playback"))
    }

    jvmToolchain(25)
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))
