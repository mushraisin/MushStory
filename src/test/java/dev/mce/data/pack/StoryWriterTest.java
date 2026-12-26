package dev.mce.data.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.mce.data.StoryRegistry;
import dev.mce.data.TestPacks;
import dev.mce.data.load.DirectorySource;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoryWriterTest {
    @TempDir
    Path tmp;

    @Test
    void forkedStoryLoadsToTheSameRegistry() throws IOException {
        StoryRegistry demo = TestPacks.load("demo");
        Map<String, byte[]> files = StoryWriter.write(demo, "demo");
        for (var e : files.entrySet()) {
            Path p = tmp.resolve(e.getKey());
            Files.createDirectories(p.getParent());
            Files.write(p, e.getValue());
        }
        StoryRegistry back = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY)
                .load(new DirectorySource(tmp, RawFile.Origin.WORKSPACE, "fork").read(), 1);
        assertFalse(back.report().hasErrors(), () -> TestPacks.describe(TestPacks.errors(back)));
        assertEquals(demo.dialogues(), back.dialogues());
        assertEquals(demo.scenes(), back.scenes());
        assertEquals(demo.npcs(), back.npcs());
        assertEquals(demo.quests(), back.quests());
        assertEquals(demo.triggers(), back.triggers());
        assertEquals(demo.variables(), back.variables());
        assertEquals(demo.projects(), back.projects());
        assertEquals(demo.lang(), back.lang());
        // writing again gives the same bytes
        Map<String, byte[]> again = StoryWriter.write(back, "demo");
        assertEquals(files.keySet(), again.keySet());
        files.forEach((k, v) -> assertEquals(new String(v), new String(again.get(k)), k));
    }
}
