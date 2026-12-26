package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** The three files of a 3D character in a story (D59): form, picture, animations. */
public final class GeoFiles {
    public static final String DIR = "mce/models/", GEO = ".geo.json", MOVES = ".animation.json";

    /** How much room a model takes, in blocks. */
    public record Size(float width, float height) {
        public static final Size USUAL = new Size(0.6f, 1.8f);
    }

    private GeoFiles() {}

    /** The picture or the animations that lie next to a form. */
    public static ResourceLocation beside(ResourceLocation geo, String ending) {
        String path = geo.getPath();
        String base = path.endsWith(GEO) ? path.substring(0, path.length() - GEO.length()) : path;
        return geo.withPath(base + ending);
    }

    public static Optional<JsonObject> json(byte[] file) {
        try {
            JsonElement e = JsonParser.parseString(new String(file, StandardCharsets.UTF_8));
            return e.isJsonObject() ? Optional.of(e.getAsJsonObject()) : Optional.empty();
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    public static boolean isGeo(JsonObject file) {
        return !bones(file).isEmpty();
    }

    /** Names of the animations in a file. */
    public static Set<String> moves(JsonObject file) {
        return file.get("animations") instanceof JsonObject all ? all.keySet() : Set.of();
    }

    private static JsonArray bones(JsonObject file) {
        if (file.get("minecraft:geometry") instanceof JsonArray all
                && !all.isEmpty()
                && all.get(0) instanceof JsonObject one
                && one.get("bones") instanceof JsonArray bones) return bones;
        return new JsonArray();
    }

    /** From the cubes as they are drawn, without the turns of the bones. */
    public static Size size(JsonObject file) {
        double[] min = {1e9, 1e9, 1e9}, max = {-1e9, -1e9, -1e9};
        for (JsonElement b : bones(file)) {
            if (!(b.getAsJsonObject().get("cubes") instanceof JsonArray cubes)) continue;
            for (JsonElement c : cubes) {
                if (!(c.getAsJsonObject().get("origin") instanceof JsonArray at)
                        || !(c.getAsJsonObject().get("size") instanceof JsonArray size)) continue;
                for (int i = 0; i < 3; i++) {
                    min[i] = Math.min(min[i], at.get(i).getAsDouble());
                    max[i] = Math.max(
                            max[i], at.get(i).getAsDouble() + size.get(i).getAsDouble());
                }
            }
        }
        if (max[1] < min[1]) return Size.USUAL;
        double wide = (max[0] - min[0] + max[2] - min[2]) / 2 / 16, tall = max[1] / 16;
        return new Size((float) Math.clamp(wide, 0.3, 4), (float) Math.clamp(tall, 0.3, 8));
    }
}
