import org.jetbrains.kotlin.gradle.dsl.JsModuleKind

plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "Evaluate typed placeholders and render literal or structured text."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("engine-placeholder")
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
            name = "@titlemanager/placeholder"
            customField("description", requireNotNull(project.description))
            customField("license", "Apache-2.0")
            customField("sideEffects", false)
            customField("type", "module")
            customField("keywords", listOf("titlemanager", "placeholder", "text", "kotlin", "typescript"))
            customField(
                "repository",
                mapOf(
                    "type" to "git",
                    "url" to "https://github.com/Puharesource/TitleManager.git",
                ),
            )
        }
    }

    sourceSets.commonMain.dependencies {
        api(project(":engine:text"))
    }

    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
    }

    jvmToolchain(25)
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))
