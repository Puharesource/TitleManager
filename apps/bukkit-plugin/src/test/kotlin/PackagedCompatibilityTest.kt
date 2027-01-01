import java.io.DataInputStream
import java.lang.classfile.ClassFile
import java.lang.classfile.constantpool.FieldRefEntry
import java.lang.classfile.constantpool.MemberRefEntry
import java.lang.invoke.MethodType
import java.net.URLClassLoader
import java.util.jar.JarFile
import kotlin.test.Test
import kotlin.test.assertTrue

class PackagedCompatibilityTest {
    @Test
    fun `the oldest supported JVM can read the entire plugin`() {
        // Spigot 1.13 accepts at most Java 11. Newer Paper also scans dependencies before enable.
        JarFile(System.getProperty("validator.jar")).use { jar ->
            for (entry in jar.entries()) {
                if (!entry.name.endsWith(".class")) continue
                DataInputStream(jar.getInputStream(entry)).use { input ->
                    input.skipNBytes(6)
                    val major = input.readUnsignedShort()
                    assertTrue(major <= 55, "${entry.name} has class version $major")
                }
            }
        }
    }

    @Test
    fun `Adventure references compiled against Paper resolve against the bundled runtime`() {
        JarFile(System.getProperty("validator.jar")).use { jar ->
            val url = java.io.File(jar.name).toURI().toURL()
            URLClassLoader(arrayOf(url), ClassLoader.getPlatformClassLoader()).use { loader ->
                val checked = mutableSetOf<String>()
                val parser = ClassFile.of()
                for (entry in jar.entries()) {
                    if (!entry.name.endsWith(".class") || "/shaded/" in entry.name) continue
                    val model = jar.getInputStream(entry).use { parser.parse(it.readBytes()) }
                    for (reference in model.constantPool().filterIsInstance<MemberRefEntry>()) {
                        val owner = reference.owner().asInternalName()
                        if (!owner.contains("/shaded/net/kyori/")) continue
                        val name = reference.name().stringValue()
                        val descriptor = reference.type().stringValue()
                        val signature = "$owner.$name$descriptor"
                        if (!checked.add(signature)) continue
                        val type = loader.loadClass(owner.replace('/', '.'))
                        val exists = if (reference is FieldRefEntry) {
                            type.getField(name).type.descriptorString() == descriptor
                        } else {
                            type.hasMethod(name, descriptor)
                        }
                        assertTrue(exists, "${entry.name} references missing $signature")
                    }
                }
                assertTrue(checked.isNotEmpty(), "Expected relocated Adventure references")
            }
        }
    }

    private fun Class<*>.hasMethod(name: String, descriptor: String) = methods.any {
        it.name == name && MethodType.methodType(it.returnType, it.parameterTypes.toList()).descriptorString() == descriptor
    }
}
