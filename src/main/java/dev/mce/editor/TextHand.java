package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.scene.SceneText;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.ScreenText;
import dev.mce.data.model.TrackKey;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Free words of a scene are taken hold of right in the picture: pulled to their place, larger by a corner or the wheel. */
final class TextHand {
    /** Around the words, and how near a line in the middle or at a third pulls them to it. */
    private static final int ROOM = 4, NEAR = 5, GRIP = 5;

    private static final double[] LINES = {1 / 3.0, 0.5, 2 / 3.0};

    private final TimelineScreen s;
    private JsonObject held;
    private boolean moved, grows;
    /** From the place of the words to the hand; or how far the hand was from the middle, and how large they were. */
    private double offX, offY, far, was;

    TextHand(TimelineScreen s) {
        this.s = s;
    }

    boolean busy() {
        return held != null;
    }

    /** One of the words on the screen now, with the key that says so. */
    private record Seen(int track, int number, JsonObject key, SceneText.Laid at) {}

    private List<Seen> seen() {
        List<Seen> out = new java.util.ArrayList<>();
        if (s.scene == null || s.steps.on()) return out;
        for (int t = 0; t < Math.min(s.scene.tracks().size(), SceneKeys.tracks(s.tree.doc).size()); t++) {
            var track = s.scene.tracks().get(t);
            if (track.muted()) continue;
            for (int k = 0; k < track.keys().size(); k++) {
                if (!(track.keys().get(k) instanceof TrackKey.Text x) || s.time < x.t() || s.time >= x.t() + x.ticks()) continue;
                JsonObject key = SceneKeys.find(s.tree.doc, t, k);
                if (key != null) out.add(new Seen(t, k, key, SceneText.lay(words(key), x.look(), s.width, s.height)));
            }
        }
        return out;
    }

    private String words(JsonObject key) {
        return s.tree.text.getOrDefault(SceneClip.text(key, "text"), "");
    }

    private static boolean over(SceneText.Laid a, double x, double y) {
        return x > a.x() - ROOM && x < a.x() + a.w() + ROOM && y > a.y() - ROOM && y < a.y() + a.h() + ROOM;
    }

    private static boolean corner(SceneText.Laid a, double x, double y) {
        return Math.abs(x - a.x() - a.w() - ROOM) < GRIP && Math.abs(y - a.y() - a.h() - ROOM) < GRIP;
    }

    private Seen at(double x, double y) {
        if (x < 0) return null;
        for (Seen e : seen()) if (e.key == s.selected() && corner(e.at, x, y)) return e;
        for (Seen e : seen().reversed()) if (over(e.at, x, y)) return e;
        return null;
    }

    static double place(JsonObject key, int axis) {
        return key.has("at") ? key.getAsJsonArray("at").get(axis).getAsDouble() : 0.5;
    }

    static double size(JsonObject key) {
        return key.has("size") ? key.get("size").getAsDouble() : 2;
    }

    boolean grab(double x, double y) {
        Seen e = at(x, y);
        if (e == null) return false;
        grows = e.key == s.selected() && corner(e.at, x, y);
        if (e.key != s.selected()) s.select(e.track, e.number);
        held = e.key;
        moved = false;
        offX = place(held, 0) * s.width - x;
        offY = place(held, 1) * s.height - y;
        far = Math.max(4, Math.hypot(x - place(held, 0) * s.width, y - place(held, 1) * s.height));
        was = size(held);
        return true;
    }

    void drag(double x, double y) {
        if (held == null) return;
        double toX = place(held, 0), toY = place(held, 1), size = was;
        if (grows) size = Math.hypot(x - toX * s.width, y - toY * s.height) / far * was;
        else {
            toX = near(x + offX, s.width);
            toY = near(y + offY, s.height);
            if (!moved && Math.hypot((toX - place(held, 0)) * s.width, (toY - place(held, 1)) * s.height) < 2) return;
        }
        if (!moved) s.history.remember(s.tree);
        moved = true;
        if (grows) size(held, size);
        else put(held, toX, toY);
        s.changed();
    }

    static void size(JsonObject key, double to) {
        KeyCard.put(key, "size", Math.round(Mth.clamp(to, ScreenText.LEAST, ScreenText.MOST) * 10) / 10.0, 2);
    }

    /** The middle and the thirds hold on to it, unless Shift is down. */
    static double near(double v, int all) {
        if (!net.minecraft.client.gui.screens.Screen.hasShiftDown()) for (double l : LINES) if (Math.abs(v - l * all) < NEAR) return l;
        return Mth.clamp(v / all, 0, 1);
    }

    static void put(JsonObject key, double x, double y) {
        x = Math.round(x * 1000) / 1000.0;
        y = Math.round(y * 1000) / 1000.0;
        if (x == 0.5 && y == 0.5) {
            key.remove("at");
            return;
        }
        JsonArray at = new JsonArray();
        at.add(x);
        at.add(y);
        key.add("at", at);
    }

    void release() {
        if (moved) s.edited();
        held = null;
        moved = false;
    }

    boolean scroll(double x, double y, double by) {
        Seen e = at(x, y);
        if (e == null || e.key != s.selected()) return false;
        s.history.remember(s.tree);
        double now = size(e.key);
        size(e.key, now + Math.signum(by) * (now < 3 ? 0.2 : 0.5));
        s.changed();
        return true;
    }

    void render(GuiGraphics g, double x, double y) {
        Seen hot = held != null ? null : at(x, y);
        for (Seen e : seen()) {
            boolean mine = e.key == s.selected();
            if (!mine && (hot == null || hot.key != e.key)) continue;
            int x0 = (int) e.at.x() - ROOM, y0 = (int) e.at.y() - ROOM, x1 = (int) Math.ceil(e.at.x() + e.at.w()) + ROOM, y1 = (int) Math.ceil(e.at.y() + e.at.h()) + ROOM;
            Ui.frame(g, x0, y0, x1, y1, mine ? Ui.gold() : 0xC0FFFFFF);
            if (mine) g.fill(x1 - 3, y1 - 3, x1 + 3, y1 + 3, Ui.gold());
            if (held != e.key || grows) continue;
            lines(g, place(held, 0), place(held, 1), s.width, s.height);
        }
    }

    /** What holds on to it now. */
    static void lines(GuiGraphics g, double x, double y, int w, int h) {
        for (double l : LINES) {
            if (Math.abs(x - l) < 6e-4) g.fill((int) (l * w), 0, (int) (l * w) + 1, h, 0x90FFD479);
            if (Math.abs(y - l) < 6e-4) g.fill(0, (int) (l * h), w, (int) (l * h) + 1, 0x90FFD479);
        }
    }
}
