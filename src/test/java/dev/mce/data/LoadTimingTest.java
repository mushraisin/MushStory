package dev.mce.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.load.DirectorySource;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 200 dialogue files: logs the load time; the bound is loose so slow CI does not flake. */
class LoadTimingTest {
    @Test
    void twoHundredFiles(@TempDir Path tmp) throws IOException {
        Path demo = TestPacks.root("demo");
        try (Stream<Path> s = Files.walk(demo)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                Path to = tmp.resolve(demo.relativize(p).toString());
                Files.createDirectories(to.getParent());
                Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Path dialogue = tmp.resolve("data/demo/mce/dialogues/lyra_intro.json");
        String text = Files.readString(dialogue);
        for (int i = 0; i < 190; i++) {
            Files.writeString(tmp.resolve("data/demo/mce/dialogues/copy_" + i + ".json"), text);
        }
        var files = new DirectorySource(tmp, RawFile.Origin.DATAPACK, "timing").read();
        assertTrue(files.size() >= 200);
        long start = System.nanoTime();
        StoryRegistry r = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(files, 1);
        long millis = (System.nanoTime() - start) / 1_000_000;
        System.out.println("[LoadTimingTest] " + files.size() + " files decoded + validated in " + millis + " ms");
        assertFalse(r.report().hasErrors(), () -> TestPacks.describe(TestPacks.errors(r)));
        assertTrue(millis < 10_000, "load took " + millis + " ms");
    }

    private static long used() {
        for (int i = 0; i < 4; i++) System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }

    /** Budget: 100 loaded scenes in 50 MB, and one scene to a client in 64 KB or in parts. */
    @Test
    void aHundredLongScenes() {
        StringBuilder b = new StringBuilder("{\"schemaVersion\":1,\"duration\":2400,\"tracks\":[");
        for (int a = 0; a < 4; a++) {
            b.append(a == 0 ? "" : ",")
                    .append("{\"type\":\"actor\",\"target\":\"a")
                    .append(a)
                    .append("\",\"keys\":[");
            for (int t = 0; t < 2400; t += 8) {
                b.append(t == 0 ? "" : ",").append("{\"t\":").append(t);
                b.append(",\"pos\":[").append(Math.round(Math.sin(t + a) * 500) / 100.0);
                b.append(",0,")
                        .append(t * 0.01)
                        .append("],\"rot\":[0,")
                        .append(t % 360)
                        .append(",0],\"smooth\":true}");
            }
            b.append("]}");
        }
        String text = b.append("]}").toString();
        var files = new java.util.ArrayList<RawFile>();
        for (int i = 0; i < 100; i++) {
            files.add(new RawFile(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("big", "s" + i),
                    dev.mce.data.load.FileKind.SCENE,
                    RawFile.Origin.DATAPACK,
                    "budget",
                    java.util.Optional.of(com.google.gson.JsonParser.parseString(text)),
                    java.util.Optional.empty()));
        }
        long before = used(), start = System.nanoTime();
        StoryRegistry r = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(files, 1);
        long millis = (System.nanoTime() - start) / 1_000_000, mb = (used() - before) >> 20;
        int packet = dev.mce.runtime.net.ScenePayloads.gzip(text).length / 1024;
        System.out.println(
                "[budget] 100 scenes of 1200 keys: " + millis + " ms, " + mb + " MB, " + packet + " KB each");
        assertTrue(r.scenes().size() == 100, () -> TestPacks.describe(TestPacks.errors(r)));
        assertTrue(mb < 50, mb + " MB");

        var line = new dev.mce.runtime.timeline.SceneTimeline(
                r.scenes().values().iterator().next(), java.util.Map.of());
        double sum = 0;
        for (int i = 0; i < 20_000; i++) sum += frame(line, i % 2400); // warm up
        start = System.nanoTime();
        for (int i = 0; i < 10_000; i++) sum += frame(line, i % 2400);
        System.out.println(
                "[budget] where 4 people are: " + (System.nanoTime() - start) / 1e7 + " us a frame " + (sum > 0));
    }

    private static double frame(dev.mce.runtime.timeline.SceneTimeline line, double t) {
        double sum = 0;
        for (String a : new String[] {"a0", "a1", "a2", "a3"}) {
            sum += line.actor(a, t).orElseThrow().pos().x()
                    + line.walk(a, t).orElseThrow().distance();
        }
        return sum;
    }
}
