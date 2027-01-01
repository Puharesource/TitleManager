package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.ActionbarSuspension
import dev.tarkan.titlemanager.hud.Packet
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.World
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.bukkit.permissions.PermissionAttachment
import org.bukkit.plugin.Plugin
import org.bukkit.scoreboard.Scoreboard
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import org.mockbukkit.mockbukkit.world.WorldMock
import java.util.Locale

internal enum class PlayerInfo { ADD, LATENCY, REMOVE }

open class SimulatedPlayer(server: ServerMock, name: String, send: (Packet) -> Unit) : PlayerMock(server, name, (server as SimulatedServer).playerId(name)) {
    // A scheduled send on an old connection must never reach a later session with the same UUID.
    protected val deliver: (Packet) -> Unit = { packet -> if (isOnline) send(packet) }
    internal fun deliverBossBar(id: Int, bytes: ByteArray) = deliver(Packet(server.scheduler.currentTick, name, id, bytes))
    var profileReads = 0
        private set
    var healthReads = 0
        private set
    var maximumHealthReads = 0
        private set
    var absorptionReads = 0
        private set

    override fun sendPluginMessage(source: Plugin, channel: String, message: ByteArray) {
        if (channel == "BungeeCord") {
            (server as SimulatedServer).integrations.request(this, message)
        } else {
            super.sendPluginMessage(source, channel, message)
        }
    }

    override fun getPlayerProfile() = super.getPlayerProfile().also { profileReads++ }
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
    internal var actionbarSuspension: ActionbarSuspension? = null

    // A native bar from another plugin stays outside TitleManager's visibility limit.
    private var quest: BossBar? = null

    internal fun showPluginBossBar(enabled: Boolean) {
        if (enabled == (quest != null)) return
        if (!enabled) {
            quest?.removePlayer(this)
            quest = null
        } else if (titleTarget(server.bukkitVersion.substringBefore('-')).release.protocol >= 107) {
            quest = server.createBossBar("Quest", BarColor.PURPLE, BarStyle.SEGMENTED_6).also {
                it.progress = 0.5
                it.addPlayer(this)
            }
        }
    }

    private var connected = true

    override fun isOnline() = connected && super.isOnline()

    override fun disconnect(): Boolean {
        connected = false
        showPluginBossBar(false)
        return super.disconnect()
    }

    override fun hasPlayedBefore() = returning

    override fun getPing() = latency

    internal fun snapshot() = snapshot(location)

    private fun snapshot(at: Location) = PlayerState(
        name = name, displayName = PlainTextComponentSerializer.plainText().serialize(displayName()),
        permissions = grants?.permissions?.keys?.toSet().orEmpty(), ping = ping, uuid = uniqueId.toString(),
        health = health, maxHealth = maxHealth, absorption = absorptionAmount,
        level = level, xpProgress = exp, totalXp = totalExperience,
        food = foodLevel, saturation = saturation, exhaustion = exhaustion, air = remainingAir, maxAir = maximumAir,
        gamemode = gameMode.name.lowercase(), locale = locale().toString().lowercase(),
        flying = isFlying, sneaking = isSneaking, sprinting = isSprinting, swimming = isSwimming, op = isOp,
        actionbarSuspended = actionbarSuspension != null, pluginBossBar = quest != null,
        world = world.name, x = at.x, y = at.y, z = at.z, yaw = at.yaw, pitch = at.pitch,
        biome = world.getBiome(at.blockX, biomeY(at), at.blockZ).key.key,
        dimension = when (world.environment) {
            World.Environment.NETHER -> "nether"
            World.Environment.THE_END -> "the_end"
            else -> "overworld"
        },
    )

    // MockBukkit reads y=0 for the two-coordinate biome getter on older targets.
    private val columnBiome by lazy {
        server is SpigotServer && spigot(server.bukkitVersion.substringBefore('-')).loadClass("org.bukkit.World")
            .methods.none { it.name == "getBiome" && it.parameterCount == 3 }
    }

    private fun biomeY(at: Location) = if (columnBiome) 0 else at.blockY

    internal fun move(change: EnvironmentInput.Player, destination: World) {
        val crossWorld = destination != world
        val at = if (crossWorld) destination.spawnLocation else location
        change.x?.let { at.x = it }
        change.y?.let { at.y = it }
        change.z?.let { at.z = it }
        change.yaw?.let { at.yaw = it }
        change.pitch?.let { at.pitch = it }
        change.dimension?.let {
            (destination as WorldMock).environment = when (it.lowercase()) {
                "overworld" -> World.Environment.NORMAL
                "nether" -> World.Environment.NETHER
                "the_end" -> World.Environment.THE_END
                else -> error("Choose overworld, nether or the_end.")
            }
        }
        change.biome?.let {
            val key = NamespacedKey.fromString(it.lowercase().replace(' ', '_'))
            val biome = requireNotNull(key?.let { id -> Registry.BIOME.get(id) }) { "Unknown biome. Try dark_forest." }
            destination.setBiome(at.blockX, biomeY(at), at.blockZ, biome)
        }
        if (crossWorld) {
            check(teleport(at)) { "Could not move $name to ${destination.name}." }
        } else {
            setLocation(at)
        }
    }

    internal fun update(change: EnvironmentInput.Player, plugin: Plugin?) {
        val (_, displayName, health, ping, permissions) = change
        if (displayName != null) displayName(Component.text(displayName))
        change.maxHealth?.let {
            require(it > 0) { "Maximum health must be positive." }
            maxHealth = it
        }
        if (health != null) {
            require(health in 0.0..maxHealth) { "Health must be between 0 and $maxHealth." }
            this.health = health
        }
        change.absorption?.let {
            require(it >= 0) { "Absorption cannot be negative." }
            absorptionAmount = it
        }
        change.totalXp?.let {
            require(it >= 0) { "Total XP cannot be negative." }
            totalExperience = it
        }
        change.level?.let {
            require(it >= 0) { "Level cannot be negative." }
            level = it
        }
        change.xpProgress?.let {
            require(it in 0f..1f) { "Level progress must be between 0 and 1." }
            exp = it
        }
        change.food?.let {
            require(it in 0..20) { "Food must be between 0 and 20." }
            foodLevel = it
        }
        change.saturation?.let {
            require(it >= 0) { "Saturation cannot be negative." }
            saturation = it
        }
        change.exhaustion?.let {
            require(it >= 0) { "Exhaustion cannot be negative." }
            exhaustion = it
        }
        change.maxAir?.let {
            require(it > 0) { "Maximum air must be positive." }
            maximumAir = it
        }
        change.air?.let { remainingAir = it }
        change.gamemode?.let { mode ->
            gameMode = requireNotNull(GameMode.entries.find { it.name.equals(mode, ignoreCase = true) }) {
                "Choose Survival, Creative, Adventure or Spectator."
            }
        }
        change.locale?.let {
            require(it.matches(Regex("[a-zA-Z]{2,3}([_-][a-zA-Z0-9]{2,3})?"))) { "Enter a locale such as en_us." }
            setLocale(Locale.forLanguageTag(it.replace('_', '-')))
        }
        change.flying?.let {
            if (it) allowFlight = true
            isFlying = it
        }
        change.sneaking?.let { isSneaking = it }
        change.sprinting?.let { isSprinting = it }
        change.swimming?.let { isSwimming = it }
        change.op?.let { isOp = it }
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
