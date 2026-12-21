package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P8R3RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_8_R3", 2) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p8r3.LegacyV1P8R3RuntimeVersionModulePacketSink
}
