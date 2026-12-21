package dev.tarkan.titlemanager.nms.direct.v1p20r2

import dev.tarkan.titlemanager.bukkit.diagnostics.ExactNmsRuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import org.bukkit.Server

class V1P20R2RuntimeVersionModuleFactory : ExactNmsRuntimeVersionModuleFactory(
    id = "nms-v1_20_R2",
    supportedNmsVersion = "v1_20_R2"
) {
    override val priority: Int = 100

    override fun create(server: Server, serverVersion: RuntimeServerVersion): RuntimeVersionModule {
        return V1P20R2RuntimeVersionModule(server, serverVersion)
    }
}
