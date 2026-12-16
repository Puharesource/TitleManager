plugins {
    kotlin("jvm")
    application
}

repositories { mavenCentral() }
kotlin { jvmToolchain(25) }
dependencies { implementation(project(":modules:hud-client")) }
application { mainClass.set("QuickKt") }
