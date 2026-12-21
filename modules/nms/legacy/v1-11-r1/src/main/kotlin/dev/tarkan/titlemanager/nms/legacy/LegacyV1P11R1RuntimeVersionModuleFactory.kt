package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P11R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_11_R1", 5) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p11r1.LegacyV1P11R1RuntimeVersionModulePacketSink
}
