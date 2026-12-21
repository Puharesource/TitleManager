package dev.tarkan.titlemanager.nms.legacy.v1p10r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P10R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_10_R1", 4) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P10R1RuntimeVersionModulePacketSink
}
