package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.clip.placeholderapi.expansion.PlaceholderExpansion
import me.clip.placeholderapi.replacer.CharsReplacer
import me.clip.placeholderapi.replacer.Replacer
import net.milkbowl.vault.economy.Economy
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player
import org.bukkit.plugin.ServicePriority
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.lang.reflect.Proxy

@Serializable
@SerialName("integrations")
data class IntegrationResponses(
    val balances: Map<String, Double>? = null,
    val ranks: Map<String, String> = emptyMap(),
    val lobbyCount: Int? = null,
) : EnvironmentInput {
    init {
        require(lobbyCount == null || lobbyCount >= 0) { "Lobby count must be non-negative." }
    }

    override fun applyTo(scenario: Scenario) = scenario.integrations(this)
}

internal class SimulatedIntegrations(private val server: SimulatedServer) {
    var updateClient = UpdateClient { "[]" }
    var placeholderRequests = 0
        private set
    var balanceRequests = 0
        private set
    var responses = IntegrationResponses()
        private set
    private val vault by lazy { MockBukkit.createMockPlugin("Vault") }

    fun install(values: IntegrationResponses): Boolean {
        if ((values.ranks.isNotEmpty() || values.balances != null) && !server.pluginManager.isPluginEnabled("PlaceholderAPI")) {
            MockBukkit.createMockPlugin("PlaceholderAPI")
        }
        val toggleVault = (values.balances == null) != (responses.balances == null)
        responses = values.copy(balances = values.balances?.toMap(), ranks = values.ranks.toMap())
        if (toggleVault) {
            if (values.balances == null) {
                server.servicesManager.unregisterAll(vault)
            } else {
                server.servicesManager.register(Economy::class.java, economy(), vault, ServicePriority.Normal)
            }
        }
        return toggleVault
    }

    // Use PlaceholderAPI's percent parser with a local expansion lookup instead of its global plugin instance.
    private val replacer = CharsReplacer(Replacer.Closure.PERCENT)
    private val hud = object : PlaceholderExpansion() {
        override fun getIdentifier() = "hud"
        override fun getAuthor() = "TitleManager"
        override fun getVersion() = "1"
        override fun onRequest(player: OfflinePlayer?, params: String): String? {
            check(server.isPrimaryThread()) { "PlaceholderAPI called outside the server thread" }
            server.work.lookup()
            return when (params) {
                "rank" -> responses.ranks[player?.name]
                "balance" -> responses.balances?.get(player?.name)?.toBigDecimal()?.toPlainString()
                else -> null
            }
        }
    }

    fun expand(player: Player, text: String): String {
        placeholderRequests++
        return replacer.apply(text, player) { id -> hud.takeIf { id == it.identifier } }
    }

    var proxyRequests = 0
        private set

    fun request(player: Player, message: ByteArray) {
        check(server.isPrimaryThread())
        proxyRequests++
        val input = DataInputStream(ByteArrayInputStream(message))
        val request = input.readUTF()
        if (request == "PlayerCount") check(input.readUTF() == "lobby")
        reply(player, request)
    }

    fun reply(player: Player, request: String, count: Int? = responses.lobbyCount) {
        if (count == null) return
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use {
            it.writeUTF(request)
            it.writeUTF("lobby")
            if (request == "PlayerCount") it.writeInt(count)
        }
        server.messenger.dispatchIncomingMessage(player, "bungeecord:main", bytes.toByteArray())
    }

    private fun economy() = Proxy.newProxyInstance(
        Economy::class.java.classLoader,
        arrayOf(Economy::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "isEnabled" -> true

            "getBalance" -> {
                check(server.isPrimaryThread()) { "Vault called outside the server thread" }
                balanceRequests++
                responses.balances?.get((args.single() as OfflinePlayer).name) ?: 0.0
            }

            "equals" -> proxy === args.single()

            "hashCode" -> System.identityHashCode(proxy)

            "toString" -> "Simulated economy"

            else -> error("Unsupported economy operation: $method")
        }
    } as Economy
}
