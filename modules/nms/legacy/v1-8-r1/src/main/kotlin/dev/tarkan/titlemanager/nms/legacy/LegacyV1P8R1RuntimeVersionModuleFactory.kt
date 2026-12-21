package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P8R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_8_R1", 1) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p8r1.LegacyV1P8R1RuntimeVersionModulePacketSink
}
