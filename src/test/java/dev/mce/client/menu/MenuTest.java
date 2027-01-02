package dev.mce.client.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MenuTest {
    @Test
    void aThingStaysWhereItIsPut() {
        for (int[] at : new int[][] {{3, 5}, {250, 170}, {259, 171}, {500, 330}}) {
            JsonObject o = new JsonObject();
            o.addProperty("w", 121);
            o.addProperty("h", 21);
            MenuPart.place(o, at[0], at[1], 641, 361);
            MenuPart p = MenuPart.of(o);
            assertEquals(at[0], p.left(641));
            assertEquals(at[1], p.top(361));
        }
    }

    @Test
    void theFirstMenuCanBeRead() {
        MenuDef m = MenuDef.of(MenuDef.first());
        assertTrue(m.on());
        assertEquals(6, m.parts().size());
        assertTrue(m.parts().stream()
                .filter(p -> p.kind().equals(MenuPart.BUTTON))
                .allMatch(p -> MenuPart.ACTS.contains(p.act())));
        assertFalse(MenuDef.of(new JsonObject()).on(), "without a file the menu of the game stays");
    }

    @Test
    void aNewGameHasNothingOfThePlayers(@TempDir Path dir) throws IOException {
        Path from = dir.resolve("world"), to = dir.resolve("copy");
        for (String f : new String[] {
            "level.dat",
            "session.lock",
            "playerdata/a.dat",
            "stats/a.json",
            "data/mce_story.dat",
            "data/mce_anchors.dat",
            "region/r.0.0.mca",
            "datapacks/stats/pack.mcmeta"
        }) {
            Files.createDirectories(from.resolve(f).getParent());
            Files.writeString(from.resolve(f), f);
        }
        Worlds.clean(from, to);
        for (String f :
                new String[] {"level.dat", "data/mce_anchors.dat", "region/r.0.0.mca", "datapacks/stats/pack.mcmeta"})
            assertTrue(Files.exists(to.resolve(f)), f);
        for (String f : new String[] {"session.lock", "playerdata", "stats"}) assertFalse(Files.exists(to.resolve(f)), f);
        // the save knows how all was before somebody played: it comes along, and the mark empties it when the copy is opened (D290)
        assertTrue(Files.exists(to.resolve("data/mce_story.dat")));
        assertTrue(Files.exists(to.resolve("mce").resolve("begin.json")), "the copy does not begin anew");
        assertTrue(Files.exists(from.resolve("playerdata/a.dat")), "the world itself is not touched");
    }
}
