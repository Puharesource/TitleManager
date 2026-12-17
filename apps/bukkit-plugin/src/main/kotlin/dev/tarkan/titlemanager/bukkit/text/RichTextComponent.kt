package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.api.internal.toComponent
import dev.tarkan.titlemanager.text.RichText
import net.kyori.adventure.text.Component

internal fun RichText.toComponent(formatting: HudFormatting): Component = toComponent(formatting::titleColor, formatting::spriteAtlas, keepFallback = true)
