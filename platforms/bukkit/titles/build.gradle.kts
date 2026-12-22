plugins {
    kotlin("jvm")
    `java-library`
    `maven-publish`
}

group = "dev.tarkan.titlemanager"
version = providers.gradleProperty("titleManagerJvmVersion").get()

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    api(project(":minecraft:platform"))
    compileOnly("io.papermc.paper:paper-api:${providers.gradleProperty("titleManagerPaperApiVersion").get()}")
}

kotlin {
    jvmToolchain(25)
}

java {
    withSourcesJar()
}

publishing {
    repositories {
        maven {
            name = "titleManagerLocal"
            url = layout.buildDirectory.dir("titlemanager-local-maven").get().asFile.toURI()
        }
    }
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "bukkit-titles"
            pom {
                name.set("TitleManager Bukkit Titles")
                description.set("Deliver portable Minecraft Titles to a Bukkit player connection.")
                url.set("https://titlemanager.tarkan.dev")
                licenses {
                    license {
                        name.set("Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                    }
                }
            }
        }
    }
}
