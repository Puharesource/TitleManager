package dev.tarkan.titlemanager.minecraft.platform

internal actual inline fun <T> locked(monitor: Any, action: () -> T): T = synchronized(monitor, action)
