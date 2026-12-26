package dev.mce.client.play;

import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** The clues the player has found, with their words and pictures. */
final class ClueBook extends PlayView {
    record Clue(String id, String text, ItemStack item) {}

    private final PlayTools tools;
    final Map<String, Clue> all = new LinkedHashMap<>();
    final PhotoStore photos = new PhotoStore();

    ClueBook(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        String id = o.get("id").getAsString();
        ItemStack item = o.has("item")
                ? new ItemStack(BuiltInRegistries.ITEM.get(
                        ResourceLocation.parse(o.get("item").getAsString())))
                : ItemStack.EMPTY;
        all.put(
                id,
                new Clue(id, o.has("text") ? tools.text().apply(o.get("text").getAsString()) : "", item));
    }

    @Override
    void off(JsonObject o) {
        all.remove(o.get("name").getAsString());
    }

    @Override
    void reset() {
        all.clear();
        photos.clear();
    }
}
