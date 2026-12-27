package dev.tarkan.titlemanager.nms.legacy.v1p9r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P9R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_9_R1", 3) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P9R1RuntimeVersionModulePacketSink
}
