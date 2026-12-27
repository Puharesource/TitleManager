package dev.tarkan.titlemanager.nms.legacy.v1p16r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P16R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_16_R1", 10) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P16R1RuntimeVersionModulePacketSink
}
