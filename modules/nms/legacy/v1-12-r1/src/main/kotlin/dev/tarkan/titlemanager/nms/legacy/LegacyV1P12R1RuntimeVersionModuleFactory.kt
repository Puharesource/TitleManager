package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P12R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_12_R1", 6) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p12r1.LegacyV1P12R1RuntimeVersionModulePacketSink
}
