package dev.tarkan.titlemanager.bukkit.diagnostics

import dev.tarkan.titlemanager.bukkit.runtime.hudTextSerializer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.Style
import net.kyori.adventure.title.Title
import org.bukkit.Server
import org.bukkit.entity.Player

interface RuntimeVersionModuleFactory {
    val id: String
    val priority: Int
        get() = 0

    fun isCompatible(serverVersion: RuntimeServerVersion): Boolean

    fun create(server: Server, serverVersion: RuntimeServerVersion): RuntimeVersionModule
}

abstract class ExactNmsRuntimeVersionModuleFactory(
    override val id: String,
    private val supportedNmsVersion: String,
) : RuntimeVersionModuleFactory {
    override fun isCompatible(serverVersion: RuntimeServerVersion): Boolean = serverVersion.matchesNmsVersion(supportedNmsVersion)
}

data class RuntimeServerVersion(
    val bukkitVersion: String,
    val minecraftVersion: String?,
    val craftBukkitPackage: String?,
    val nmsVersion: String?,
) {
    val displayVersion: String = listOfNotNull(minecraftVersion, nmsVersion).distinct().joinToString(" / ")
        .ifEmpty { bukkitVersion }

    fun matchesNmsVersion(version: String): Boolean = nmsVersion == version

    companion object {
        fun from(server: Server): RuntimeServerVersion {
            val packageName = server::class.java.`package`?.name
            val nmsVersion = packageName
                ?.split('.')
                ?.firstOrNull { it.matches(Regex("v\\d+_\\d+_R\\d+")) }

            return RuntimeServerVersion(
                bukkitVersion = server.bukkitVersion,
                minecraftVersion = parseMinecraftVersion(server.bukkitVersion),
                craftBukkitPackage = packageName,
                nmsVersion = nmsVersion,
            )
        }

        fun parseMinecraftVersion(bukkitVersion: String): String? = Regex("""\b\d+\.\d+(?:\.\d+)?\b""")
            .find(bukkitVersion)
            ?.value
    }
}

interface RuntimeVersionModule {
    val id: String
    val displayName: String
    val capabilities: List<DiagnosticsStatus>
    val threadingPolicy: RuntimeThreadingPolicy

    /** True when the actual route to this player can carry font keys in Title components. */
    fun supportsTitleFonts(player: Player): Boolean = false
    fun supportsPlayerListFonts(player: Player): Boolean = supportsTitleFonts(player)

    fun sendTitleTimes(player: Player, times: Title.Times)

    fun sendTitle(player: Player, title: Component)

    fun sendSubtitle(player: Player, subtitle: Component)

    fun showTitle(player: Player, title: Title)

    /** Sending or clearing either line also overwrites the other line. */
    val sendsBothTitleLines: Boolean get() = false
    fun sendsBothTitleLines(player: Player): Boolean = sendsBothTitleLines

    /** The timed Title route is independent of every other capability. */
    val supportsTitleTiming: Boolean get() = true
    fun titleStatus(player: Player) = capabilities.firstOrNull { it.name == RuntimeCapability.TITLES }

    fun clearTitleAndSubtitle(player: Player) {
        sendTitle(player, Component.empty())
        sendSubtitle(player, Component.empty())
    }

    fun sendActionBar(player: Player, actionBar: Component)

    fun sendPlayerListHeaderAndFooter(player: Player, header: Component, footer: Component)

    /** Created once per session. Only send() may touch the player or server. */
    fun createPlayerList(parse: (String) -> Component): RuntimePlayerList<*> = RuntimePlayerList(parse, ::sendPlayerListHeaderAndFooter)

    fun createSidebar(player: Player): RuntimeSidebar

    /** Forget connection-local state without writing to the client. */
    fun release(player: Player) = Unit

    fun close() = Unit
}

