val feature = project.name

tasks.register("verifyPortableDependencies") {
    val libraries = when (feature) {
        "animation" -> listOf(feature, "text")
        "presentation" -> listOf("animation", "color", "text")
        else -> listOf(feature)
    }
    val native = feature == "presentation" && providers.gradleProperty("verifyMacosArm64").isPresent
    val suffixes = mutableListOf("", "-jvm", "-js")
    if (native) suffixes.add("-macosArm64")
    val allowed = libraries.flatMap { library ->
        suffixes.map { suffix -> "dev.tarkan.titlemanager:engine-$library$suffix" }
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
    val graphs = classpaths.associateWith { configurations.getByName(it).incoming.resolutionResult }
    doLast {
        for ((name, graph) in graphs) {
            val modules = graph.allComponents.mapNotNull { it.id as? ModuleComponentIdentifier }
            val unexpected = modules.map { "${it.group}:${it.module}" } - allowed
            check(unexpected.isEmpty()) { "Unexpected $feature dependencies on $name: $unexpected" }
        }
    }
}
