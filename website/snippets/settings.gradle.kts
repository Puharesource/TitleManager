rootProject.name = "website-snippets"

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven(file("../../build/maven-repository")) }
            filter { includeGroup("dev.tarkan.titlemanager") }
        }
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}