class UnsupportedRuntimeVersionModule(
    serverVersion: RuntimeServerVersion,
    private val reason: String,
) : RuntimeVersionModule {
    override val id = "unsupported"
    override val displayName = "$id (${serverVersion.displayVersion})"
    override val capabilities = listOf(
        DiagnosticsStatus(RuntimeCapability.TITLES, RuntimeCapabilityStatus.UNAVAILABLE, reason),
        DiagnosticsStatus(RuntimeCapability.ACTIONBAR, RuntimeCapabilityStatus.UNAVAILABLE, reason),
        DiagnosticsStatus(RuntimeCapability.PLAYER_LIST, RuntimeCapabilityStatus.UNAVAILABLE, reason),
        DiagnosticsStatus(RuntimeCapability.SIDEBAR, RuntimeCapabilityStatus.UNAVAILABLE, reason),
        DiagnosticsStatus(RuntimeCapability.DIRECT_NMS, RuntimeCapabilityStatus.UNAVAILABLE, reason),
    )
    override val threadingPolicy = RuntimeThreadingPolicy.mainThreadOnly()

    override fun sendTitleTimes(player: Player, times: Title.Times): Unit = throw unsupported()

    override fun sendTitle(player: Player, title: Component): Unit = throw unsupported()

    override fun sendSubtitle(player: Player, subtitle: Component): Unit = throw unsupported()

    override fun showTitle(player: Player, title: Title): Unit = throw unsupported()

    override fun sendActionBar(player: Player, actionBar: Component): Unit = throw unsupported()

    override fun sendPlayerListHeaderAndFooter(player: Player, header: Component, footer: Component): Unit = throw unsupported()

    override fun createSidebar(player: Player): RuntimeSidebar = throw unsupported()

    private fun unsupported(): UnsupportedOperationException = UnsupportedOperationException("Runtime version module is unavailable: $reason")
}

data class RuntimeThreadingPolicy(
    val title: String,
    val actionbar: String,
    val playerList: String,
    val sidebar: String,
) {
    fun render(): String = "title=$title, actionbar=$actionbar, player-list=$playerList, sidebar=$sidebar"

    companion object {
        fun mainThreadOnly(): RuntimeThreadingPolicy = RuntimeThreadingPolicy(
            title = RuntimeThreadingMode.MAIN_THREAD,
            actionbar = RuntimeThreadingMode.MAIN_THREAD,
            playerList = RuntimeThreadingMode.MAIN_THREAD,
            sidebar = RuntimeThreadingMode.MAIN_THREAD,
        )
    }
}

object RuntimeThreadingMode {
    const val MAIN_THREAD = "main-thread"
    const val THREAD_SAFE = "thread-safe"
}

interface LimitedSidebar : RuntimeSidebar {
    var onTruncation: (field: String, limit: Int) -> Unit
}

sealed interface SidebarScore {
    data object Native : SidebarScore
    data object Blank : SidebarScore
    data class Styled(val style: Style) : SidebarScore
    data class Fixed(val value: Component) : SidebarScore
}

/** Keep exact legacy escapes for string APIs and component identity for duplicate suppression. */
sealed interface SidebarText {
    val legacy: String
    val component: Component

    data class Legacy(override val legacy: String) : SidebarText {
        override val component get() = hudTextSerializer.deserialize(legacy)
    }

    data class Styled(override val component: Component) : SidebarText {
        override val legacy get() = hudTextSerializer.serialize(component)
    }
}

interface RuntimeSidebar {
    val supportsFonts: Boolean get() = false
    fun heading(text: SidebarText) {
        title = text.legacy
    }
    fun set(index: Int, text: SidebarText, score: SidebarScore) = set(index, text.legacy, score)

    val supportsCustomScores: Boolean get() = false

    var title: String

    fun isAppliedTo(player: Player): Boolean

    fun get(index: Int): String?

    fun set(index: Int, value: String)

    fun set(index: Int, text: String, score: SidebarScore): Boolean = set(index, text, score != SidebarScore.Blank)

    /** Returns false if the score must remain visible. */
    fun set(index: Int, value: String, showScore: Boolean): Boolean {
        set(index, value)
        return showScore
    }

    fun remove(index: Int)

    fun close()
}

data class DiagnosticsStatus(
    val name: String,
    val status: String,
    val detail: String,
) {
    fun render() = "$name=$status ($detail)"
}

object RuntimeCapability {
    const val TITLES = "titles"
    const val ACTIONBAR = "actionbar"
    const val BOSS_BAR = "boss-bar"
    const val PLAYER_LIST = "player-list"
    const val SIDEBAR = "sidebar"
    const val DIRECT_NMS = "direct-nms"
    const val RUNTIME_FEATURES = "runtime-features"
    const val COMMANDS = "commands"
    const val COMMAND_SUGGESTIONS = "command-suggestions"
}

object RuntimeCapabilityStatus {
    const val AVAILABLE = "available"
    const val UNAVAILABLE = "unavailable"
}
