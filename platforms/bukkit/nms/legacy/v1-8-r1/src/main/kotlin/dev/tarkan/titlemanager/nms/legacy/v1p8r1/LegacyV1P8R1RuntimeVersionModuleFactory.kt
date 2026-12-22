package dev.tarkan.titlemanager.nms.legacy.v1p8r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P8R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_8_R1", 1) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P8R1RuntimeVersionModulePacketSink
}
