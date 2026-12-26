package dev.mce.client.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.core.Look;
import dev.mce.core.Style;
import dev.mce.core.Style.Layer;
import dev.mce.core.Style.Paint;
import dev.mce.core.Style.Texture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.util.GsonHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The styles of the game part (D92): {@code look/styles/<id>.json} of the mod, of packs and of the config folder. */
public final class Styles {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Look");
    private static final String DIR = "styles/";
    /** In the order they are offered; those of packs come after. */
    private static final List<String> OWN = List.of("moth", "paper", "oak", "deepslate", "forest", "machine", "nether");

    private final LookFiles files;
    private final Map<String, Style> read = new HashMap<>();

    Styles(LookFiles files) {
        this.files = files;
    }

    void forget() {
        read.clear();
    }

    /** The style with this name; the first one when there is none. */
    public Style get(String id) {
        String of = id == null || id.isBlank() ? Style.FIRST : id;
        Style s = read.computeIfAbsent(of, this::load);
        return s.parts().isEmpty() && !of.equals(Style.FIRST) ? get(Style.FIRST) : s;
    }

    /** All there are. */
    public List<String> all() {
        TreeSet<String> more = new TreeSet<>();
        Minecraft.getInstance()
                .getResourceManager()
                .listResources("look/styles", f -> f.getPath().endsWith(".json"))
                .keySet()
                .stream()
                .filter(f -> f.getNamespace().equals("mce"))
                .forEach(f -> more.add(name(f.getPath())));
        Path dir = files.path(DIR);
        try (Stream<Path> s = Files.isDirectory(dir) ? Files.list(dir) : Stream.empty()) {
            s.filter(p -> p.toString().endsWith(".json"))
                    .forEach(p -> more.add(name(p.getFileName().toString())));
        } catch (IOException e) {
            LOGGER.warn("Cannot look into {}: {}", dir, e.toString());
        }
        List<String> out = new ArrayList<>(OWN);
        more.stream().filter(m -> !OWN.contains(m)).forEach(out::add);
        return out;
    }

    private static String name(String path) {
        return path.substring(path.lastIndexOf('/') + 1, path.length() - ".json".length());
    }

    private Style load(String id) {
        JsonObject o = files.json(DIR + id + ".json");
        try {
            return parse(id, o);
        } catch (RuntimeException e) {
            LOGGER.warn("The style {} is not right: {}", id, e.toString());
            return new Style(id, true, "", Style.LETTER, Style.EDGE, 0, Map.of(), Map.of(), Map.of());
        }
    }

    static Style parse(String id, JsonObject o) {
        Map<String, List<Layer>> parts = new HashMap<>();
        for (Map.Entry<String, JsonElement> e :
                GsonHelper.getAsJsonObject(o, "parts", new JsonObject()).entrySet()) {
            List<Layer> all = new ArrayList<>();
            for (JsonElement l : e.getValue().getAsJsonArray()) all.add(layer(l.getAsJsonObject()));
            parts.put(e.getKey(), List.copyOf(all));
        }
        return new Style(
                id,
                GsonHelper.getAsBoolean(o, "shadow", true),
                GsonHelper.getAsString(o, "signs", ""),
                Looks.color(GsonHelper.getAsString(o, "letter", ""), Style.LETTER),
                Looks.color(GsonHelper.getAsString(o, "edge", ""), Style.EDGE),
                num(o, "crest", 0),
                tones(o, "colors"),
                tones(o, "world"),
                Map.copyOf(parts));
    }

    private static Map<Look.Tone, Integer> tones(JsonObject o, String of) {
        JsonObject all = GsonHelper.getAsJsonObject(o, of, new JsonObject());
        Map<Look.Tone, Integer> out = new EnumMap<>(Look.Tone.class);
        for (Look.Tone t : Look.Tone.values())
            if (all.has(t.id())) out.put(t, Looks.color(all.get(t.id()).getAsString(), t.usual));
        return out;
    }

    private static int num(JsonObject o, String key, int usual) {
        return GsonHelper.getAsInt(o, key, usual);
    }

    private static Paint paint(JsonElement e) {
        String s = e.getAsString();
        return s.startsWith("#")
                ? new Paint(null, Looks.color(s, 0xFF000000))
                : new Paint(Look.Tone.valueOf(s.toUpperCase(Locale.ROOT)), 0);
    }

    private static Texture texture(JsonObject o, String key) {
        int tint = Looks.color(GsonHelper.getAsString(o, "tint", "#ffffffff"), 0xFF000000);
        return new Texture(
                o.get(key).getAsString(),
                Math.max(1, num(o, "size", 16)),
                tint,
                Math.max(1, num(o, "frames", 1)),
                Math.max(1, num(o, "ticks", 2)));
    }

    private static int side(JsonObject o, String key) {
        return switch (GsonHelper.getAsString(o, key, "middle")) {
            case "left", "top" -> -1;
            case "right", "bottom" -> 1;
            default -> 0;
        };
    }

    private static Layer layer(JsonObject o) {
        int in = num(o, "in", 0) - num(o, "out", 0);
        if (o.has("fill")) {
            JsonArray c = o.getAsJsonArray("fill");
            return new Layer.Fill(in, paint(c.get(0)), paint(c.get(c.size() - 1)), num(o, "low", 0));
        }
        if (o.has("tile")) return new Layer.Tile(in, texture(o, "tile"), GsonHelper.getAsFloat(o, "alpha", 1));
        if (o.has("shade")) return new Layer.Shade(in, Math.clamp(num(o, "shade", 4), 1, 16));
        if (o.has("strip")) return new Layer.Strip(in, texture(o, "strip"), num(o, "from", 0), num(o, "thick", 8));
        if (o.has("frame")) return new Layer.Frame(in, paint(o.get("frame")));
        if (o.has("row"))
            return new Layer.Row(
                    in,
                    o.get("row").getAsString(),
                    Math.max(2, num(o, "step", 12)),
                    num(o, "at", 0),
                    num(o, "keep", 0),
                    num(o, "top", 0));
        if (o.has("nine"))
            return new Layer.Nine(
                    in, o.get("nine").getAsString(), num(o, "border", 8), GsonHelper.getAsBoolean(o, "hollow", false));
        String pic = o.get("pic").getAsString();
        boolean file = pic.endsWith(".png");
        return new Layer.Pic(
                in,
                file ? null : pic,
                file ? texture(o, "pic") : null,
                side(o, "x"),
                side(o, "y"),
                num(o, "dx", 0),
                num(o, "dy", 0),
                num(o, "least", 0));
    }
}
