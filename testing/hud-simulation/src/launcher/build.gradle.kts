plugins {
    java
    kotlin("jvm") version "2.5.0" apply false
}

apply(from = "servers.gradle.kts")

tasks.register<JavaExec>("openViewer") {
    classpath = fileTree("lib") + files(tasks.named("legacyPackets"))
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
    systemProperty("hud.spigot17.bridge", file("bridge").absolutePath)
    mainClass.set("dev.tarkan.titlemanager.simulation.ViewerKt")
    workingDir = layout.buildDirectory.dir("viewer-server").get().asFile
    args(file("viewer").absolutePath, "packages", providers.gradleProperty("openViewer").getOrElse("true"))
}
