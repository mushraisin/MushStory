package dev.mce.client.menu;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.look.Looks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.GsonHelper;

/**
 * The main menu of a story (D71), {@code menu.json} of the look.
 *
 * @param on false leaves the menu of the game
 * @param back {@code world} (the turning view of the game), {@code picture}, {@code film} or {@code color}
 * @param dim how dark it is made, 0 to 1
 * @param music an ogg, or empty for that of the game
 */
public record MenuDef(boolean on, String back, String file, int color, float dim, String music, List<MenuPart> parts) {
    public static final String FILE = "menu.json";
    public static final List<String> BACKS = List.of("world", "picture", "film", "color");

    public static MenuDef of(JsonObject o) {
        List<MenuPart> parts = new ArrayList<>();
        for (JsonElement e : GsonHelper.getAsJsonArray(o, "parts", new JsonArray()))
            parts.add(MenuPart.of(e.getAsJsonObject()));
        return new MenuDef(
                GsonHelper.getAsBoolean(o, "on", false),
                GsonHelper.getAsString(o, "back", "world"),
                GsonHelper.getAsString(o, "file", ""),
                Looks.color(GsonHelper.getAsString(o, "color", "#161a28"), 0xFF000000),
                Math.clamp(GsonHelper.getAsFloat(o, "dim", 0.25f), 0, 1),
                GsonHelper.getAsString(o, "music", ""),
                List.copyOf(parts));
    }

    /** What one begins with: a name and a column of buttons on the left. The words are keys, so they are translated. */
    public static JsonObject first() {
        JsonObject o = new JsonObject();
        o.addProperty("on", true);
        o.addProperty("back", "world");
        o.addProperty("dim", 0.3);
        JsonArray parts = new JsonArray();
        parts.add(part("text", "mce.menu.name", "", -96, 180, 24));
        String[] acts = {"continue", "new_game", "worlds", "options", "quit"};
        for (int i = 0; i < acts.length; i++)
            parts.add(part("button", "mce.menu.do." + acts[i], acts[i], -40 + i * 26, 140, 20));
        o.add("parts", parts);
        return o;
    }

    private static JsonObject part(String kind, String text, String act, int y, int w, int h) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", kind);
        o.addProperty("text", text);
        if (!act.isEmpty()) o.addProperty("do", act);
        o.addProperty("sideX", -1);
        o.addProperty("sideY", 0);
        o.addProperty("x", 40);
        o.addProperty("y", y);
        o.addProperty("w", w);
        o.addProperty("h", h);
        return o;
    }
}
