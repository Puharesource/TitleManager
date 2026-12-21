plugins {
    kotlin("multiplatform")
}

kotlin {
    jvmToolchain(25)
    jvm {
        mainRun { mainClass.set("ColorDemoKt") }
    }
    js { nodejs() }

    sourceSets.commonMain.dependencies {
        implementation("dev.tarkan.titlemanager:engine-color:${providers.gradleProperty("titleManagerCoreVersion").get()}")
    }
}

tasks.register("verifyPortableDependencies") {
    val allowed = setOf(
        "dev.tarkan.titlemanager:engine-color",
        "dev.tarkan.titlemanager:engine-color-jvm",
        "dev.tarkan.titlemanager:engine-color-js",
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
            check(unexpected.isEmpty()) { "Unexpected color dependencies on $name: $unexpected" }
        }
    }
}
