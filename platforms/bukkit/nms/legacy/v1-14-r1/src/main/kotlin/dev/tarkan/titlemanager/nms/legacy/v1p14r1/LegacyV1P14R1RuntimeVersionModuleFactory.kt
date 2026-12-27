package dev.tarkan.titlemanager.nms.legacy.v1p14r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P14R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_14_R1", 9) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P14R1RuntimeVersionModulePacketSink
}
