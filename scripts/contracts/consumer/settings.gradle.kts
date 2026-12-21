rootProject.name = "external-consumer"
include("animation", "authoring", "bom", "bukkit", "color", "conformance", "engine", "expressions", "formatting", "json", "placeholder", "platform", "playback", "presentation", "sidebar", "storage", "text", "time", "yaml")

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository {
                maven(providers.gradleProperty("repository").get()) {
                    if (providers.gradleProperty("mavenOnly").isPresent) {
                        metadataSources {
                            mavenPom()
                            ignoreGradleMetadataRedirection()
                        }
                    }
                }
            }
            filter { includeGroup("dev.tarkan.titlemanager") }
        }
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}
