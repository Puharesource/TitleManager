package dev.tarkan.titlemanager.nms.legacy.v1p12r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P12R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_12_R1", 6) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P12R1RuntimeVersionModulePacketSink
}
