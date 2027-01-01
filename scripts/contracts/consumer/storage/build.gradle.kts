plugins {
    application
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(25))

dependencies {
    implementation("dev.tarkan.titlemanager:minecraft-storage:${providers.gradleProperty("titleManagerJvmVersion").get()}")
}

application {
    mainClass.set("Storage")
}

tasks.named<JavaExec>("run") {
    enableAssertions = true
    val graph = configurations.runtimeClasspath.get().incoming.resolutionResult
    doFirst {
        val allowed = setOf(
            "dev.tarkan.titlemanager:minecraft-annotations",
            "dev.tarkan.titlemanager:minecraft-annotations-jvm",
            "dev.tarkan.titlemanager:minecraft-storage",
            "org.jetbrains.kotlin:kotlin-stdlib",
            "org.jetbrains:annotations",
        )
        val resolved = graph.allComponents.mapNotNull { it.id as? ModuleComponentIdentifier }
        val unexpected = resolved.map { "${it.group}:${it.module}" } - allowed
        check(unexpected.isEmpty()) { "Unexpected storage dependencies: $unexpected" }
    }
}
