plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(providers.gradleProperty("titleManagerPaperApiVersion").map { "io.papermc.paper:paper-api:$it" })
    implementation("org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.134.1")
    // Core must arrive transitively. Neither publication belongs on the plugin run classpath.
    compileOnly("dev.tarkan.titlemanager:titlemanager-bukkit-api:${providers.gradleProperty("titleManagerJvmVersion").get()}")
}

val runner = sourceSets.create("runner") { compileClasspath = configurations.compileClasspath.get() }
tasks.register<JavaExec>("runPackaged") {
    // Consumers load through the installed plugin, independently of the test runner.
    dependsOn(tasks.jar)
    classpath = runner.output + configurations.runtimeClasspath.get()
    mainClass.set("RunPlugin")
    args(providers.gradleProperty("pluginJar").get(), tasks.jar.get().archiveFile.get().asFile)
}
