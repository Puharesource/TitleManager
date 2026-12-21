package dev.tarkan.titlemanager.nms.legacy

class LegacyV1P15R1RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_15_R1", 9) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = dev.tarkan.titlemanager.nms.legacy.v1p15r1.LegacyV1P15R1RuntimeVersionModulePacketSink
}
