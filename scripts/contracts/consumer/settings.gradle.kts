rootProject.name = "external-consumer"
include("animation", "bukkit", "color", "expressions", "placeholder", "platform", "presentation", "text")

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven(providers.gradleProperty("repository").get()) }
            filter { includeGroup("dev.tarkan.titlemanager") }
        }
        mavenCentral()
    }
}
