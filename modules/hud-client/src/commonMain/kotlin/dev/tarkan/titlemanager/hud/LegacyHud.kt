package dev.tarkan.titlemanager.hud

// Combined title packets carry one action. 1.11 inserted ACTIONBAR before TIMES.
internal class LegacyHud(
    private val chat: Int,
    val header: Int,
    val roster: Int,
    private val timing: Int,
    private val styledChat: Boolean = true,
    private val title: Int = 0x45,
    private val sender: Boolean = false
) {
    fun decode(input: Payload, id: Int): HudPacket {
        if (id == chat) {
            val text = input.jsonComponent(styledChat)
            val position = input.byte()
            require(position == 2) { "Expected actionbar chat position 2, got $position" }
            if (sender) repeat(16) { input.byte() }
            input.requireEnd()
            return ActionbarPacket(text, position)
        }
        require(id == title) { "Expected a combined title packet" }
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
    "1.12.2" -> LegacyHud(0x0f, 0x4a, 0x2e, 3, title = 0x48)
    "1.13", "1.13.2" -> LegacyHud(0x0e, 0x4e, 0x30, 3, title = 0x4b)
    "1.14.4" -> LegacyHud(0x0e, 0x53, 0x33, 3, title = 0x4f)
    "1.15.2" -> LegacyHud(0x0f, 0x54, 0x34, 3, title = 0x50)
    "1.16.1" -> LegacyHud(0x0e, 0x53, 0x33, 3, title = 0x4f, sender = true)
    "1.16.3", "1.16.5" -> LegacyHud(0x0e, 0x53, 0x32, 3, title = 0x4f, sender = true)
    else -> null
}
