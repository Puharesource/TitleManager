import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

class DisplaySourceTest {
    @Test
    fun `missing animations retain both original fields even when a world enables the inherited background`(@TempDir folder: Path) {
        folder.resolve("player-list.yml").writeText("enabled: false\nworlds:\n  shop: {header: '\${offer}', footer: ''}")
        folder.resolve("actionbar.yml").writeText("text: '\${offer}'\nworlds: {shop: {enabled: true}}")
        val missing = validateOffline(folder).diagnostics.filter { it.code == "animation.missing" }
        assertEquals(
            setOf("actionbar.yml text 1", "player-list.yml worlds.shop.header 3"),
            missing.map { it.location.run { "$name $path $line" } }.toSet(),
        )
    }
}
