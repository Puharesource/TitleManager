rootProject.name = "external-consumer"
include("animation", "bom", "bukkit", "color", "conformance", "engine", "expressions", "formatting", "placeholder", "platform", "playback", "presentation", "sidebar", "storage", "text", "yaml")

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
