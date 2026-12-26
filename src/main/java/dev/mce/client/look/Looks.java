package dev.mce.client.look;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.core.Look;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.util.GsonHelper;

/** The look that is on: read from {@code look.json} and its pictures, changed by the editor (D70). */
public final class Looks {
    public static final String FILE = "look.json";
    /** What may have a picture of its own, {@code <name>.png}. */
    public static final List<String> PIECES =
            List.of("window", "panel", "inset", "button", "button_hover", "button_picked", "button_off");

    public final LookFiles files = new LookFiles();
    public final Pictures pictures = new Pictures(files);
    public final Styles styles = new Styles(files);
    private JsonObject doc = new JsonObject();
    /** The one a story has put on for this player, or null. */
    private String told;

    /** When the game starts and after F3+T. */
    public void load() {
        pictures.forget();
        styles.forget();
        Tint.load();
        SceneSet.load(this);
        wear(files.json(FILE));
    }

    /** A story puts a style on; null or nothing gives back the usual one. */
    public void tell(String style) {
        String now = style == null || style.isBlank() ? null : style;
        if (Objects.equals(now, told)) return;
        told = now;
        MceServices.get().wear(MceServices.look().with(styles.get(told != null ? told : style())));
    }

    /** The style this look asks for. */
    public String style() {
        return GsonHelper.getAsString(doc, "style", dev.mce.core.Style.FIRST);
    }

    public JsonObject doc() {
        return doc.deepCopy();
    }

    /** Shows this look at once; {@link #save} keeps it. */
    public void wear(JsonObject next) {
        doc = next.deepCopy();
        MceServices.get().wear(read(doc));
    }

    private Look read(JsonObject o) {
        Map<Look.Tone, Integer> tones = new EnumMap<>(Look.Tone.class);
        JsonObject colors = GsonHelper.getAsJsonObject(o, "colors", new JsonObject());
        for (Look.Tone t : Look.Tone.values())
            if (colors.has(t.id())) tones.put(t, color(colors.get(t.id()).getAsString(), t.usual));
        Map<String, Look.Slice> slices = new HashMap<>();
        JsonObject corners = GsonHelper.getAsJsonObject(o, "corners", new JsonObject());
        for (String piece : PIECES)
            pictures.get(piece + ".png").ifPresent(p -> {
                int least = Math.min(p.width(), p.height());
                JsonObject c = GsonHelper.getAsJsonObject(corners, piece, new JsonObject());
                int corner = Math.clamp(GsonHelper.getAsInt(c, "picture", least / 3), 0, least / 2);
                int size = Math.clamp(GsonHelper.getAsInt(c, "screen", Math.min(corner, 8)), 0, 64);
                slices.put(piece, new Look.Slice(p.id(), p.width(), p.height(), corner, size));
            });
        return new Look(
                tones,
                slices,
                GsonHelper.getAsBoolean(o, "ornaments", true),
                styles.get(told != null ? told : style()));
    }

    /** {@code #rrggbb} keeps how see-through the usual colour is, {@code #aarrggbb} sets that too. */
    public static int color(String s, int usual) {
        try {
            long v = Long.parseLong(s.substring(1), 16);
            return s.length() > 7 ? (int) v : usual & 0xFF000000 | (int) v & 0xFFFFFF;
        } catch (RuntimeException e) {
            return usual;
        }
    }

    public void save() throws IOException {
        files.write(FILE, doc);
    }
}
