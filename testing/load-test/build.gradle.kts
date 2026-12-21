plugins {
    kotlin("jvm")
    application
}

repositories { mavenCentral() }
kotlin { jvmToolchain(25) }
dependencies {
    implementation(project(":testing:hud-client"))
    testImplementation(kotlin("test"))
}

tasks.test {
    val directory = layout.buildDirectory.dir("test-markers")
    workingDir = directory.get().asFile
    doFirst { directory.get().asFile.mkdirs() }
}

application { mainClass.set("QuickKt") }
