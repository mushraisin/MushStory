package dev.mce.runtime.story;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class StoryAssetsTest {
    @Test
    void onlyStoryImagesAreServed() {
        assertTrue(StoryAssets.allowed(ResourceLocation.parse("demo:mce/skins/lyra.png")));
        assertFalse(StoryAssets.allowed(ResourceLocation.parse("demo:mce/dialogues/intro.json")));
        assertFalse(StoryAssets.allowed(ResourceLocation.parse("demo:loot_tables/chest.png")));
        assertFalse(StoryAssets.allowed(ResourceLocation.parse("demo:mce/../secret.png")));
    }
}
