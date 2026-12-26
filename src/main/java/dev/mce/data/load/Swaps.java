package dev.mce.data.load;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.data.validate.KnownIds;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Puts other things in the place of those whose mod is not there (D202). The files of the author stay as they are. */
final class Swaps {
    /** By story, what for what. */
    private final Map<String, Map<String, String>> all = new HashMap<>();

    Swaps(Collection<RawFile> files, KnownIds known) {
        for (RawFile f : files)
            if (f.kind() == FileKind.PROJECT && f.json().isPresent() && f.json().get() instanceof JsonObject o)
                if (o.get("swaps") instanceof JsonArray list)
                    for (JsonElement e : list) read(f.id().getNamespace(), e, known);
    }

    private void read(String story, JsonElement e, KnownIds known) {
        if (!(e instanceof JsonObject o) || !o.has("missing") || !o.has("use")) return; // told about when it is read
        String missing = o.get("missing").getAsString(), use = o.get("use").getAsString();
        ResourceLocation id = ResourceLocation.tryParse(missing);
        if (id != null && !known.any(id)) all.computeIfAbsent(story, s -> new HashMap<>()).put(missing, use);
    }

    JsonElement in(RawFile file, JsonElement json) {
        Map<String, String> mine = all.get(file.id().getNamespace());
        return mine == null || file.kind() == FileKind.PROJECT || file.kind() == FileKind.LANG ? json : swap(json, mine);
    }

    private static JsonElement swap(JsonElement e, Map<String, String> by) {
        if (e instanceof JsonObject o) {
            JsonObject out = new JsonObject();
            o.entrySet().forEach(x -> out.add(x.getKey(), swap(x.getValue(), by)));
            return out;
        }
        if (e instanceof JsonArray a) {
            JsonArray out = new JsonArray();
            a.forEach(x -> out.add(swap(x, by)));
            return out;
        }
        if (!(e instanceof JsonPrimitive p) || !p.isString()) return e;
        String s = p.getAsString(), use = by.get(s);
        int state = s.indexOf('['); // the state of a block means nothing for another one
        if (use == null && state > 0) use = by.get(s.substring(0, state));
        return use == null ? e : new JsonPrimitive(use);
    }
}
