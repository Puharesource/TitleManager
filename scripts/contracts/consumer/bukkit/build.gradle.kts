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
    runtimeOnly(files(providers.gradleProperty("pluginJar")))
}

tasks.register<JavaExec>("runPackaged") {
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("consumer.JavaPlugin")
}
