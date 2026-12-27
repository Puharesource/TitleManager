package dev.tarkan.titlemanager.nms.legacy.v1p8r2

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P8R2RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_8_R2", 2) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P8R2RuntimeVersionModulePacketSink
}
