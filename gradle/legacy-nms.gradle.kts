group = "dev.tarkan.titlemanager"
version = providers.gradleProperty("titleManagerJvmVersion").get()

repositories {
    mavenCentral()

    maven {
        name = "elmakers"
        url = uri("https://maven.elmakers.com/repository/")
    }

    maven {
        name = "spigotmc"
        url = uri("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    }
}

dependencies {
    add("implementation", project(":platforms:bukkit:nms:legacy-common"))
    add("testImplementation", "org.jetbrains.kotlin:kotlin-test")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

extensions.configure<JavaPluginExtension> {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}
