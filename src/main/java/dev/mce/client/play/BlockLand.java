package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.Reader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A place built of blocks that a pack may build otherwise (D166, D171): {@code assets/mce/stands/<name>.json}.
 * {@code layers} go from the floor up, rows from the back to the front, letters are the blocks of {@code palette}.
 *
 * @param more all that the file says, for what the place needs besides blocks
 */
record BlockLand(JsonObject isle, JsonObject more) {
    static BlockLand of(String name) {
        var at = ResourceLocation.fromNamespaceAndPath("mce", "stands/" + name + ".json");
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(at)) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
            return new BlockLand(isle(o), o);
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().warn("The place {} cannot be read", at, e);
            JsonObject none = new JsonObject();
            none.add("palette", new JsonObject());
            none.add("layers", new JsonArray());
            return new BlockLand(isle(none), none);
        }
    }

    /** Blocks the author has built (D172), where the place says something else than its file. */
    BlockLand with(JsonObject corner, JsonObject otherwise) {
        JsonObject all = more.deepCopy();
        otherwise.asMap().forEach((k, v) -> {
            if (v.isJsonNull()) all.remove(k);
            else all.add(k, v);
        });
        return new BlockLand(corner, all);
    }

    BlockState block(String field, String usual) {
        return IsleLook.state(more.has(field) ? more.get(field).getAsString() : usual);
    }

    int color(String field, int usual) {
        return more.has(field) ? Integer.parseInt(more.get(field).getAsString().substring(1), 16) : usual;
    }

    /** Several numbers, or null. */
    double[] numbers(String field) {
        if (!more.has(field)) return null;
        return more.getAsJsonArray(field).asList().stream()
                .mapToDouble(e -> e.getAsDouble())
                .toArray();
    }

    double number(String field, double usual) {
        return more.has(field) ? more.get(field).getAsDouble() : usual;
    }

    private static int corner(JsonObject o, String field, int usual) {
        return o.has(field) ? o.get(field).getAsInt() : usual;
    }

    private static JsonObject isle(JsonObject o) {
        JsonObject palette = o.getAsJsonObject("palette");
        JsonArray layers = o.getAsJsonArray("layers");
        int left = corner(o, "left", -5), back = corner(o, "back", -3), floor = corner(o, "floor", -1);
        JsonArray kinds = new JsonArray(), blocks = new JsonArray(), stands = new JsonArray();
        String letters = String.join("", palette.keySet());
        palette.entrySet().forEach(e -> kinds.add(e.getValue()));
        for (int y = 0; y < layers.size(); y++)
            for (int z = 0; z < layers.get(y).getAsJsonArray().size(); z++) {
                String row = layers.get(y).getAsJsonArray().get(z).getAsString();
                for (int x = 0; x < row.length(); x++) {
                    int kind = letters.indexOf(row.charAt(x));
                    if (kind < 0) continue;
                    blocks.add(left + x);
                    blocks.add(floor + y);
                    blocks.add(back + z);
                    blocks.add(kind);
                }
            }
        for (int i = 0; i < 3; i++) stands.add(0);
        JsonObject out = new JsonObject();
        out.add("kinds", kinds);
        out.add("blocks", blocks);
        out.add("stands", stands);
        out.addProperty("yaw", 0);
        return out;
    }
}
