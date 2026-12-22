package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarScore
import io.papermc.paper.scoreboard.numbers.NumberFormat
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import org.bukkit.Server
import org.bukkit.scoreboard.Score

/** The plugin shades Adventure. Resolve Paper's own Adventure types once, then
 * pass JSON across that boundary without linking Paper to the shaded classes. */
internal class PaperScoreFormats private constructor() {
    private val type = NumberFormat::class.java
    private val fixed = type.methods.single { it.name == "fixed" }
    private val styled = type.methods.single { it.name == "styled" && !it.isVarArgs }
    private val textPackage = fixed.parameterTypes.single().packageName
    private val gson = type.classLoader.loadClass("$textPackage.serializer.gson.GsonComponentSerializer")
    private val serializer = gson.getMethod("gson").invoke(null)
    private val deserialize = gson.getMethod("deserialize", Any::class.java)
    private val style = type.classLoader.loadClass("$textPackage.Component").getMethod("style")

    private fun component(value: Component) = deserialize.invoke(serializer, GsonComponentSerializer.gson().serialize(value))

    fun apply(score: Score, format: SidebarScore) {
        score.numberFormat(
            when (format) {
                SidebarScore.Native -> null

                SidebarScore.Blank -> NumberFormat.blank()

                is SidebarScore.Fixed -> fixed.invoke(null, component(format.value)) as NumberFormat

                is SidebarScore.Styled -> {
                    val sample = component(Component.text("0").style(format.style))
                    styled.invoke(null, style.invoke(sample)) as NumberFormat
                }
            },
        )
    }

    companion object {
        @Suppress("DEPRECATION")
        fun detect(server: Server): PaperScoreFormats? = try {
            // Some servers expose the signature but reject writes. Probe once
            // on a fresh board with no viewers, before rendering either column.
            val formats = PaperScoreFormats()
            val board = server.scoreboardManager.newScoreboard
            val objective = board.registerNewObjective("probe", "dummy", "probe")
            try {
                formats.apply(objective.getScore("row"), SidebarScore.Blank)
                formats
            } finally {
                objective.unregister()
            }
        } catch (_: LinkageError) {
            null
        } catch (_: ReflectiveOperationException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }
}
