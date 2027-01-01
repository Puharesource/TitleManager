import org.jetbrains.kotlin.gradle.dsl.JsModuleKind

plugins {
    kotlin("multiplatform")
    `maven-publish`
    id("org.jetbrains.dokka")
}

group = "dev.tarkan.titlemanager"
description = "Read Minecraft formatting as portable Rich text."
version = providers.gradleProperty("titleManagerCoreVersion").get()

base {
    archivesName.set("minecraft-formatting")
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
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
            name = "@titlemanager/formatting"
            customField("description", requireNotNull(project.description))
            customField("license", "Apache-2.0")
            customField("sideEffects", false)
            customField("type", "module")
            customField("keywords", listOf("titlemanager", "text", "formatting", "kotlin", "typescript"))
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

    sourceSets.jvmTest.dependencies {
        implementation(project(":platforms:bukkit:api"))
        implementation("io.papermc.paper:paper-api:${providers.gradleProperty("titleManagerPaperApiVersion").get()}")
    }

    jvmToolchain(25)
}

apply(from = rootProject.file("gradle/publish-multiplatform.gradle.kts"))

// Compare the packaged Adventure parser with the Paper reference on the same fixtures.
tasks.named<Test>("jvmTest") {
    val pluginJar = project(":apps:bukkit-plugin").tasks.named<Jar>("shadowJar").flatMap { it.archiveFile }
    inputs.file(pluginJar)
    systemProperty("hud.plugin", pluginJar.get().asFile.absolutePath)
}
