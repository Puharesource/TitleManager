plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    // Core must arrive transitively. Neither publication belongs on the plugin run classpath.
    compileOnly("dev.tarkan.titlemanager:titlemanager-bukkit-api:${providers.gradleProperty("titleManagerJvmVersion").get()}")
    runtimeOnly(files(providers.gradleProperty("pluginJar").get()))
}

tasks.register<JavaExec>("runPackaged") {
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("consumer.JavaPlugin")
}
