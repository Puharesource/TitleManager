package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P16R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_16_R1", 10) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p16r1.LegacyV1P16R1RuntimeVersionModulePacketSink
}
