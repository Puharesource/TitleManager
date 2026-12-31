import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class InstalledServiceTest {
    @Test
    fun `plugins cannot acquire an unscoped display service`() {
        val services = TitleManagerServices::class.java
        assertFalse(services.methods.any { it.name == "get" || it.name == "require" })
        assertFailsWith<ClassNotFoundException> {
            services.classLoader.loadClass("dev.tarkan.titlemanager.bukkit.api.TitleManagerApi")
        }
    }
}
