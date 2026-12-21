package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P14R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_14_R1", 9) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p14r1.LegacyV1P14R1RuntimeVersionModulePacketSink
}
