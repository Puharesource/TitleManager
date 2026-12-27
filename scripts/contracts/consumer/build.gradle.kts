plugins {
    kotlin("multiplatform") version "2.5.0"
    kotlin("jvm") version "2.5.0" apply false
}

kotlin {
    jvmToolchain(25)
    jvm {
        mainRun { mainClass.set("DemoKt") }
    }
    js { nodejs() }

    sourceSets.commonMain.dependencies {
        implementation("dev.tarkan.titlemanager:titlemanager-core:${providers.gradleProperty("titleManagerCoreVersion").get()}")
    }
}
