package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Packet
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.permissions.PermissionAttachment
import org.bukkit.plugin.Plugin
import org.bukkit.scoreboard.Scoreboard
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.util.UUID

internal enum class PlayerInfo { ADD, LATENCY, REMOVE }

open class SimulatedPlayer(server: ServerMock, name: String, send: (Packet) -> Unit) :
    PlayerMock(server, name, UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray())) {
    // A scheduled send on an old connection must never reach a later session with the same UUID.
    protected val deliver: (Packet) -> Unit = { packet -> if (isOnline) send(packet) }
    var healthReads = 0
        private set
    var maximumHealthReads = 0
        private set
    var absorptionReads = 0
        private set

    override fun getHealth() = super.getHealth().also { healthReads++ }
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun getMaxHealth() = super.getMaxHealth().also { maximumHealthReads++ }
    override fun getAbsorptionAmount() = super.getAbsorptionAmount().also { absorptionReads++ }

    var progressReads = 0
        private set
    var levelCostReads = 0
        private set
    var totalExperienceReads = 0
        private set

    override fun getExp() = super.getExp().also { progressReads++ }
    override fun getExpToLevel() = super.getExpToLevel().also { levelCostReads++ }
    override fun getTotalExperience() = super.getTotalExperience().also { totalExperienceReads++ }

    var foodReads = 0
        private set
    var airReads = 0
        private set
    var maximumAirReads = 0
        private set

    override fun getFoodLevel() = super.getFoodLevel().also { foodReads++ }
    override fun getRemainingAir() = super.getRemainingAir().also { airReads++ }
    override fun getMaximumAir() = super.getMaximumAir().also { maximumAirReads++ }

    var uuidReads = 0
        private set
    var localeReads = 0
        private set
    var sprintReads = 0
        private set

    override fun getUniqueId() = super.getUniqueId().also { uuidReads++ }
    override fun locale() = super.locale().also { localeReads++ }
    override fun isSprinting() = super.isSprinting().also { sprintReads++ }

    var locationReads = 0
        private set

    override fun getLocation() = super.getLocation().also { locationReads++ }

    private var latency = 0
    private var grants: PermissionAttachment? = null

    override fun setScoreboard(board: Scoreboard) {
        if (scoreboard === board) return
        (scoreboard as? DeliveryScoreboard)?.detach(this)
        super.setScoreboard(board)
        (board as? DeliveryScoreboard)?.attach(this) { id, payload ->
            deliver(Packet(server.scheduler.currentTick, name, id, payload))
        }
    }

    internal open fun playerInfo(action: PlayerInfo, subject: SimulatedPlayer) {
        error("Player info is unavailable for ${server.bukkitVersion}")
    }

    internal var returning = false

    private var connected = true

    override fun isOnline() = connected && super.isOnline()

    override fun disconnect(): Boolean {
        connected = false
        return super.disconnect()
    }

    override fun hasPlayedBefore() = returning

    override fun getPing() = latency

    internal fun snapshot() = PlayerState(
        name, PlainTextComponentSerializer.plainText().serialize(displayName()), health, ping,
        grants?.permissions?.keys?.toSet().orEmpty(), world.name
    )

    internal fun update(change: EnvironmentInput.Player, plugin: Plugin?) {
        val (_, displayName, health, ping, permissions) = change
        if (displayName != null) displayName(Component.text(displayName))
        if (health != null) {
            require(health in 0.0..20.0) { "Health must be between 0 and 20." }
            this.health = health
        }
        if (ping != null) {
            require(ping >= 0) { "Ping must be non-negative." }
            latency = ping
        }
        if (permissions != null) {
            grants?.remove()
            grants = addAttachment(requireNotNull(plugin) { "Permissions require a plugin scenario" }).apply { permissions.forEach { setPermission(it, true) } }
        }
    }
}
