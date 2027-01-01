import java.io.IOException;
import java.lang.classfile.*;
import java.lang.reflect.AccessFlag;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Check the Java-facing surface of the actual publications, including erased generic arguments. */
class CheckSignatures {
    private static final String ROOT = "dev/tarkan/titlemanager/";
    private static final Pattern TYPE = Pattern.compile("L(" + ROOT + "[\\w/$]+)");
    private static final Set<String> experimental = new HashSet<>();
    private static final Map<String, Set<String>> signatures = new TreeMap<>();

    private static boolean marked(AttributedElement element) {
        return element.findAttribute(Attributes.runtimeInvisibleAnnotations()).stream()
            .flatMap(attribute -> attribute.annotations().stream())
            .anyMatch(annotation -> annotation.className().equalsString("L" + ROOT + "ExperimentalTitleManagerApi;"));
    }

    private static boolean exposed(AccessFlags flags) {
        return !flags.has(AccessFlag.SYNTHETIC) &&
            (flags.has(AccessFlag.PUBLIC) || flags.has(AccessFlag.PROTECTED));
    }

    private static void collect(Set<String> types, AttributedElement element, String descriptor) {
        if (marked(element)) return;
        var signature = element.findAttribute(Attributes.signature())
            .map(attribute -> attribute.signature().stringValue()).orElse(descriptor);
        TYPE.matcher(signature).results().forEach(match -> types.add(match.group(1)));
    }

    private static void read(Path root) throws IOException {
        int count = 0;
        try (var files = Files.walk(root)) {
            for (var file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                var model = ClassFile.of().parse(file);
                var name = model.thisClass().asInternalName();
                if (!exposed(model.flags()) || name.contains("/internal/") || model.findAttribute(Attributes.enclosingMethod()).isPresent()) continue;
                count++;
                if (marked(model)) {
                    experimental.add(name);
                    continue;
                }
                var types = signatures.computeIfAbsent(name, ignored -> new TreeSet<>());
                model.superclass().ifPresent(parent -> types.add(parent.asInternalName()));
                model.interfaces().forEach(parent -> types.add(parent.asInternalName()));
                collect(types, model, "");
                for (var field : model.fields()) {
                    if (exposed(field.flags())) collect(types, field, field.fieldType().stringValue());
                }
                for (var method : model.methods()) {
                    if (!exposed(method.flags()) || marked(method)) continue;
                    collect(types, method, method.methodType().stringValue());
                    method.findAttribute(Attributes.exceptions()).ifPresent(attribute ->
                        attribute.exceptions().forEach(exception -> types.add(exception.asInternalName())));
                }
            }
        }
        if (count == 0) fail("No JVM API signatures found in " + root);
    }

    private static void fail(String message) {
        System.err.println(message.replace('/', '.'));
        System.exit(1);
    }

    public static void main(String[] args) throws IOException {
        for (String file : args) {
            var path = Path.of(file);
            if (Files.isDirectory(path)) read(path);
            else try (var jar = FileSystems.newFileSystem(path)) {
                read(jar.getPath("/"));
            }
        }
        signatures.forEach((source, types) -> {
            for (String type : types) {
                if (!type.startsWith(ROOT)) continue;
                if (type.contains("/internal/")) fail("Internal type " + type + " in public signature of " + source);
                if (experimental.contains(type)) fail("Experimental type " + type + " in stable signature of " + source);
                if (!signatures.containsKey(type)) fail("Unpublished type " + type + " in stable signature of " + source);
            }
        });
    }
}
