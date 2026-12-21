plugins {
    kotlin("multiplatform")
}

kotlin {
    jvmToolchain(25)
    jvm {
        mainRun { mainClass.set("ExpressionsDemoKt") }
    }
    js { nodejs() }

    sourceSets.commonMain.dependencies {
        implementation("dev.tarkan.titlemanager:minecraft-expressions:${providers.gradleProperty("titleManagerCoreVersion").get()}")
    }
}

apply(from = rootProject.file("portable.gradle.kts"))
