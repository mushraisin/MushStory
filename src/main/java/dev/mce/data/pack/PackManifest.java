package dev.mce.data.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code manifest.json} of a {@code .mcepack}: what it is and a SHA-256 per file. {@code created}
 * is the only field that changes between two exports of the same content.
 */
public record PackManifest(
        int format, String namespace, String version, String mceVersion, String created, Map<String, String> sha256) {
    public static final int FORMAT = 1;

    public PackManifest {
        sha256 = Map.copyOf(new TreeMap<>(sha256));
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("format", format);
        o.addProperty("namespace", namespace);
        o.addProperty("version", version);
        o.addProperty("mce", mceVersion);
        o.addProperty("created", created);
        JsonArray files = new JsonArray();
        new TreeMap<>(sha256).forEach((path, hash) -> {
            JsonObject f = new JsonObject();
            f.addProperty("path", path);
            f.addProperty("sha256", hash);
            files.add(f);
        });
        o.add("files", files);
        return o;
    }

    public static PackManifest fromJson(JsonObject o) {
        Map<String, String> files = new TreeMap<>();
        if (o.has("files")) {
            o.getAsJsonArray("files").forEach(e -> {
                JsonObject f = e.getAsJsonObject();
                files.put(f.get("path").getAsString(), f.get("sha256").getAsString());
            });
        }
        return new PackManifest(
                o.has("format") ? o.get("format").getAsInt() : 0,
                o.has("namespace") ? o.get("namespace").getAsString() : "",
                o.has("version") ? o.get("version").getAsString() : "0.0.0",
                o.has("mce") ? o.get("mce").getAsString() : "",
                o.has("created") ? o.get("created").getAsString() : "",
                files);
    }
}
