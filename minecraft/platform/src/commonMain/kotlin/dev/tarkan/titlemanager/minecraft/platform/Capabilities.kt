package dev.tarkan.titlemanager.minecraft.platform

import kotlin.jvm.JvmField

/** Implement only the contracts the host provides. Libraries can publish additional keys. */
object Capabilities {
    @JvmField
    val titles = Capability<TitleDelivery>("minecraft:titles")

    @JvmField
    val playerData = Capability<PlayerData>("minecraft:player_data")

    @JvmField
    val permissions = Capability<Permissions>("minecraft:permissions")

    @JvmField
    val commands = Capability<Commands>("minecraft:commands")

    @JvmField
    val scheduling = Capability<Scheduler>("minecraft:scheduling")

    @JvmField
    val events = Capability<Events>("minecraft:events")
}

fun interface PlayerData {
    fun name(player: PlayerConnection): String
}

fun interface Permissions {
    fun allows(player: PlayerConnection, permission: String): Boolean
}

/** Dispatch as the supplied player, subject to the host's normal permission checks. */
fun interface Commands {
    fun dispatch(player: PlayerConnection, command: String)
}

fun interface Task {
    fun run()
}

fun interface Scheduler {
    /** Schedule once on the current owner of [player], or globally for null. Close to cancel. */
    fun schedule(player: PlayerConnection?, delayTicks: Long, task: Task): AutoCloseable
}

fun interface DisconnectListener {
    fun disconnected(player: PlayerConnection)
}

fun interface Events {
    /** Close the registration to stop listening. */
    fun onDisconnect(listener: DisconnectListener): AutoCloseable
}
