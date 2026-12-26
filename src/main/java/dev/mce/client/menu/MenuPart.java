package dev.mce.client.menu;

import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.util.GsonHelper;

/**
 * One thing of the main menu (D71). Its place is counted from a side or the middle of the screen, so it stays
 * right in a window of another size.
 *
 * @param kind {@code button}, {@code text} or {@code picture}
 * @param act what a button does, one of {@link #ACTS}
 * @param arg a world, an address or a link for it
 * @param sideX -1 from the left, 0 from the middle, 1 from the right; {@code sideY} the same from above
 * @param frame a button without it is only words
 * @param color of the words, or null
 * @param intro how a picture comes: empty, {@code soft} or the name of a {@link Strip}; {@code outro} how it goes
 */
public record MenuPart(
        String kind,
        String text,
        String act,
        String arg,
        int sideX,
        int sideY,
        int x,
        int y,
        int w,
        int h,
        boolean frame,
        Integer color,
        String file,
        String intro,
        String outro) {
    public static final String BUTTON = "button", TEXT = "text", PICTURE = "picture";
    public static final List<String> ACTS = List.of(
            "new_game",
            "continue",
            "worlds",
            "servers",
            "server",
            "options",
            "language",
            "mods",
            "credits",
            "link",
            "quit",
            "nothing");

    /** Those that need {@link #arg}. */
    public static boolean asks(String act) {
        return act.equals("new_game") || act.equals("server") || act.equals("link");
    }

    public static MenuPart of(JsonObject o) {
        return new MenuPart(
                GsonHelper.getAsString(o, "kind", BUTTON),
                GsonHelper.getAsString(o, "text", ""),
                GsonHelper.getAsString(o, "do", "nothing"),
                GsonHelper.getAsString(o, "arg", ""),
                Integer.signum(GsonHelper.getAsInt(o, "sideX", 0)),
                Integer.signum(GsonHelper.getAsInt(o, "sideY", 0)),
                GsonHelper.getAsInt(o, "x", 0),
                GsonHelper.getAsInt(o, "y", 0),
                Math.clamp(GsonHelper.getAsInt(o, "w", 120), 4, 2000),
                Math.clamp(GsonHelper.getAsInt(o, "h", 20), 4, 2000),
                GsonHelper.getAsBoolean(o, "frame", true),
                o.has("color") ? dev.mce.client.look.Looks.color(o.get("color").getAsString(), -1) : null,
                GsonHelper.getAsString(o, "file", ""),
                GsonHelper.getAsString(o, "intro", ""),
                GsonHelper.getAsString(o, "outro", ""));
    }

    public int left(int width) {
        return sideX < 0 ? x : sideX > 0 ? width - x - w : width / 2 + x - w / 2;
    }

    public int top(int height) {
        return sideY < 0 ? y : sideY > 0 ? height - y - h : height / 2 + y - h / 2;
    }

    /** Writes the place of something whose upper left corner is here; the side is the nearest one. */
    public static void place(JsonObject o, int left, int top, int width, int height) {
        MenuPart p = of(o);
        int cx = left + p.w / 2, cy = top + p.h / 2;
        int sideX = cx < width / 3 ? -1 : cx > width * 2 / 3 ? 1 : 0;
        // a column of buttons in the middle must not be torn apart
        int sideY = cy < height * 0.15 ? -1 : cy > height * 0.88 ? 1 : 0;
        o.addProperty("sideX", sideX);
        o.addProperty("sideY", sideY);
        o.addProperty("x", sideX < 0 ? left : sideX > 0 ? width - left - p.w : left + p.w / 2 - width / 2);
        o.addProperty("y", sideY < 0 ? top : sideY > 0 ? height - top - p.h : top + p.h / 2 - height / 2);
    }
}
