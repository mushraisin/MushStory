package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.client.Young;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.LoggerFactory;

/** The skins the mod brings along, painted by tools/dress, and who the people on them are (D222, D262). */
final class OurSkins {
    /**
     * @param age adult, child or old
     * @param theme work, old, world, now, ahead or dark
     * @param plain somebody new may look like this without being asked
     */
    record Who(boolean she, String age, String theme, boolean plain) {}

    static final List<String> THEMES = List.of("work", "old", "world", "now", "ahead", "dark");

    static final Map<String, Who> ALL = read();
    static final List<String> WOMEN = plain(true), MEN = plain(false);

    private OurSkins() {}

    private static final double SMALL = 1.3;

    /** The skin of a man or a child takes the form of a woman off; a child is small until the author says another height. */
    static void suit(JsonObject model, String skin) {
        Who w = ALL.get(skin);
        if (w != null && !w.she || Young.child(skin)) model.remove("bust");
        boolean small = model.has("height") && model.get("height").getAsDouble() == SMALL;
        if (!Young.child(skin)) {
            if (small) model.remove("height");
        } else if (!model.has("height")) model.addProperty("height", SMALL);
    }

    private static List<String> plain(boolean she) {
        return ALL.entrySet().stream()
                .filter(e -> e.getValue().plain && e.getValue().she == she && !e.getValue().age.equals("child"))
                .map(Map.Entry::getKey)
                .toList();
    }

    private static Map<String, Who> read() {
        Map<String, Who> out = new LinkedHashMap<>();
        try (InputStream in = OurSkins.class.getResourceAsStream("/assets/mce/skins.json")) {
            if (in == null) throw new IOException("skins.json is missing");
            List<JsonElement> all = new ArrayList<>(
                    JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray().asList());
            for (JsonElement e : all) {
                JsonObject o = e.getAsJsonObject();
                out.put(
                        EditorKnown.OURS + (o.get("slim").getAsBoolean() ? "slim/" : "wide/") + o.get("id").getAsString() + ".png",
                        new Who(
                                o.get("she").getAsBoolean(),
                                o.get("age").getAsString(),
                                o.get("theme").getAsString(),
                                o.get("plain").getAsBoolean()));
            }
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("MCE/Editor/").error("The list of skins cannot be read", e);
        }
        return out;
    }
}
