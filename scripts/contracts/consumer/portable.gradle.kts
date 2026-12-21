val feature = project.name

tasks.register("verifyPortableDependencies") {
    val allowed = setOf(
        "dev.tarkan.titlemanager:engine-$feature",
        "dev.tarkan.titlemanager:engine-$feature-jvm",
        "dev.tarkan.titlemanager:engine-$feature-js",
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
