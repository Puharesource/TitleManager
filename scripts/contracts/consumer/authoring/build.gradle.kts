plugins {
    kotlin("multiplatform")
}

kotlin {
    jvmToolchain(25)
    jvm {
        mainRun { mainClass.set("LinesDemoKt") }
    }
    js { nodejs() }

    sourceSets.commonMain.dependencies {
        implementation("dev.tarkan.titlemanager:minecraft-authoring:${providers.gradleProperty("titleManagerCoreVersion").get()}")
    }
}

apply(from = rootProject.file("portable.gradle.kts"))
