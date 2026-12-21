package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P10R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_10_R1", 4) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p10r1.LegacyV1P10R1RuntimeVersionModulePacketSink
}
