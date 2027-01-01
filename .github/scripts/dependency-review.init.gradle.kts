import groovy.json.JsonOutput
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.repositories.MavenArtifactRepository
import org.gradle.api.artifacts.result.ResolvedComponentResult

// Gradle 9 exposes the selected repository only on the implementation.
// If it changes, leave provenance unavailable instead of assuming repository order.
fun ResolvedComponentResult.sourceUrl(repositories: RepositoryHandler): String? {
    val name = runCatching { javaClass.getMethod("getRepositoryName").invoke(this) as? String }.getOrNull()
    val uri = (name?.let { repositories.findByName(it) } as? MavenArtifactRepository)?.url
    return uri?.takeIf { it.userInfo == null && it.query == null }?.toString()
}

gradle.afterProject {
    val plugin = path == ":apps:bukkit-plugin"
    val selected = when {
        plugin -> listOf("compileClasspath", "runtimeClasspath", "testCompileClasspath", "testRuntimeClasspath")
        path.startsWith(":platforms:bukkit:nms:legacy:") -> listOf("compileClasspath")
        path == ":testing:hud-simulation" -> configurations.names.filter { it.startsWith("sidebar") }
        else -> return@afterProject
    }
    val owner = path
    val output = file(providers.gradleProperty("dependencyReviewDirectory").get())
    val sources = repositories
    val inputs = selected.associateWith { configurations.getByName(it).incoming }
    tasks.register("dependencyReviewInputs") {
        doLast {
            inputs.forEach { (name, incoming) ->
                val components = incoming.resolutionResult.allComponents.associateBy { it.id }
                val root = incoming.resolutionResult.rootComponent.get().id
                // Metadata-only coordinates (including KMP modules) can redirect to a JVM artifact.
                val direct = components.values.filter { component ->
                    component.id is ModuleComponentIdentifier &&
                        component.dependents.any { !it.isConstraint && it.from.id == root }
                }.associate { it.id.displayName to it.sourceUrl(sources) }
                val inventory = incoming.artifacts.artifacts.mapNotNull { artifact ->
                    val id = artifact.id.componentIdentifier as? ModuleComponentIdentifier ?: return@mapNotNull null
                    if (!plugin && (id.group != "org.spigotmc" || id.module != "spigot")) return@mapNotNull null
                    val component = components.getValue(id)
                    mapOf(
                        "id" to id.displayName,
                        "repository" to component.sourceUrl(sources),
                        "file" to artifact.file.absolutePath,
                    )
                }
                output.resolve("${owner.replace(':', '-')}-$name.json").writeText(
                    JsonOutput.toJson(mapOf("owner" to "$owner:$name", "direct" to direct, "artifacts" to inventory)),
                )
            }
        }
    }
}
