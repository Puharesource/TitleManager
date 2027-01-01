package dev.tarkan.titlemanager.bukkit.integration

import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.plugin.PlaceholderValue
import net.milkbowl.vault.economy.Economy
import net.milkbowl.vault.permission.Permission
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.concurrent.CancellationException

private fun Server.activeEconomy() = servicesManager.getRegistration(Economy::class.java)?.provider?.takeIf { it.isEnabled }
private fun Server.activePermissions() = servicesManager.getRegistration(Permission::class.java)?.provider?.takeIf { it.isEnabled }

/** Inspect each optional service independently on the server thread. Never retain the provider. */
internal class VaultSupport(server: Server) {
    private enum class State(val detail: String) {
        ACTIVE("active"),
        GROUPS("active/groups"),
        NO_GROUPS("active/no-groups"),
        INACTIVE("inactive"),
        FAILED("failed"),
    }

    private val economy = probe {
        if (server.activeEconomy() == null) State.INACTIVE else State.ACTIVE
    }
    private val permissions = probe {
        val provider = server.activePermissions() ?: return@probe State.INACTIVE
        if (provider.hasGroupSupport()) State.GROUPS else State.NO_GROUPS
    }

    val hasEconomy get() = economy == State.ACTIVE
    val hasGroups get() = permissions == State.GROUPS

    fun diagnostics(): DiagnosticsStatus {
        val status = when {
            hasEconomy && hasGroups -> "active"
            hasEconomy || hasGroups -> "partial"
            else -> "inactive"
        }
        return DiagnosticsStatus("Vault", status, "economy=${economy.detail}, permissions=${permissions.detail}")
    }

    private inline fun probe(check: () -> State) = try {
        check()
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: NoClassDefFoundError) {
        State.INACTIVE
    } catch (_: LinkageError) {
        State.FAILED
    } catch (_: Exception) {
        State.FAILED
    }
}

class VaultIntegration(
    private val plugin: JavaPlugin,
    placeholderConfiguration: PlaceholderConfiguration,
) {
    private val decimalFormat = DecimalFormat(
        placeholderConfiguration.numberFormat.format,
        DecimalFormatSymbols(Locale.forLanguageTag(placeholderConfiguration.locale)),
    )
    private val isNumberFormatEnabled = placeholderConfiguration.numberFormat.enabled

    fun balance(player: Player): String = balanceValue(player).display

    internal fun balanceValue(player: Player): PlaceholderValue {
        val economy = plugin.server.activeEconomy() ?: return PlaceholderValue("no-econ", available = false)
        val balance = economy.getBalance(player)
        return PlaceholderValue(balance.formatBalance(), balance.toBigDecimal())
    }

    fun group(player: Player): String = groupValue(player).display

    internal fun groupValue(player: Player): PlaceholderValue {
        val permission = plugin.server.activePermissions() ?: return PlaceholderValue("no-perms", available = false)
        if (!permission.hasGroupSupport()) {
            return PlaceholderValue("no-perms", available = false)
        }

        return PlaceholderValue(permission.getPrimaryGroup(player))
    }

    private fun Double.formatBalance(): String {
        if (!isNumberFormatEnabled) {
            return toString()
        }

        return decimalFormat.format(BigDecimal(this))
    }
}
