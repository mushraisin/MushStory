package dev.mce.runtime.story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class StoryProgressTest {
    @Test
    void progressSurvivesASaveAndBrokenPlayers() {
        UUID player = new UUID(1, 2);
        String json = "{\"begun\":{\"" + player + "\":[\"a:main\"]},\"reached\":{\"nobody\":[],\"" + player
                + "\":[\"a:two\",\"a:good\"]}}";
        StoryProgress progress = new StoryProgress(() -> null);
        progress.load(JsonParser.parseString(json).getAsJsonObject());
        assertTrue(progress.reached(player, ResourceLocation.parse("a:good")));
        assertFalse(progress.reached(player, ResourceLocation.parse("a:bad")));
        JsonObject saved = progress.save();
        StoryProgress again = new StoryProgress(() -> null);
        again.load(saved);
        assertEquals(saved, again.save());
        again.load(new JsonObject()); // a world from before there was progress
        assertFalse(again.reached(player, ResourceLocation.parse("a:good")));
    }
}
