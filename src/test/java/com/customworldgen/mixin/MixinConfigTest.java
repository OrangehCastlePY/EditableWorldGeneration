package com.customworldgen.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the mixins against the game they are built for.
 *
 * <p>Everything here fails at launch rather than at build time, and only on the version that moved:
 * a class named in a config but renamed crashes on startup, a class that exists but was never listed
 * silently does nothing, a mixin on a class that has become an interface is rejected while preparing,
 * and a method that has been renamed is never injected. None of it shows up in a compile, which is
 * exactly why it is worth asserting — this file exists because a target quietly became an interface
 * between two versions and the mod would not start.
 *
 * <p>The annotations are read from the class files rather than by reflection: {@code @Mixin} is kept
 * only to class level, so it is invisible at runtime.
 */
class MixinConfigTest {

    private record Config(String resource, String key, String packageName) {
    }

    private static final List<Config> CONFIGS = List.of(
            new Config("/customworldgen.mixins.json", "mixins", "com.customworldgen.mixin"),
            new Config("/customworldgen.client.mixins.json", "client", "com.customworldgen.mixin.client"));

    /** What one mixin class declares. */
    private record MixinDecl(String simpleName, boolean isInterface, List<String> targets,
                             List<String> injected) {
    }

    private static Set<String> listedIn(Config config) throws IOException {
        try (InputStream in = MixinConfigTest.class.getResourceAsStream(config.resource())) {
            assertNotNull(in, config.resource() + " is missing from the built resources");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            JsonArray names = root.getAsJsonArray(config.key());
            assertNotNull(names, config.resource() + " has no \"" + config.key() + "\" list");
            Set<String> listed = new TreeSet<>();
            for (JsonElement element : names) {
                listed.add(element.getAsString());
            }
            return listed;
        }
    }

    /**
     * Every mixin class file on the classpath.
     *
     * <p>All classpath entries are walked, not just the first match: the test classes share these
     * package names and shadow the main output, so a single resource lookup finds a directory with no
     * mixins in it and every check below would pass without having looked at anything.
     */
    private static List<Path> mixinFiles() throws Exception {
        List<Path> files = new ArrayList<>();
        for (Config config : CONFIGS) {
            Enumeration<URL> urls = MixinConfigTest.class.getClassLoader()
                    .getResources(config.packageName().replace('.', '/'));
            while (urls.hasMoreElements()) {
                Path dir = Path.of(urls.nextElement().toURI());
                if (!Files.isDirectory(dir)) {
                    continue;
                }
                try (Stream<Path> listing = Files.list(dir)) {
                    listing.filter(path -> path.getFileName().toString().endsWith("Mixin.class"))
                            .forEach(files::add);
                }
            }
        }
        assertTrue(!files.isEmpty(), "no mixin classes were found to check");
        return files;
    }

