package loadtest;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.MethodTransform;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.constant.MethodTypeDesc;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import static java.lang.constant.ConstantDescs.*;

/** Soak only. Observe old and current runtime generations without extending their lifetime. */
public final class Resources {
    private static final String ROOT = "dev/tarkan/titlemanager/bukkit/";
    private static final ArrayList<WeakReference<Object>> managers = new ArrayList<>();
    private static final Map<String, WeakReference<Object>> players = new TreeMap<>();

    static boolean targets(String name) {
        return name.equals(ROOT + "context/PlayerContextManager")
            || name.equals(ROOT + "storage/SqlitePlayerStorage")
            || name.equals(ROOT + "concurrency/CoroutineScopeManager");
    }

    static byte[] watch(byte[] bytes) {
        var file = ClassFile.of();
        return file.transformClass(file.parse(bytes), ClassTransform.transformingMethods(
            method -> method.methodName().equalsString("<init>") && !method.flags().has(java.lang.reflect.AccessFlag.SYNTHETIC),
            MethodTransform.transformingCode((code, element) -> {
                if (element instanceof ReturnInstruction) {
                    code.aload(0).invokestatic(Resources.class.describeConstable().orElseThrow(), "track",
                        MethodTypeDesc.of(CD_void, CD_Object));
                }
                code.with(element);
            })));
    }

    public static void track(Object manager) {
        managers.add(new WeakReference<>(manager));
    }

    static void players(Collection<?> online) throws Exception {
        for (Object player : online) {
            var name = (String) player.getClass().getMethod("getName").invoke(player);
            players.computeIfAbsent(name, key -> new WeakReference<>(player));
        }
    }

    private static Object field(Object owner, String name) throws Exception {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static int jobs(Object root, Class<?> job) throws Exception {
        var children = job.getMethod("getChildren");
        var iterator = (Iterator<?>) children.getReturnType().getMethod("iterator").invoke(children.invoke(root));
        int count = (boolean) job.getMethod("isActive").invoke(root) ? 1 : 0;
        while (iterator.hasNext()) count += jobs(iterator.next(), job);
        return count;
    }

    static void sample(String name, int threads) throws Exception {
        int contexts = 0, entries = 0, jobs = 0;
        managers.removeIf(ref -> ref.refersTo(null));
        for (var reference : managers) {
            var manager = reference.get();
            if (manager == null) continue;
            switch (manager.getClass().getSimpleName()) {
                case "PlayerContextManager" -> contexts += ((Map<?, ?>) field(manager, "contexts")).size();
                case "SqlitePlayerStorage" -> entries += ((Map<?, ?>) field(manager, "cache")).size();
                case "CoroutineScopeManager" -> {
                    var job = manager.getClass().getClassLoader().loadClass("dev.tarkan.titlemanager.shaded.kotlinx.coroutines.Job");
                    jobs += jobs(field(manager, "syncJob"), job) + jobs(field(manager, "asyncJob"), job);
                }
            }
        }
        players.values().removeIf(ref -> ref.refersTo(null));
        if (managers.stream().map(WeakReference::get).filter(java.util.Objects::nonNull)
                .map(Object::getClass).distinct().count() != 3)
            throw new IllegalStateException("Missing Soak resource instrumentation");
        var retained = name.endsWith("-cleanup")
            ? players.keySet().stream().map(n -> "\"" + n + "\"").toList().toString() : "[]";
        Files.writeString(Path.of("resources-" + name + ".json"),
            "{\"playerContexts\":" + contexts + ",\"cacheEntries\":" + entries + ",\"liveJobs\":" + jobs
            + ",\"platformThreads\":" + threads + ",\"retainedPlayers\":" + retained + "}");
    }
}
