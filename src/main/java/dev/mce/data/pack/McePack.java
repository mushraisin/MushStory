package dev.mce.data.pack;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * The {@code .mcepack} file (M7, D14): a zip that is also a datapack ({@code pack.mcmeta}),
 * with {@code manifest.json} and the story files under {@code data/<ns>/} and {@code
 * assets/<ns>/}. Writing is deterministic: sorted entries, fixed entry times, fixed compression,
 * so the same content gives the same bytes (apart from the manifest's {@code created}).
 */
public final class McePack {
    public static final String MANIFEST = "manifest.json";
    public static final String MCMETA = "pack.mcmeta";
    /** Data pack format of MC 1.21.1. */
    public static final int PACK_FORMAT = 48;

    static final long ENTRY_TIME = 315532800000L; // 1980-01-01, the earliest zip time
    static final int MAX_ENTRIES = 10_000;
    static final long MAX_FILE = 16L * 1024 * 1024;
    static final long MAX_TOTAL = 64L * 1024 * 1024;
    private static final Pattern SAFE = Pattern.compile("(data|assets)/[a-z0-9_.-]+/[a-z0-9_./-]+");

    /** Pack content: manifest plus files by pack path. */
    public record Contents(PackManifest manifest, Map<String, byte[]> files) {}

    private McePack() {}

    /** Collects {@code data/<ns>/**} and {@code assets/<ns>/**} of one namespace from a pack-shaped folder. */
    public static Map<String, byte[]> collect(Path root, String namespace) throws IOException {
        Map<String, byte[]> out = new TreeMap<>();
        for (String top : new String[] {"data", "assets"}) {
            Path dir = root.resolve(top).resolve(namespace);
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path p : walk.filter(Files::isRegularFile).sorted().toList()) {
                    String rel = root.relativize(p).toString().replace('\\', '/');
                    if (safe(rel)) out.put(rel, Files.readAllBytes(p));
                }
            }
        }
        return out;
    }

    public static PackManifest manifest(
            String namespace, String version, String mceVersion, String created, Map<String, byte[]> files) {
        Map<String, String> hashes = new TreeMap<>();
        files.forEach((path, bytes) -> hashes.put(path, sha256(bytes)));
        return new PackManifest(PackManifest.FORMAT, namespace, version, mceVersion, created, hashes);
    }

    public static void write(PackManifest manifest, Map<String, byte[]> files, OutputStream out) throws IOException {
        Map<String, byte[]> all = new TreeMap<>();
        all.put(MANIFEST, pretty(manifest.toJson()));
        all.put(MCMETA, mcmeta(manifest.namespace()));
        files.forEach((path, bytes) -> {
            if (!safe(path)) throw new IllegalArgumentException("unsafe pack path: " + path);
            all.put(path, bytes);
        });
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
        zip.setLevel(9);
        for (var e : all.entrySet()) {
            ZipEntry entry = new ZipEntry(e.getKey());
            entry.setTime(ENTRY_TIME);
            zip.putNextEntry(entry);
            zip.write(e.getValue());
            zip.closeEntry();
        }
        zip.finish();
    }

    public static byte[] write(PackManifest manifest, Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(manifest, files, out);
        return out.toByteArray();
    }

    /** Reads and checks a pack: safe paths only, size limits, hashes must match the manifest. */
    public static Contents read(InputStream in) throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        PackManifest manifest = null;
        long total = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(in, StandardCharsets.UTF_8)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (++count > MAX_ENTRIES) throw new IOException("too many entries");
                if (e.isDirectory()) continue;
                String name = e.getName();
                byte[] bytes = zip.readNBytes((int) MAX_FILE + 1);
                if (bytes.length > MAX_FILE) throw new IOException("file too large: " + name);
                total += bytes.length;
                if (total > MAX_TOTAL) throw new IOException("pack too large");
                if (name.equals(MANIFEST)) {
                    manifest = PackManifest.fromJson(JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                            .getAsJsonObject());
                } else if (name.equals(MCMETA)) {
                    continue;
                } else if (safe(name)) {
                    files.put(name, bytes);
                } else {
                    throw new IOException("unsafe path in pack: " + name);
                }
            }
        }
        if (manifest == null) throw new IOException("no manifest.json");
        if (manifest.format() > PackManifest.FORMAT) {
            throw new IOException("pack format " + manifest.format() + " is newer than this mod supports ("
                    + PackManifest.FORMAT + ")");
        }
        for (var f : files.entrySet()) {
            String want = manifest.sha256().get(f.getKey());
            if (want == null || !want.equals(sha256(f.getValue())))
                throw new IOException("hash mismatch: " + f.getKey());
        }
        for (String listed : manifest.sha256().keySet()) {
            if (!files.containsKey(listed)) throw new IOException("missing file: " + listed);
        }
        return new Contents(manifest, files);
    }

    /** Writes the files under {@code dest} (a workspace project folder). */
    public static void extract(Contents contents, Path dest) throws IOException {
        Path root = dest.toAbsolutePath().normalize();
        for (var f : contents.files().entrySet()) {
            Path target = root.resolve(f.getKey()).normalize();
            if (!target.startsWith(root)) throw new IOException("unsafe path: " + f.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, f.getValue());
        }
    }

    static boolean safe(String path) {
        return SAFE.matcher(path).matches() && !path.contains("..") && !path.contains("//") && !path.endsWith("/");
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] pretty(com.google.gson.JsonElement json) {
        return (new GsonBuilder()
                                .setPrettyPrinting()
                                .disableHtmlEscaping()
                                .create()
                                .toJson(json) + "\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] mcmeta(String namespace) {
        String s = "{\n  \"pack\": {\n    \"pack_format\": " + PACK_FORMAT
                + ",\n    \"description\": \"MCE story pack: " + namespace + "\"\n  }\n}\n";
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
