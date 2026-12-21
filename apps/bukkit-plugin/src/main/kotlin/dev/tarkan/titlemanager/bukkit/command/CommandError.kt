package dev.tarkan.titlemanager.bukkit.command

class CommandError : RuntimeException {
    constructor(message: String) : super(message)

    constructor(message: String, cause: Throwable) : super(message, cause)
}
