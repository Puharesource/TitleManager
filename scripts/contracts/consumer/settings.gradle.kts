rootProject.name = "external-consumer"
include("animation", "bukkit", "color", "conformance", "expressions", "formatting", "placeholder", "platform", "playback", "presentation", "sidebar", "text", "yaml")

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven(providers.gradleProperty("repository").get()) }
            filter { includeGroup("dev.tarkan.titlemanager") }
        }
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}
