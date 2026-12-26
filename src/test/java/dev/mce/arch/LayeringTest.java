package dev.mce.arch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Enforces ARCHITECTURE §2: layers depend downward only, and no common code references client
 * classes (which would crash the dedicated server). Reads compiled bytecode so nothing is loaded.
 */
class LayeringTest {
    private static final List<String> CLIENT_ONLY_PREFIXES =
            List.of("net/minecraft/client/", "com/mojang/blaze3d/", "net/neoforged/neoforge/client/");

    /** Package prefix of the referencing class → prefixes it must not reference. */
    private static final Map<String, List<String>> FORBIDDEN = Map.of(
            "dev/mce/api/",
                    List.of(
                            "dev/mce/data/",
                            "dev/mce/runtime/",
                            "dev/mce/client/",
                            "dev/mce/editor/",
                            "dev/mce/compat/"),
            "dev/mce/core/",
                    List.of(
                            "dev/mce/data/",
                            "dev/mce/runtime/",
                            "dev/mce/client/",
                            "dev/mce/editor/",
                            "dev/mce/compat/"),
            "dev/mce/data/",
                    List.of(
                            "dev/mce/MceServices",
                            "dev/mce/MceMod",
                            "dev/mce/runtime/",
                            "dev/mce/client/",
                            "dev/mce/editor/",
                            "dev/mce/compat/"),
            "dev/mce/runtime/", List.of("dev/mce/client/", "dev/mce/editor/", "dev/mce/compat/"),
            "dev/mce/client/", List.of("dev/mce/editor/"));

    /** Packages allowed to touch client classes. Everything else is common code. */
    private static final List<String> CLIENT_PACKAGES =
            List.of("dev/mce/client/", "dev/mce/editor/", "dev/mce/compat/");

    @Test
    void layersDependDownwardOnly() throws IOException {
        List<String> violations = new ArrayList<>();
        for (ClassRefs c : scan()) {
            FORBIDDEN.forEach((layer, banned) -> {
                if (!c.name.startsWith(layer)) return;
                for (String ref : c.refs) {
                    for (String b : banned) {
                        if (ref.startsWith(b)) violations.add(c.name + " -> " + ref);
                    }
                }
            });
        }
        assertTrue(violations.isEmpty(), "Layer violations:\n" + String.join("\n", violations));
    }

    @Test
    void commonCodeNeverReferencesClientClasses() throws IOException {
        List<String> violations = new ArrayList<>();
        for (ClassRefs c : scan()) {
            if (CLIENT_PACKAGES.stream().anyMatch(c.name::startsWith)) continue;
            for (String ref : c.refs) {
                boolean clientRef = CLIENT_ONLY_PREFIXES.stream().anyMatch(ref::startsWith)
                        || CLIENT_PACKAGES.stream().anyMatch(ref::startsWith);
                if (clientRef) violations.add(c.name + " -> " + ref);
            }
        }
        assertTrue(violations.isEmpty(), "Client references in common code:\n" + String.join("\n", violations));
    }

    @Test
    void scannerSeesTheMod() throws IOException {
        assertFalse(scan().isEmpty(), "No classes found; check mce.mainClassesDirs");
    }

    private record ClassRefs(String name, Set<String> refs) {}

    private static List<ClassRefs> scan() throws IOException {
        String dirs = System.getProperty("mce.mainClassesDirs");
        if (dirs == null) throw new IllegalStateException("mce.mainClassesDirs not set (run through Gradle)");
        List<ClassRefs> out = new ArrayList<>();
        for (String dir : dirs.split(java.io.File.pathSeparator)) {
            Path root = Path.of(dir);
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> files = Files.walk(root)) {
                for (Path p : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                    out.add(read(p));
                }
            }
        }
        return out;
    }

    private static ClassRefs read(Path file) throws IOException {
        Set<String> refs = new TreeSet<>();
        String[] self = new String[1];
        try (InputStream in = Files.newInputStream(file)) {
            ClassReader reader = new ClassReader(in);
            self[0] = reader.getClassName();
            // The remapper sees every type name in signatures, descriptors, annotations and code.
            reader.accept(
                    new ClassRemapper(new ClassWriter(0), new Remapper() {
                        @Override
                        public String map(String internalName) {
                            refs.add(internalName);
                            return internalName;
                        }
                    }),
                    0);
        }
        return new ClassRefs(self[0], refs);
    }
}
