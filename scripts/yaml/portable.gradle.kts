plugins {
    kotlin("multiplatform") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(25)
    jvm()
    js { nodejs() }
    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
        implementation("com.charleskorn.kaml:kaml:0.104.0")
        implementation("it.krzeminski:snakeyaml-engine-kmp:4.0.1")
    }
}
