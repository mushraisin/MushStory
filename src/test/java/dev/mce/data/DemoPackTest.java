package dev.mce.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.validate.Severity;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class DemoPackTest {
    @Test
    void demoPackLoadsWithoutIssues() {
        StoryRegistry r = TestPacks.load("demo");
        var notInfo = r.report().issues().stream()
                .filter(i -> i.severity() != Severity.INFO)
                .toList();
        assertTrue(notInfo.isEmpty(), () -> TestPacks.describe(notInfo));
        assertEquals(13, r.report().files());
        assertEquals(10, r.fileCount());
        assertEquals(5, r.variables().size());
        assertTrue(r.dialogues().containsKey(ResourceLocation.parse("demo:lyra_intro")));
        assertTrue(r.scenes().containsKey(ResourceLocation.parse("demo:prologue/crash")));
        assertEquals("Lyra", r.text("en_us", "mce.story.demo.npc.lyra"));
        assertEquals("Lyra", r.text("de_de", "mce.story.demo.npc.lyra"), "falls back to en_us");
        assertEquals("missing.key", r.text("en_us", "missing.key"), "falls back to the key");
    }

    @Test
    void exampleStoriesLoadWithoutIssues() {
        assertEquals(4, clean("silent_bell").scenes().size());
        StoryRegistry night = clean("night_watch");
        assertEquals(4, night.npcs().size());
        assertEquals(1, night.triggers().size());
    }

    private static StoryRegistry clean(String pack) {
        var files = new dev.mce.data.load.DirectorySource(
                        java.nio.file.Path.of("examples/" + pack).toAbsolutePath(),
                        dev.mce.data.load.RawFile.Origin.DATAPACK,
                        pack)
                .read();
        StoryRegistry r = new dev.mce.data.load.StoryLoader(
                        dev.mce.data.load.JsonMigrator.standard(), dev.mce.data.validate.KnownIds.ANY)
                .load(files, 1);
        var notInfo = r.report().issues().stream()
                .filter(i -> i.severity() != Severity.INFO)
                .toList();
        assertTrue(notInfo.isEmpty(), () -> TestPacks.describe(notInfo));
        return r;
    }
}
