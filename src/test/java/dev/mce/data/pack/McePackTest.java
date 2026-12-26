package dev.mce.data.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.TestPacks;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class McePackTest {
    @TempDir
    Path tmp;

    private static byte[] export(Path root, String created) throws IOException {
        Map<String, byte[]> files = McePack.collect(root, "demo");
        return McePack.write(McePack.manifest("demo", "1.0.0", "test", created, files), files);
    }

    @Test
    void exportImportExportIsByteIdentical() throws IOException {
        byte[] first = export(TestPacks.root("demo"), "2026-12-18T00:00:00Z");
        McePack.Contents in = McePack.read(new ByteArrayInputStream(first));
        assertEquals(14, in.files().size(), "the demo pack has 13 story files and a skin");
        McePack.extract(in, tmp);
        byte[] second = export(tmp, "2026-12-18T00:00:00Z");
        assertArrayEquals(first, second);
        // a different timestamp only changes the manifest
        McePack.Contents later = McePack.read(new ByteArrayInputStream(export(tmp, "2027-01-01T00:00:00Z")));
        assertEquals(in.manifest().sha256(), later.manifest().sha256());
    }

    @Test
    void exportedPackIsAlsoADatapack() throws IOException {
        McePack.Contents in = McePack.read(new ByteArrayInputStream(export(TestPacks.root("demo"), "x")));
        assertTrue(in.files().keySet().stream().allMatch(p -> p.startsWith("data/demo/mce/")));
    }

    @Test
    void rejectsZipSlipAndTampering() throws IOException {
        assertThrows(
                IOException.class, () -> McePack.read(new ByteArrayInputStream(zip("data/x/../../evil.txt", "boom"))));
        assertThrows(
                IOException.class,
                () -> McePack.read(new ByteArrayInputStream(zip("data/demo/mce/a.json", "{}"))),
                "no manifest");
        byte[] ok = export(TestPacks.root("demo"), "x");
        McePack.Contents in = McePack.read(new ByteArrayInputStream(ok));
        Map<String, byte[]> files = new java.util.TreeMap<>(in.files());
        String any = files.keySet().iterator().next();
        files.put(any, "{\"tampered\": true}".getBytes(StandardCharsets.UTF_8));
        byte[] bad = McePack.write(in.manifest(), files);
        assertThrows(IOException.class, () -> McePack.read(new ByteArrayInputStream(bad)), "hash mismatch");
    }

    @Test
    void safePaths() {
        assertTrue(McePack.safe("data/demo/mce/scenes/a.json"));
        assertTrue(McePack.safe("assets/demo/textures/skin.png"));
        assertTrue(!McePack.safe("../x"));
        assertTrue(!McePack.safe("data/demo/../../x"));
        assertTrue(!McePack.safe("/data/demo/x"));
        assertTrue(!McePack.safe("data\\demo\\x"));
    }

    private static byte[] zip(String name, String content) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry(name));
            z.write(content.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        return out.toByteArray();
    }

    @Test
    void writesFilesOnlyUnderTheTarget() throws IOException {
        McePack.Contents in = McePack.read(new ByteArrayInputStream(export(TestPacks.root("demo"), "x")));
        McePack.extract(in, tmp.resolve("proj"));
        assertTrue(Files.exists(tmp.resolve("proj/data/demo/mce/project.json")));
    }
}
