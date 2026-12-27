import dev.tarkan.titlemanager.minecraft.hud.welcome.Welcome
import dev.tarkan.titlemanager.minecraft.hud.welcome.WelcomePart
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.TitleManagerDuration

fun greet() {
    val greeting = Welcome(listOf(SelectionEntry("intro", "Hello")), SelectionStrategy.SEQUENTIAL, true)
    val visit = checkNotNull(
        greeting.select(null, null) { _, part ->
            if (part == WelcomePart.TITLE) TitleManagerDuration.ticks(2) else null
        },
    )
    val titles = mutableListOf<String>()
    visit.advance(2, 150) { message, _ ->
        titles += message
        check(visit.delivered()?.previousId == "intro")
    }
    visit.close()
    check(titles == listOf("Hello"))
}
