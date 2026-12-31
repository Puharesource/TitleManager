import org.jetbrains.kotlin.gradle.dsl.JsModuleKind

plugins {
    kotlin("multiplatform")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(25)
    jvm()
    js {
        nodejs()
        binaries.executable()
        compilerOptions {
            moduleKind.set(JsModuleKind.MODULE_UMD)
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":minecraft:core"))
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
