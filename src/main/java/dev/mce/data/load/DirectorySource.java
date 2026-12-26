package dev.mce.data.load;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

/**
 * Reads a pack-shaped folder: {@code <root>/data/<ns>/mce/**.json}. Used for world workspaces
 * (D4: {@code saves/<world>/mce/workspace/<project>/}) and for test packs.
 */
public final class DirectorySource implements PackSource {
    private final Path root;
    private final RawFile.Origin origin;
    private final String label;

    public DirectorySource(Path root, RawFile.Origin origin, String label) {
        this.root = root;
        this.origin = origin;
        this.label = label;
    }

    @Override
    public List<RawFile> read() {
        Path data = root.resolve("data");
        if (!Files.isDirectory(data)) return List.of();
        List<RawFile> out = new ArrayList<>();
        try (Stream<Path> namespaces = Files.list(data)) {
            for (Path nsDir : namespaces.filter(Files::isDirectory).sorted().toList()) {
                readNamespace(nsDir, out);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot list " + data, e);
        }
        return out;
    }

    private void readNamespace(Path nsDir, List<RawFile> out) throws IOException {
        String ns = nsDir.getFileName().toString();
        Path mce = nsDir.resolve("mce");
        if (!Files.isDirectory(mce) || !ResourceLocation.isValidNamespace(ns)) return;
        try (Stream<Path> files = Files.walk(mce)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                String rel = mce.relativize(file).toString().replace('\\', '/');
                FileKind.classify(rel).ifPresent(c -> {
                    ResourceLocation id = ResourceLocation.tryBuild(ns, c.path());
                    if (id == null) return;
                    String source = label + ":data/" + ns + "/mce/" + rel;
                    try {
                        out.add(JsonFiles.read(
                                id, c.kind(), origin, source, Files.newBufferedReader(file, StandardCharsets.UTF_8)));
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }
        }
    }
}
