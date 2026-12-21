package dev.tarkan.titlemanager.nms.legacy.v1p8r3

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P8R3RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_8_R3", 2) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P8R3RuntimeVersionModulePacketSink
}
