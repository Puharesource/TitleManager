rootProject.name = "external-consumer"
include("bukkit", "color", "text")

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven(providers.gradleProperty("repository").get()) }
            filter { includeGroup("dev.tarkan.titlemanager") }
        }
        mavenCentral()
    }
}
