package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P13R2RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_13_R2", 8) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p13r2.LegacyV1P13R2RuntimeVersionModulePacketSink
}
