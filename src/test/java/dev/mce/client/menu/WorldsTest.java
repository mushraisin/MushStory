package dev.mce.client.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldsTest {
    /** What a copied world takes along: how all was before it was played, but nobody's things and no deleted documents. */
    @Test
    void aCopyBeginsAnew(@TempDir Path dir) throws IOException {
        Path from = dir.resolve("from"), to = dir.resolve("to");
        for (String s : new String[] {
            "level.dat", "session.lock", "data/mce_story.dat", "data/mce_story_backup_1.dat", "data/mce_played.dat", "playerdata/a.dat",
            "region/r.0.0.mca", "mce/trial.json", "mce/workspace/a/project.json", "mce/workspace_backup/a/b.json"
        }) {
            Files.createDirectories(from.resolve(s).getParent());
            Files.writeString(from.resolve(s), s);
        }
        Worlds.clean(from, to);
        for (String s : new String[] {"level.dat", "data/mce_story.dat", "data/mce_played.dat", "region/r.0.0.mca", "mce/workspace/a/project.json", "mce/begin.json"})
            assertTrue(Files.exists(to.resolve(s)), s);
        for (String s : new String[] {"session.lock", "playerdata", "data/mce_story_backup_1.dat", "mce/trial.json", "mce/workspace_backup"})
            assertFalse(Files.exists(to.resolve(s)), s);
        assertEquals("level.dat", Files.readString(from.resolve("level.dat")));
        assertFalse(Files.exists(from.resolve("mce/begin.json")), "the real world has been marked");
    }
}
