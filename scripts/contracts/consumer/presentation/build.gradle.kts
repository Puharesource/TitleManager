plugins {
    kotlin("multiplatform")
}

kotlin {
    jvmToolchain(25)
    jvm {
        mainRun { mainClass.set("ReplayKt") }
    }
    js { nodejs() }
    if (providers.gradleProperty("verifyMacosArm64").isPresent) {
        macosArm64 {
            binaries.executable()
        }
    }

    sourceSets.commonMain.dependencies {
        val version = providers.gradleProperty("titleManagerCoreVersion").get()
        implementation("dev.tarkan.titlemanager:engine-animation:$version")
        implementation("dev.tarkan.titlemanager:engine-color:$version")
    }
}

apply(from = rootProject.file("portable.gradle.kts"))
