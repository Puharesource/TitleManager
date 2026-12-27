package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.runtime.hudTextSerializer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent

object ComponentSerializer {
    fun deserialize(input: String): TextComponent = hudTextSerializer.deserialize(input)

    fun serialize(component: Component): String = hudTextSerializer.serialize(component)
}
