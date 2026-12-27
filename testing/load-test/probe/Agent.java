package loadtest;

import java.lang.classfile.ClassFile;
import java.lang.classfile.CodeBuilder;
import java.lang.classfile.MethodModel;
import java.lang.classfile.TypeKind;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.Map;

import static java.lang.constant.ConstantDescs.*;

/** Only loaded in isolated load-test JVMs. Targets the pinned Paper build. */
public final class Agent implements ClassFileTransformer {
    private static final String TICK = "processPacketsAndTick";
    private static final Map<String, String> TARGETS = Map.of(
        "net/minecraft/server/MinecraftServer", TICK,
        "org/bukkit/craftbukkit/scheduler/CraftTask", "run",
        "org/bukkit/craftbukkit/scheduler/CraftFuture", "run",
        "org/bukkit/plugin/RegisteredListener", "callEvent",
        "dev/tarkan/titlemanager/bukkit/command/TitleManagerCommandDispatcher", "onCommand",
        "dev/tarkan/titlemanager/shaded/kotlinx/coroutines/DispatchedTask", "run"
    );
    private static final ClassDesc PROBE = Probe.class.describeConstable().orElseThrow();
    private static final ClassDesc PLUGIN = ClassDesc.of("org.bukkit.plugin.Plugin");

    public static void premain(String args, Instrumentation instrumentation) throws Exception {
        Probe.open();
        instrumentation.addTransformer(new Agent());
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
        if (name == null) return null;
        if (Boolean.getBoolean("loadtest.soak") && Resources.targets(name)) return Resources.watch(bytes);
        if (!TARGETS.containsKey(name)) return null;
        var file = ClassFile.of();
        var model = file.parse(bytes);
        String target = TARGETS.get(name);
        return file.transformClass(model, (builder, element) -> {
            if (!(element instanceof MethodModel method) || !method.methodName().equalsString(target)) {
                builder.with(element);
                return;
            }
            var owner = model.thisClass().asSymbol();
            var signature = method.methodTypeSymbol();
            int flags = method.flags().flagsMask();
            // Retain original bytecode and stack maps. A small wrapper handles
            // both normal and exceptional exits without loading Paper dependencies.
            builder.withMethod("measured$" + target, signature, flags, method::forEach);
            builder.withMethodBody(target, signature, flags, code ->
                wrap(code, owner, target, signature, name.startsWith("org/bukkit/")));
            System.out.println("Probe installed " + name + "." + target);
        });
    }

    private static void wrap(CodeBuilder code, ClassDesc owner, String target, MethodTypeDesc signature, boolean bukkit) {
        if (target.equals(TICK)) {
            code.invokestatic(PROBE, "startTick", MTD_void);
            invokeOriginal(code, owner, target, signature);
            code.aload(0).invokestatic(PROBE, "endTick", MethodTypeDesc.of(CD_void, CD_Object)).return_();
            return;
        }

        if (bukkit) {
            String getter = target.equals("callEvent") ? "getPlugin" : "getOwner";
            code.aload(0).invokevirtual(owner, getter, MethodTypeDesc.of(PLUGIN));
        } else {
            code.aload(0);
        }
        int active = code.allocateLocal(TypeKind.INT);
        code.invokestatic(PROBE, "enter", MethodTypeDesc.of(CD_boolean, CD_Object)).istore(active);
        var exit = MethodTypeDesc.of(CD_void, CD_boolean);
        code.trying(body -> {
            invokeOriginal(body, owner, target, signature);
            body.iload(active).invokestatic(PROBE, "exit", exit).return_(TypeKind.from(signature.returnType()));
        }, handler -> handler.catchingAll(body ->
            body.iload(active).invokestatic(PROBE, "exit", exit).athrow()));
    }

    private static void invokeOriginal(CodeBuilder code, ClassDesc owner, String target, MethodTypeDesc signature) {
        code.aload(0);
        for (int i = 0; i < signature.parameterCount(); i++)
            code.loadLocal(TypeKind.from(signature.parameterType(i)), code.parameterSlot(i));
        code.invokespecial(owner, "measured$" + target, signature);
    }
}
