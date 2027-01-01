import dev.tarkan.titlemanager.bukkit.api.internal.install
import dev.tarkan.titlemanager.bukkit.api.internal.DisplayRuntime
import org.bukkit.plugin.Plugin
fun register(host: Plugin, runtime: DisplayRuntime) = install(host, runtime)
