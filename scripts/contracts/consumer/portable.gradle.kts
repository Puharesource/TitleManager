val feature = project.name

tasks.register("verifyPortableDependencies") {
    val artifacts = when (feature) {
        "animation", "placeholder" -> listOf("engine-$feature", "engine-text")
        "platform" -> listOf("minecraft-platform", "engine-text")
        else -> listOf("engine-$feature")
    }
    val allowed = artifacts.flatMap { artifact ->
        listOf("", "-jvm", "-js").map { suffix -> "dev.tarkan.titlemanager:$artifact$suffix" }
    } + setOf(
        "org.jetbrains.kotlin:kotlin-stdlib",
        "org.jetbrains.kotlin:kotlin-stdlib-js",
        "org.jetbrains.kotlin:kotlin-dom-api-compat",
        "org.jetbrains:annotations",
    )
    val classpaths = listOf("jvmCompileClasspath", "jvmRuntimeClasspath", "jsCompileClasspath", "jsRuntimeClasspath")
    val graphs = classpaths.associateWith { configurations.getByName(it).incoming.resolutionResult }
    doLast {
        for ((name, graph) in graphs) {
            val modules = graph.allComponents.mapNotNull { it.id as? ModuleComponentIdentifier }
            val unexpected = modules.map { "${it.group}:${it.module}" } - allowed
            check(unexpected.isEmpty()) { "Unexpected $feature dependencies on $name: $unexpected" }
        }
    }
}
