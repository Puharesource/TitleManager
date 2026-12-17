package dev.tarkan.titlemanager.bukkit.text

import net.kyori.adventure.text.`object`.PlayerHeadObjectContents
import org.bukkit.entity.Player

/** One snapshot per connection. Never complete profiles or look up other accounts during delivery. */
internal class RecipientPortrait(private val player: Player) {
    private val skin by lazy {
        try {
            // Copy the strings across Paper's Adventure boundary, preserving any signature.
            player.playerProfile.properties.firstOrNull { it.name == "textures" }?.let {
                PlayerHeadObjectContents.property(it.name, it.value, it.signature)
            }
        } catch (_: LinkageError) {
            // Bukkit without Paper's profile API. Leave resolution to the client.
            null
        }
    }

    fun label(head: PlayerHeadObjectContents): String? =
        head.name() ?: if (head.id() == player.uniqueId) player.name else null

    fun resolve(head: PlayerHeadObjectContents): PlayerHeadObjectContents? {
        if (head.profileProperties().isNotEmpty()) return null
        if (head.id() != player.uniqueId && !player.name.equals(head.name(), ignoreCase = true)) return null
        val textures = skin ?: return null
        return head.toBuilder().name(player.name).id(player.uniqueId).profileProperty(textures).build()
    }
}
