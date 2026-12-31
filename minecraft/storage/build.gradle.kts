plugins {
    kotlin("jvm")
    `java-library`
    `maven-publish`
}

group = "dev.tarkan.titlemanager"
version = providers.gradleProperty("titleManagerJvmVersion").get()

repositories {
    mavenCentral()
}

dependencies {
    api(project(":minecraft:annotations"))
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
            artifactId = "minecraft-storage"
            pom {
                name.set("TitleManager Minecraft Storage")
                description.set("Order player preference and Welcome history storage on the JVM.")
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
