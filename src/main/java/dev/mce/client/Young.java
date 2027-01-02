package dev.mce.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.mce.data.model.Figure;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/** Skins of children: whoever wears one has the usual body, whatever the document says (D263). */
public final class Young {
    private static final String PACK = "mce:textures/entity/player/";
    private static final Set<String> SKINS = read();
    private static final Map<String, Boolean> DRESSED = new ConcurrentHashMap<>();

    private Young() {}

    /** One of the pack, or one put together in the wardrobe over such a skin. */
    public static boolean child(String skin) {
        if (SKINS.contains(skin)) return true;
        return NeoForge.EVENT_BUS.post(new DressEvent(skin)).text().map(t -> DRESSED.computeIfAbsent(t, Young::over)).orElse(false);
    }

    public static Figure figure(String skin, Figure told) {
        return told != Figure.USUAL && child(skin) ? Figure.USUAL : told;
    }

    private static boolean over(String dress) {
        try {
            JsonElement base = JsonParser.parseString(dress).getAsJsonObject().get("base");
            return base != null && SKINS.contains(base.getAsString());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static Set<String> read() {
        Set<String> out = new HashSet<>();
        try (InputStream in = Young.class.getResourceAsStream("/assets/mce/skins.json")) {
            if (in == null) throw new IOException("skins.json is missing");
            for (JsonElement e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) {
                var o = e.getAsJsonObject();
                if (o.get("age").getAsString().equals("child"))
                    out.add(PACK + (o.get("slim").getAsBoolean() ? "slim/" : "wide/") + o.get("id").getAsString() + ".png");
            }
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("MCE/Editor/").error("The list of skins cannot be read", e);
        }
        return out;
    }
}
