package dev.tarkan.titlemanager.bukkit.command

import de.comahe.i18n4k.messages.MessageBundleLocalizedString
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

abstract class BroadcastSubCommand(
    private val plugin: TitleManagerPlugin,
    name: String,
    vararg aliases: String,
    description: MessageBundleLocalizedString,
    permission: String? = null,
) : TitleManagerSubCommand(name, *aliases, description = description, permission = permission) {

    protected fun getRecipients(sender: CommandSender, parameters: CommandParameters, args: Array<out String>): Collection<Player> {
        checkBroadcastMessage(args.asList())
        return parameters.targets(sender) ?: plugin.server.onlinePlayers
    }
}
