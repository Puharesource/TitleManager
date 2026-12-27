package dev.tarkan.titlemanager.minecraft.platform

// A queue belongs to one JS event loop.
internal actual inline fun <T> locked(monitor: Any, action: () -> T): T = action()
