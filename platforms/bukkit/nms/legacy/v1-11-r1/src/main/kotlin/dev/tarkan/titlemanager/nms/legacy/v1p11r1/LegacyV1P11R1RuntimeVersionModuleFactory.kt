package dev.tarkan.titlemanager.nms.legacy.v1p11r1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P11R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_11_R1", 5) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P11R1RuntimeVersionModulePacketSink
}
