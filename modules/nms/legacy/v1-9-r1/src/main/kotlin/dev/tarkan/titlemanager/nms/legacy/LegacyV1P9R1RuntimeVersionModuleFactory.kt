package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P9R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_9_R1", 3) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p9r1.LegacyV1P9R1RuntimeVersionModulePacketSink
}
