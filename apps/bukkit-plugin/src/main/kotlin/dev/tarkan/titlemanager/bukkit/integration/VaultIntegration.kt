package dev.tarkan.titlemanager.bukkit.integration

import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.plugin.PlaceholderValue
import dev.tarkan.titlemanager.bukkit.extensions.color
import net.milkbowl.vault.economy.Economy
import net.milkbowl.vault.permission.Permission
import org.bukkit.entity.Player
import org.bukkit.plugin.RegisteredServiceProvider
import org.bukkit.plugin.java.JavaPlugin
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class VaultIntegration(
    private val plugin: JavaPlugin,
    placeholderConfiguration: PlaceholderConfiguration
) {
    private val decimalFormat = DecimalFormat(
        placeholderConfiguration.numberFormat.format,
        DecimalFormatSymbols(Locale.forLanguageTag(placeholderConfiguration.locale))
    )
    private val isNumberFormatEnabled = placeholderConfiguration.numberFormat.enabled

    fun balance(player: Player): String = balanceValue(player).display

    internal fun balanceValue(player: Player): PlaceholderValue {
        val economy = serviceProvider(Economy::class.java)?.provider ?: return PlaceholderValue("no-econ", available = false)
        val balance = economy.getBalance(player)
        return PlaceholderValue(balance.formatBalance(), balance.toBigDecimal())
    }

    fun group(player: Player): String = groupValue(player).display

    internal fun groupValue(player: Player): PlaceholderValue {
        val permission = serviceProvider(Permission::class.java)?.provider ?: return PlaceholderValue("no-perms", available = false)
        if (!permission.hasGroupSupport()) {
            return PlaceholderValue("no-perms", available = false)
        }

        return PlaceholderValue(permission.getPrimaryGroup(player).color())
    }

    private fun Double.formatBalance(): String {
        if (!isNumberFormatEnabled) {
            return toString()
        }

        return decimalFormat.format(BigDecimal(this))
    }

    private fun <T> serviceProvider(service: Class<T>): RegisteredServiceProvider<T>? {
        return plugin.server.servicesManager.getRegistration(service)
    }
}
