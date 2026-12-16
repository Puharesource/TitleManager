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
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// UMD modules can run directly from a local file alongside traces.js.
tasks.register<Sync>("viewerDistribution") {
    from(tasks.named("compileProductionExecutableKotlinJs")) {
        include("*.js")
    }
    from("src/jsMain/resources")
    from(rootProject.file("docs/site/static/fonts/minecraft")) {
        into("fonts")
    }
    into(layout.buildDirectory.dir("viewer"))
}
