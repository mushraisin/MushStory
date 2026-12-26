package dev.mce.client.look;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The files of the look (D70): first those in {@code config/mce/look}, where the editor writes, then
 * {@code assets/mce/look} of the resource packs and mods.
 */
public final class LookFiles {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Look");
    private final Path dir = FMLPaths.CONFIGDIR.get().resolve("mce").resolve("look");

    /** Where the file is or would be written. */
    public Path path(String name) {
        Path p = dir.resolve(name).normalize();
        if (!p.startsWith(dir)) throw new IllegalArgumentException(name);
        return p;
    }

    private static ResourceLocation packed(String name) {
        return ResourceLocation.tryParse("mce:look/" + name);
    }

    /** Null when there is no such file. */
    public InputStream open(String name) throws IOException {
        if (name.isBlank()) return null;
        Path p = path(name);
        if (Files.isRegularFile(p)) return Files.newInputStream(p);
        ResourceLocation id = packed(name);
        var found =
                id == null ? null : Minecraft.getInstance().getResourceManager().getResource(id);
        return found == null || found.isEmpty() ? null : found.get().open();
    }

    /** All of a file, or null. */
    public byte[] read(String name) {
        try (InputStream in = open(name)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Cannot read {}: {}", name, e.toString());
            return null;
        }
    }

    /** A file on the disk with this in it, for what is too large to keep in memory. Null when there is none. */
    public Path onDisk(String name) {
        try {
            Path p = path(name);
            if (Files.isRegularFile(p)) return p;
            try (InputStream in = open(name)) {
                if (in == null) return null;
                Path copy = Files.createTempFile("mce", ".avi");
                copy.toFile().deleteOnExit();
                Files.copy(in, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return copy;
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Cannot read {}: {}", name, e.toString());
            return null;
        }
    }

    public JsonObject json(String name) {
        byte[] b = read(name);
        if (b == null) return new JsonObject();
        try {
            return JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            LOGGER.warn("{} is not right: {}", name, e.toString());
            return new JsonObject();
        }
    }

    public void write(String name, byte[] what) throws IOException {
        Path p = path(name);
        Files.createDirectories(p.getParent());
        Path part = p.resolveSibling(p.getFileName() + ".part");
        Files.write(part, what);
        Files.move(part, p, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    public void write(String name, JsonObject what) throws IOException {
        String text = new com.google.gson.GsonBuilder()
                .setPrettyPrinting()
                .disableHtmlEscaping()
                .create()
                .toJson(what);
        write(name, text.getBytes(StandardCharsets.UTF_8));
    }

    /** Everything as one resource pack, to give away with a modpack. */
    public Path pack(String name) throws IOException {
        Path out = Minecraft.getInstance().getResourcePackDirectory().resolve(name + ".zip");
        Files.createDirectories(out.getParent());
        List<Path> all;
        try (Stream<Path> s = Files.exists(dir) ? Files.walk(dir) : Stream.empty()) {
            all = s.filter(Files::isRegularFile)
                    .filter(p -> !p.toString().endsWith(".part"))
                    .toList();
        }
        int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(out))) {
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write(("{\"pack\":{\"pack_format\":" + format + ",\"description\":\"" + name + "\"}}")
                    .getBytes(StandardCharsets.UTF_8));
            for (Path p : all) {
                String at = dir.relativize(p).toString().replace('\\', '/');
                // what lies over the files of the game keeps its place (D197)
                zip.putNextEntry(new ZipEntry(at.startsWith("assets/") ? at : "assets/mce/look/" + at));
                Files.copy(p, zip);
            }
        }
        return out;
    }
}
