package dev.tarkan.titlemanager.nms.legacy.v1p15r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P15R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_15_R1", 9) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P15R1RuntimeVersionModulePacketSink
}
