val feature = project.name

tasks.register("verifyPortableDependencies") {
    val artifacts = when (feature) {
        "engine" -> listOf("engine", "engine-color", "engine-playback", "engine-animation", "engine-placeholder", "engine-text")

        "animation", "placeholder" -> listOf("engine-$feature", "engine-text")

        "expressions" -> listOf("minecraft-expressions", "engine-placeholder", "engine-text")

        "platform" -> listOf("minecraft-platform", "minecraft-annotations", "engine-text")

        "formatting" -> listOf("minecraft-$feature", "engine-text")

        "playback" -> listOf("engine-playback", "engine-animation", "engine-placeholder", "engine-text")

        "conformance" -> listOf("platform-conformance", "minecraft-sidebar", "minecraft-platform", "minecraft-annotations", "engine-playback", "engine-placeholder", "engine-animation", "engine-text")

        "authoring" -> listOf(
            "minecraft-authoring", "minecraft-time", "minecraft-expressions", "minecraft-formatting", "minecraft-sidebar", "minecraft-platform", "minecraft-annotations",
            "engine-playback", "engine-placeholder", "engine-animation", "engine-text",
        )

        "time" -> listOf("minecraft-time")

        "sidebar" -> listOf("minecraft-sidebar", "minecraft-platform", "minecraft-annotations", "engine-playback", "engine-placeholder", "engine-animation", "engine-text")

        "presentation" -> listOf("engine-animation", "engine-color", "engine-text")

        else -> listOf("engine-$feature")
    }
    val native = feature == "presentation" && providers.gradleProperty("verifyMacosArm64").isPresent
    val suffixes = mutableListOf("", "-jvm", "-js")
    if (native) suffixes.add("-macosArm64")
    val allowed = artifacts.flatMap { artifact ->
        suffixes.map { suffix -> "dev.tarkan.titlemanager:$artifact$suffix" }
    } + setOf(
        "org.jetbrains.kotlin:kotlin-stdlib",
        "org.jetbrains.kotlin:kotlin-stdlib-js",
        "org.jetbrains.kotlin:kotlin-dom-api-compat",
        "org.jetbrains:annotations",
    )
    val classpaths = mutableListOf("jvmCompileClasspath", "jvmRuntimeClasspath", "jsCompileClasspath", "jsRuntimeClasspath")
    if (native) {
        classpaths.add("macosArm64CompileKlibraries")
    }
    // Reading the graph alone silently skips unresolved transitive artifacts.
    inputs.files(classpaths.map { configurations.getByName(it) })
    val graphs = classpaths.associateWith { configurations.getByName(it).incoming.resolutionResult }
    doLast {
        for ((name, graph) in graphs) {
            val modules = graph.allComponents.mapNotNull { it.id as? ModuleComponentIdentifier }
            if (feature == "engine") {
                val resolved = modules.filter { it.group == "dev.tarkan.titlemanager" }
                    .map { it.module.removeSuffix("-jvm").removeSuffix("-js") }
                check(resolved.containsAll(artifacts)) { "Incomplete engine on $name: ${artifacts - resolved.toSet()}" }
            }
            val unexpected = modules.map { "${it.group}:${it.module}" } - allowed
            check(unexpected.isEmpty()) { "Unexpected $feature dependencies on $name: $unexpected" }
        }
    }
}
