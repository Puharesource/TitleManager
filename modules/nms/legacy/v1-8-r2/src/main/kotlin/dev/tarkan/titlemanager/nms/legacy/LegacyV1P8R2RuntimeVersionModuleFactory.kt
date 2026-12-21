package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P8R2RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_8_R2", 2) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p8r2.LegacyV1P8R2RuntimeVersionModulePacketSink
}
