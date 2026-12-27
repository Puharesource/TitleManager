package dev.tarkan.titlemanager.simulation.v1p20r3

import io.papermc.paper.scoreboard.numbers.NumberFormat
import io.papermc.paper.util.PaperScoreboardFormat
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.minecraft.network.protocol.game.ClientboundSetScorePacket

/** Cross the isolated server loader with JSON and use CraftScore's own conversion. */
object ScoreWriter {
    @JvmStatic
    fun packet(
        entry: String,
        objective: String,
        score: Int,
        present: Boolean,
        fixed: String?,
        styled: String?,
    ): ClientboundSetScorePacket {
        val format = when {
            !present -> null
            fixed != null -> NumberFormat.fixed(GsonComponentSerializer.gson().deserialize(fixed))
            styled != null -> NumberFormat.styled(GsonComponentSerializer.gson().deserialize(styled).style())
            else -> NumberFormat.blank()
        }
        return ClientboundSetScorePacket(entry, objective, score, null, format?.let(PaperScoreboardFormat::asVanilla))
    }
}
