package dev.tarkan.titlemanager.simulation

import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.lang.classfile.ClassFile
import java.lang.classfile.constantpool.InterfaceMethodRefEntry
import java.lang.invoke.MethodType
import java.net.URLClassLoader
import java.nio.file.Path
import java.sql.Connection
import java.util.jar.JarFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Keep MockBukkit, Paper and the test runtime's modern Gson and SQLite off the server classpath.
class PackagedSpigotTest {
    private val jar = File(System.getProperty("hud.plugin"))

    private fun server(version: String) = URLClassLoader(
        arrayOf(File(System.getProperty("hud.spigot.$version")).toURI().toURL()),
        ClassLoader.getPlatformClassLoader(),
    )

    @Test
    fun `main thread dispatch uses the Spigot scheduler contract`() {
        server("1.8").use { host ->
            val scheduler = host.loadClass("org.bukkit.scheduler.BukkitScheduler")
            val methods = scheduler.methods.map { it.name + MethodType.methodType(it.returnType, it.parameterTypes.toList()).descriptorString() }
            JarFile(jar).use { plugin ->
                val calls = plugin.entries().asSequence()
                    .filter { it.name.startsWith("dev/tarkan/titlemanager/bukkit/concurrency/") && it.name.endsWith(".class") }
                    .flatMap { entry -> plugin.getInputStream(entry).use { ClassFile.of().parse(it.readBytes()).constantPool() } }
                    .filterIsInstance<InterfaceMethodRefEntry>()
                    .filter { it.owner().asInternalName() == "org/bukkit/scheduler/BukkitScheduler" }
                    .map { it.name().stringValue() + it.type().stringValue() }
                    .toSet()
                assertTrue(calls.isNotEmpty())
                assertEquals(emptySet(), calls - methods.toSet())
            }
        }
    }

    @Test
    fun `legacy title clears and plain text parse with the server's own chat serializer`() {
        server("1.10.2").use { host ->
            URLClassLoader(arrayOf(jar.toURI().toURL()), host).use { plugin ->
                val encode = plugin.loadClass("dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsRuntimeVersionModuleKt")
                    .getMethod("legacyComponentJson", String::class.java)
                val decode = host.loadClass("net.minecraft.server.v1_10_R1.IChatBaseComponent\$ChatSerializer")
                    .getMethod("a", String::class.java)
                for (text in listOf("", "Plain \"text\"")) {
                    val component = decode.invoke(null, encode.invoke(null, text))
                    assertEquals(text, component.javaClass.getMethod("getText").invoke(component))
                }
            }
        }
    }

    @Test
    fun `server SQLite cannot shadow the driver's native library or snapshot support`(@TempDir folder: Path) {
        server("1.11.2").use { host ->
            URLClassLoader(arrayOf(jar.toURI().toURL()), host).use { plugin ->
                val connect = plugin.loadClass("dev.tarkan.titlemanager.bukkit.storage.SqliteDatabaseKt")
                    .getMethod("connectSqlite", File::class.java)
                val snapshot = folder.resolve("snapshot.sqlite").toFile()
                (connect.invoke(null, folder.resolve("source.sqlite").toFile()) as Connection).use { db ->
                    db.prepareStatement("VACUUM INTO ?").use {
                        it.setString(1, snapshot.absolutePath)
                        it.execute()
                    }
                }
                assertTrue(snapshot.length() > 0)
            }
        }
    }
}
