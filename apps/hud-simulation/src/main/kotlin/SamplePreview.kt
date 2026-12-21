package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

private val sampleFiles = mapOf(
    "advanced.yml" to "usingConfig: true\nusingBungeeCord: true",
    "announcements.yml" to "enabled: false",
    "welcome-title.yml" to """
        delayMilliseconds: 0
        title: '&6Ravenhold'
        subtitle: 'Welcome back, %{name}'
        firstJoin:
          delayMilliseconds: 0
          title: '&6Ravenhold'
          subtitle: 'Welcome, %{name}'
    """.trimIndent(),
    "welcome-actionbar.yml" to """
        delayMilliseconds: 0
        title: '%hud_rank% · %{balance} coins'
        firstJoin:
          delayMilliseconds: 0
          title: '%hud_rank% · %{balance} coins'
    """.trimIndent(),
    "player-list.yml" to """
        header: '&6&lRavenhold'
        footer: '&7Lobby &f%{online:lobby}'
    """.trimIndent(),
    "sidebar.yml" to """
        title: '&6Kingdom'
        content: |-
          &7%{world}
          &f%{name}
    """.trimIndent(),
)

internal val viewerProviders = IntegrationResponses(
    balances = mapOf("Alice" to 81.0, "Bob" to 7.0),
    ranks = mapOf("Alice" to "Guide", "Bob" to "Guest"),
    lobbyCount = 31,
)

/** Re-run the same joins on each simulated server. Only the resulting Viewer responses leave the build. */
fun sampleReplays(): JsonObject = withViewerFiles(sampleFiles) { directory ->
    val session = ViewerSession(
        title = null,
        directory = directory,
        initialEnvironment = listOf(
            EnvironmentInput.Join("Alice", returning = false, world = "Keep"),
            EnvironmentInput.Join("Bob", returning = true, world = "Harbor"),
        ),
        integrations = viewerProviders,
    )
    buildJsonObject {
        for (target in titleTargets) {
            val result = session.submit(
                buildJsonObject {
                    put("action", "version")
                    put("version", target.version)
                    put("tick", 22)
                },
            )
            check("warning" !in result) { "${target.version}: ${result["warning"]}" }
            put(target.version, result)
        }
    }
}

fun main(args: Array<String>) {
    File(args.single()).writeText("const sampleReplays = ${sampleReplays()};\n")
}
