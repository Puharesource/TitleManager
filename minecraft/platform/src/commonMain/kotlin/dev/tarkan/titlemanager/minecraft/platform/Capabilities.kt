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
    val worldExecution = Capability<WorldExecutor>("minecraft:world_execution")

    @JvmField
    val backgroundExecution = Capability<BackgroundExecutor>("minecraft:background_execution")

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
    /**
     * Schedule once on the owner of the exact [player] connection at execution time, or globally for null.
     * Keep ownership for the duration of the callback. A zero delay may run inline on the owner.
     * Allow concurrent submissions, close to cancel and throw if scheduling fails.
     */
    fun schedule(player: PlayerConnection?, delayTicks: Long, task: Task): AutoCloseable
}

fun interface WorldExecutor {
    /** Execute once on the current owner of the host's world ID. Close to cancel. */
    fun execute(worldId: String, task: Task): AutoCloseable
}

fun interface BackgroundExecutor {
    /** Execute once away from server state. Close to cancel. */
    fun execute(task: Task): AutoCloseable
}

fun interface DisconnectListener {
    fun disconnected(player: PlayerConnection)
}

fun interface Events {
    /** Close the registration to stop listening. */
    fun onDisconnect(listener: DisconnectListener): AutoCloseable
}
