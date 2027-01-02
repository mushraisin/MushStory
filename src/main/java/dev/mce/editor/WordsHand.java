package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.scene.SceneText;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.ScreenText;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;

/** Words on the screen of the game, pulled to their place and made larger right in the picture (D271). Counted in points of the whole screen. */
final class WordsHand {
    private static final int ROOM = 4, GRIP = 6;

    private final AskScreen on;
    private final Supplier<JsonObject> words;
    private boolean held, moved, grows;
    private double offX, offY, far, was;
    /** When they began to come, or 0: they stand whole. */
    private long since;

    WordsHand(AskScreen on, Supplier<JsonObject> words) {
        this.on = on;
        this.words = words;
    }

    /** They come and go once more. */
    void plays() {
        since = System.nanoTime();
    }

    /** A place by its name is a place in numbers as soon as it is pulled. */
    static JsonArray place(JsonObject o) {
        if (o.get("at") instanceof JsonArray a && a.size() == 2) return a;
        JsonArray at = new JsonArray();
        look(o).at().forEach(at::add);
        return at;
    }

    static ScreenText look(JsonObject o) {
        return ScreenText.MAP.codec().parse(JsonOps.INSTANCE, o).resultOrPartial(e -> {})
                .orElseGet(() -> ScreenText.MAP.codec().parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow());
    }

    private String text(JsonObject o) {
        String key = Suggest.text(o, "text");
        return on.tree().text.getOrDefault(key, key.startsWith("mce.story.") ? "..." : key);
    }

    private SceneText.Laid laid() {
        JsonObject o = words.get();
        return SceneText.lay(text(o), look(o), on.width, on.height);
    }

    private static boolean over(SceneText.Laid a, double x, double y) {
        return x > a.x() - ROOM && x < a.x() + a.w() + ROOM && y > a.y() - ROOM && y < a.y() + a.h() + ROOM;
    }

    private static boolean corner(SceneText.Laid a, double x, double y) {
        return Math.abs(x - a.x() - a.w() - ROOM) < GRIP && Math.abs(y - a.y() - a.h() - ROOM) < GRIP;
    }

    boolean grab(double x, double y) {
        SceneText.Laid a = laid();
        grows = corner(a, x, y);
        if (!grows && !over(a, x, y)) return false;
        JsonObject o = words.get();
        double atX = place(o).get(0).getAsDouble() * on.width, atY = place(o).get(1).getAsDouble() * on.height;
        held = true;
        moved = false;
        offX = atX - x;
        offY = atY - y;
        far = Math.max(4, Math.hypot(offX, offY));
        was = TextHand.size(o);
        since = 0;
        return true;
    }

    boolean drag(double x, double y) {
        if (!held) return false;
        if (!moved && !grows && Math.hypot(x + offX - place(words.get()).get(0).getAsDouble() * on.width, y + offY - place(words.get()).get(1).getAsDouble() * on.height) < 2)
            return true;
        if (!moved) on.tree().history.remember(on.tree());
        moved = true;
        JsonObject o = words.get();
        if (grows) {
            double atX = place(o).get(0).getAsDouble() * on.width, atY = place(o).get(1).getAsDouble() * on.height;
            TextHand.size(o, Math.hypot(x - atX, y - atY) / far * was);
        } else TextHand.put(o, TextHand.near(x + offX, on.width), TextHand.near(y + offY, on.height));
        on.tree().dirty = true;
        on.changed();
        return true;
    }

    boolean release() {
        boolean had = held;
        held = false;
        return had;
    }

    boolean scroll(double x, double y, double by) {
        if (!over(laid(), x, y)) return false;
        JsonObject o = words.get();
        on.tree().history.remember(on.tree());
        double now = TextHand.size(o);
        TextHand.size(o, now + Math.signum(by) * (now < 3 ? 0.2 : 0.5));
        on.tree().dirty = true;
        on.changed();
        return true;
    }

    void render(GuiGraphics g, double x, double y, List<JsonObject> others) {
        int w = on.width, h = on.height;
        for (JsonObject o : others) { // the other words of the same list, so that they do not lie on each other
            ScreenText look = look(o);
            g.setColor(1, 1, 1, 0.35f);
            SceneText.draw(g, text(o), look, 1e6, 1e6, w, h);
            g.flush();
            g.setColor(1, 1, 1, 1);
        }
        JsonObject o = words.get();
        ScreenText look = look(o);
        int ticks = o.has("ticks") ? o.get("ticks").getAsInt() : 60;
        double age = since == 0 ? 1e6 : (System.nanoTime() - since) / 5e7;
        if (since != 0 && age > ticks + 8) {
            since = 0;
            age = 1e6;
        }
        if (age < ticks || since == 0) SceneText.draw(g, text(o), look, age, since == 0 ? 1e6 : ticks - age, w, h);
        if (since != 0) return;
        SceneText.Laid a = laid();
        int x0 = (int) a.x() - ROOM, y0 = (int) a.y() - ROOM, x1 = (int) Math.ceil(a.x() + a.w()) + ROOM, y1 = (int) Math.ceil(a.y() + a.h()) + ROOM;
        Ui.frame(g, x0, y0, x1, y1, held || over(a, x, y) ? Ui.gold() : 0xC0FFFFFF);
        g.fill(x1 - 4, y1 - 4, x1 + 4, y1 + 4, corner(a, x, y) || held && grows ? 0xFFFFFFFF : Ui.gold());
        if (held && !grows) TextHand.lines(g, place(o).get(0).getAsDouble(), place(o).get(1).getAsDouble(), w, h);
    }
}
