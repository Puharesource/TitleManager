package dev.tarkan.titlemanager.nms.legacy.v1p13r2

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P13R2RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_13_R2", 8) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P13R2RuntimeVersionModulePacketSink
}
