package dev.mce.runtime.timeline;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Other places a scene points at ({@code "target": "anchor:tower"}), in the space of the scene (D22).
 * Only the server knows the places of a world, so it sends them along with the scene.
 */
public final class ScenePlaces {
    private static final String PREFIX = "anchor:";
    private static final Codec<Map<String, V3>> CODEC = Codec.unboundedMap(Codec.STRING, V3.CODEC);

    private ScenePlaces() {}

    /** The places the scene names and {@code find} knows; a missing one falls back to the scene's own place. */
    public static Map<String, V3> of(SceneDef scene, AnchorFrame frame, Function<String, Optional<AnchorFrame>> find) {
        Map<String, V3> out = new TreeMap<>();
        for (String name : names(scene)) {
            find.apply(name).ifPresent(a -> out.put(name, frame.toLocal(new V3(a.x(), a.y(), a.z()))));
        }
        return out;
    }

    public static Set<String> names(SceneDef scene) {
        Set<String> out = new TreeSet<>();
        collect(SceneDef.CODEC.encodeStart(JsonOps.INSTANCE, scene).getOrThrow(), out);
        return out;
    }

    private static void collect(JsonElement e, Set<String> out) {
        if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> collect(x, out));
        else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String field : new String[] {"target", "lookAt"}) {
                if (o.get(field) instanceof JsonPrimitive p && p.getAsString().startsWith(PREFIX)) {
                    out.add(p.getAsString().substring(PREFIX.length()));
                }
            }
            o.entrySet().forEach(x -> collect(x.getValue(), out));
        }
    }

    public static JsonElement write(Map<String, V3> places) {
        return CODEC.encodeStart(JsonOps.INSTANCE, places).getOrThrow();
    }

    public static Map<String, V3> read(JsonElement json) {
        return CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }
}