    private static MixinDecl read(Path file) throws IOException {
        List<String> targets = new ArrayList<>();
        List<String> injected = new ArrayList<>();
        boolean[] isInterface = new boolean[1];
        String[] name = new String[1];

        try (InputStream in = Files.newInputStream(file)) {
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public void visit(int version, int access, String className, String signature,
                                  String superName, String[] interfaces) {
                    name[0] = className.substring(className.lastIndexOf('/') + 1);
                    isInterface[0] = (access & Opcodes.ACC_INTERFACE) != 0;
                }

                @Override
                public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                    if (!"Lorg/spongepowered/asm/mixin/Mixin;".equals(descriptor)) {
                        return null;
                    }
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public AnnotationVisitor visitArray(String arrayName) {
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visit(String unused, Object value) {
                                    if (value instanceof Type type) {
                                        targets.add(type.getClassName());
                                    } else if (value instanceof String string) {
                                        // The string form, used for a nested target.
                                        targets.add(string);
                                    }
                                }
                            };
                        }
                    };
                }

                @Override
                public MethodVisitor visitMethod(int access, String methodName, String descriptor,
                                                 String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                            if (!annotation.startsWith("Lorg/spongepowered/asm/mixin/injection/")) {
                                return null;
                            }
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public AnnotationVisitor visitArray(String arrayName) {
                                    if (!"method".equals(arrayName)) {
                                        return null;
                                    }
                                    return new AnnotationVisitor(Opcodes.ASM9) {
                                        @Override
                                        public void visit(String unused, Object value) {
                                            injected.add(String.valueOf(value));
                                        }
                                    };
                                }
                            };
                        }
                    };
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return new MixinDecl(name[0], isInterface[0], targets, injected);
    }

    private static Class<?> resolve(String name) throws ClassNotFoundException {
        try {
            return Class.forName(name, false, MixinConfigTest.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            // A nested target is written with a dot in source but loads with a dollar.
            int dot = name.lastIndexOf('.');
            return Class.forName(name.substring(0, dot) + "$" + name.substring(dot + 1), false,
                    MixinConfigTest.class.getClassLoader());
        }
    }

    @Test
    void everyListedMixinExists() throws IOException {
        List<String> missing = new ArrayList<>();
        for (Config config : CONFIGS) {
            for (String name : listedIn(config)) {
                try {
                    Class.forName(config.packageName() + "." + name, false,
                            MixinConfigTest.class.getClassLoader());
                } catch (ClassNotFoundException e) {
                    missing.add(config.packageName() + "." + name);
                }
            }
        }
        assertTrue(missing.isEmpty(), "listed in a mixin config but not present: " + missing);
    }

    @Test
    void everyMixinClassIsListed() throws Exception {
        List<String> unlisted = new ArrayList<>();
        for (Config config : CONFIGS) {
            Set<String> listed = listedIn(config);
            String dir = config.packageName().replace('.', '/');
            for (Path file : mixinFiles()) {
                if (!file.getParent().toString().replace('\\', '/').endsWith(dir)) {
                    continue;
                }
                String simple = file.getFileName().toString().replace(".class", "");
                if (!listed.contains(simple)) {
                    unlisted.add(config.packageName() + "." + simple);
                }
            }
        }
        assertTrue(unlisted.isEmpty(), "mixin classes that no config loads: " + unlisted);
    }

    /**
     * A mixin on an interface must itself be an interface, or Mixin refuses it while preparing and the
     * game does not start. Easy to walk into, because a version can turn a class into an interface
     * without changing anything the compiler sees.
     */
    @Test
    void everyMixinMatchesItsTargetKind() throws Exception {
        List<String> wrong = new ArrayList<>();
        for (Path file : mixinFiles()) {
            MixinDecl decl = read(file);
            for (String target : decl.targets()) {
                Class<?> resolved = resolve(target);
                if (resolved.isInterface() != decl.isInterface()) {
                    wrong.add(decl.simpleName() + " is a " + (decl.isInterface() ? "interface" : "class")
                            + " but " + resolved.getSimpleName() + " is a"
                            + (resolved.isInterface() ? "n interface" : " class"));
                }
            }
        }
        assertTrue(wrong.isEmpty(), "mixin target kind mismatch: " + wrong);
    }

    /** Every method a mixin injects into has to still exist on one of its targets. */
    @Test
    void everyInjectedMethodExists() throws Exception {
        List<String> missing = new ArrayList<>();
        for (Path file : mixinFiles()) {
            MixinDecl decl = read(file);
            List<Class<?>> targets = new ArrayList<>();
            for (String target : decl.targets()) {
                targets.add(resolve(target));
            }
            for (String selector : decl.injected()) {
                // A selector may carry a descriptor to pick between overloads; the name proves it is
                // still there.
                String method = selector.contains("(")
                        ? selector.substring(0, selector.indexOf('('))
                        : selector;
                boolean found = targets.stream().anyMatch(target -> "<init>".equals(method)
                        ? target.getDeclaredConstructors().length > 0
                        : Stream.of(target.getDeclaredMethods())
                                .anyMatch(candidate -> candidate.getName().equals(method)));
                if (!found) {
                    missing.add(decl.simpleName() + " injects into " + method + ", absent from "
                            + targets.stream().map(Class::getSimpleName).toList());
                }
            }
        }
        assertTrue(missing.isEmpty(), "mixin targets that no longer exist: " + missing);
    }
}
