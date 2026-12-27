package dev.tarkan.titlemanager.nms.legacy.v1p9r2

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleFactory

class LegacyV1P9R2RuntimeVersionModuleFactory : LegacyDirectNmsRuntimeVersionModuleFactory("v1_9_R2", 3) {
    override fun createPacketSink(): LegacyDirectNmsPacketSink = LegacyV1P9R2RuntimeVersionModulePacketSink
}
