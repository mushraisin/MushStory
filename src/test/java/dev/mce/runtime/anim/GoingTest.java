package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Whoever goes keeps their legs for it, whatever else they do (D188). */
class GoingTest {
    private static AnimDef of(String name) throws IOException {
        var json = JsonParser.parseString(
                        Files.readString(Path.of("src/main/resources/data/mce/mce/animations", name + ".json")))
                .getAsJsonObject();
        json.remove("schemaVersion");
        return AnimDef.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    @Test
    void breathingAndANodLeaveTheLegsToTheWalk() throws IOException {
        for (String name : new String[] {"breathe", "nod", "shield_eyes", "point", "idle_lost"}) {
            var free = Going.free(of(name));
            assertTrue(free.contains(Bone.LEFT_LEG) && free.contains(Bone.RIGHT_SHIN), name);
            assertFalse(free.contains(Bone.HEAD), name);
        }
        assertTrue(Going.free(of("breathe")).contains(Bone.LEFT_ARM), "arms that only hang swing with the walk");
        assertFalse(Going.free(of("shield_eyes")).contains(Bone.RIGHT_ARM) && Going.free(of("shield_eyes")).contains(Bone.LEFT_ARM),
                "the hand over the eyes stays there");
    }

    @Test
    void aKickAndSittingKeepAll() throws IOException {
        for (String name : new String[] {"kick", "kneel", "crawl", "lie", "dodge"})
            assertTrue(Going.free(of(name)).isEmpty(), name);
    }
}
