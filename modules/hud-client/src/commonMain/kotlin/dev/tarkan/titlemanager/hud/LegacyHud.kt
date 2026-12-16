package dev.tarkan.titlemanager.hud

// Combined title packets carry one action. 1.11 inserted ACTIONBAR before TIMES.
internal class LegacyHud(
    private val chat: Int,
    val header: Int,
    val roster: Int,
    private val timing: Int,
    private val styledChat: Boolean = true
) {
    fun decode(input: Payload, id: Int): HudPacket {
        if (id == chat) {
            val text = input.jsonComponent(styledChat)
            val position = input.byte()
            require(position == 2) { "Expected actionbar chat position 2, got $position" }
            input.requireEnd()
            return ActionbarPacket(text, position)
        }
        require(id == 0x45) { "Expected a combined title packet" }
        return when (val action = input.varInt()) {
            0 -> TitlePacket.Title(input.jsonString())
            1 -> TitlePacket.Subtitle(input.jsonString())
            timing -> input.timings()
            2 -> ActionbarPacket(input.jsonString(), null)
            timing + 1, timing + 2 -> TitlePacket.Clear(action == timing + 2).also { input.requireEnd() }
            else -> throw IllegalArgumentException("Unsupported title action $action")
        }
    }
}

private val spigot18 = LegacyHud(0x02, 0x47, 0x38, 2, styledChat = false)
private val spigot19 = LegacyHud(0x0f, 0x48, 0x2d, 2)
private val spigot194 = LegacyHud(0x0f, 0x47, 0x2d, 2)
private val spigot111 = LegacyHud(0x0f, 0x47, 0x2d, 3)

internal fun legacyHud(version: String) = when (version) {
    "1.8", "1.8.3", "1.8.8" -> spigot18
    "1.9" -> spigot19
    "1.9.4", "1.10.2" -> spigot194
    "1.11.2" -> spigot111
    else -> null
}
