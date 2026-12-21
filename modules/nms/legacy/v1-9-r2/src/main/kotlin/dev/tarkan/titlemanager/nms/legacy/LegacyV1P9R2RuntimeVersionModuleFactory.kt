package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P9R2RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_9_R2", 3) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p9r2.LegacyV1P9R2RuntimeVersionModulePacketSink
}
