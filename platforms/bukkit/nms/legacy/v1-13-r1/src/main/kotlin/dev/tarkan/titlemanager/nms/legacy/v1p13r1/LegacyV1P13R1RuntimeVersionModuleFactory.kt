package dev.tarkan.titlemanager.nms.legacy.v1p13r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P13R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_13_R1", 7) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P13R1RuntimeVersionModulePacketSink
}
