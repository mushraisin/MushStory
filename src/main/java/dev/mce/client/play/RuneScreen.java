package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.look.Tint;
import dev.mce.client.play.Drawn.P;
import dev.mce.client.ui.Painted;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Riddle.Rune.Shape;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** A sign drawn in one line on a stone. */
final class RuneScreen extends RiddleScreen {

    private final List<P> sign;
    private final boolean known, hint;
    private final List<P> line = new ArrayList<>();
    private boolean draws;
    /** Ticks a wrong line still glows red. */
    private int wrong;

    static RuneScreen of(JsonObject o) {
        List<P> own = new ArrayList<>();
        if (o.has("drawing")) {
            JsonArray a = o.getAsJsonArray("drawing");
            for (int i = 0; i + 1 < a.size(); i += 2)
                own.add(new P(a.get(i).getAsDouble(), a.get(i + 1).getAsDouble()));
        }
        Shape shape =
                o.has("shape") ? Shape.valueOf(o.get("shape").getAsString().toUpperCase(Locale.ROOT)) : Shape.CIRCLE;
        boolean known = own.size() < 4;
        return new RuneScreen(
                known ? Drawn.of(shape) : own,
                known,
                !o.has("hint") || o.get("hint").getAsBoolean(),
                o.has("tries") ? o.get("tries").getAsInt() : 0);
    }

    private RuneScreen(List<P> sign, boolean known, boolean hint, int tries) {
        super("rune", tries);
        this.sign = sign;
        this.known = known;
        this.hint = hint;
    }

    RuneScreen(Screen back, Consumer<JsonArray> made) {
        super("rune", back, made);
        sign = List.of();
        known = hint = false;
    }

    /** The hollow of the stone is this many pixels wide; the sign takes a part of it. */
    private static final int HOLLOW = 96, SIGN = 70, MIDDLE = 94;

    private float zoom() {
        return Painted.zoom(height);
    }

    private float size() {
        return HOLLOW * zoom();
    }

    private float middle() {
        return MIDDLE * zoom();
    }

    private P at(double x, double y) {
        double s = SIGN * zoom();
        return new P((x - width / 2.0) / s + 0.5, (y - middle()) / s + 0.5);
    }

    private boolean inside(double x, double y) {
        float h = size() / 2;
        return Math.abs(x - width / 2.0) < h && Math.abs(y - middle()) < h;
    }

    @Override
    protected JsonArray take() {
        JsonArray a = new JsonArray();
        if (line.size() < 2) return a;
        for (P p : Drawn.fit(Drawn.even(line, 48))) {
            a.add(Math.round(p.x() * 1000) / 1000.0);
            a.add(Math.round(p.y() * 1000) / 1000.0);
        }
        return a;
    }

    @Override
    protected void wipe() {
        line.clear();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        if (!plays() || !inside(x, y)) return true;
        line.clear();
        wrong = 0;
        draws = true;
        line.add(at(x, y));
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!draws) return super.mouseDragged(x, y, button, dx, dy);
        P p = at(x, y), last = line.get(line.size() - 1);
        if (!inside(x, y) || Math.hypot(p.x() - last.x(), p.y() - last.y()) < 0.012 || line.size() > 1500) return true;
        line.add(p);
        if (line.size() % 7 == 0) sound(SoundEvents.AMETHYST_BLOCK_STEP, 1.4f, 0.35f);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (!draws) return super.mouseReleased(x, y, button);
        draws = false;
        if (made != null) return true;
        if (line.size() < 4) {
            line.clear();
            return true;
        }
        if (Drawn.same(line, sign, known)) {
            solve();
            sound(SoundEvents.ENCHANTMENT_TABLE_USE, 1.2f, 1);
        } else {
            wrong = 16;
            sound(SoundEvents.FIRE_EXTINGUISH, 1.3f, 0.5f);
            miss();
        }
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (wrong > 0 && --wrong == 0) line.clear();
    }

    @Override
    protected void scene(Painted s, float partial) {
        float now = age + partial, t = won() ? Math.min(1, (over + partial) / 10) : 0;
        s.wall("deepslate_bricks", -4, Painted.TALL, 0.8f);
        s.part("ground", -s.half, 146, 0, 0, s.half * 2, 34, 128, 34);
        for (int k = -1; k <= 1; k += 2)
            s.glow(k * 113, 140, 74, 66, 0x8A3CF0, 0.3f + 0.06f * Mth.sin(now * 0.08f + k) + t * 0.4f);
        s.put("slab", -70, MIDDLE - 70, 140, 140, 6);
        s.put("crystals", -151, 86, 76, 84, 4);
        s.mirrored("crystals", 75, 86, 76, 84);
        s.dark(0, 86, 0.9f);
        for (int k = -1; k <= 1; k += 2)
            s.glow(k * 113, 132, 40, 46, 0xA060FF, 0.22f + 0.08f * Mth.sin(now * 0.08f + k) + t * 0.5f);
        if (!line.isEmpty() && wrong == 0) s.glow(0, MIDDLE, 78, 78, Tint.RUNE_LIGHT.now(), 0.13f + t * 0.5f);
        if (wrong > 0) s.glow(0, MIDDLE, 78, 78, 0xFF4030, wrong / 16f * 0.3f);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2f, 0, 0);
        pose.scale(zoom(), zoom(), 1);
        letters(g, partial);
        if (hint) { // cut into the stone, with a light that comes and goes
            Set<Long> cut = cells(sign);
            float breath = 0.16f + 0.1f * Mth.sin((age + partial) * 0.09f);
            for (long c : cut) cell(g, c + 1 + ROW, 0x2CC8D8E0);
            for (long c : cut) cell(g, c, 0xB0080B10);
            for (long c : cut) cell(g, c, Ui.fade(Tint.RUNE_LIGHT.now(), breath));
        }
        float red = wrong / 16f;
        int color = red > 0 ? Ui.fade(0xFFFF5548, red) : Tint.RUNE_LIGHT.now();
        Set<Long> drawn = cells(line), around = new LinkedHashSet<>();
        for (long c : drawn)
            for (int y = -2; y <= 2; y++)
                for (int x = -2; x <= 2; x++)
                    if (x * x + y * y < 7 && !drawn.contains(c + x + y * ROW)) around.add(c + x + y * ROW);
        for (long c : around) cell(g, c, Ui.fade(color, red > 0 ? red * 0.2f : 0.2f));
        for (long c : drawn)
            cell(g, c, red > 0 ? color : Ui.mix(Tint.RUNE_LIGHT.now(), -1, 0.25f + 0.35f * Mth.sin(c * 1.7f + (age + partial) * 0.2f)));
        if (won()) fly(g, drawn, over + partial);
        pose.popPose();
    }

    /** The letters of the enchanting table on the frame; they light up one after another. */
    private void letters(GuiGraphics g, float partial) {
        String words = "runesignmagicstone";
        float t = (age + partial) * 0.12f;
        for (int i = 0; i < 20; i++) {
            int side = i / 5, on = (i % 5 - 2) * 16;
            int x = side == 0 || side == 2 ? on : side == 1 ? 57 : -57;
            int y = MIDDLE + (side == 1 || side == 3 ? on : side == 0 ? -57 : 57);
            float lit = won() ? 1 : 0.12f + 0.4f * Math.max(0, Mth.sin(t - i * Mth.TWO_PI / 20));
            Component c = Component.literal(String.valueOf(words.charAt(i % words.length())))
                    .withStyle(s -> s.withFont(ResourceLocation.withDefaultNamespace("alt")));
            int left = x - font.width(c) / 2;
            g.drawString(font, c, left + 1, y - 3, 0x50B8C8D0, false);
            g.drawString(font, c, left, y - 4, Ui.mix(0xFF14181E, Tint.RUNE_LIGHT.now(), lit), false);
        }
    }

    private static final long ROW = 4096;

    /** The pixels of the stone a line goes over, two wide. */
    private static Set<Long> cells(List<P> line) {
        Set<Long> out = new LinkedHashSet<>();
        for (int i = 1; i < line.size(); i++) {
            P a = line.get(i - 1), b = line.get(i);
            int n = 1 + (int) (Math.hypot(b.x() - a.x(), b.y() - a.y()) * SIGN * 2);
            for (int j = 0; j <= n; j++) {
                double t = j / (double) n;
                long x = (long) Math.floor((a.x() + (b.x() - a.x()) * t) * SIGN) + 100;
                long y = (long) Math.floor((a.y() + (b.y() - a.y()) * t) * SIGN) + 100;
                for (int k = 0; k < 4; k++) out.add(x + (k & 1) + (y + (k >> 1)) * ROW);
            }
        }
        return out;
    }

    private static void cell(GuiGraphics g, long c, int color) {
        cell(g, c % ROW - 100, c / ROW - 100, color);
    }

    private static void cell(GuiGraphics g, float cx, float cy, int color) {
        int x = Math.round(cx) - SIGN / 2, y = MIDDLE + Math.round(cy) - SIGN / 2;
        if (Math.abs(x) < HOLLOW / 2) g.fill(x, y, x + 1, y + 1, color);
    }

    /** The sign comes off the stone in pieces. */
    private static void fly(GuiGraphics g, Set<Long> drawn, float t) {
        int i = 0;
        for (long c : drawn) {
            if (++i % 4 != 0) continue;
            float p = Math.max(0, t - i % 11) / 24;
            if (p <= 0 || p >= 1) continue;
            float x = c % ROW - 100 + Mth.sin(i * 2.4f) * p * 14, y = c / ROW - 100 - p * p * 34;
            cell(g, x, y, Ui.fade(0xFFD8F8FF, 1 - p));
        }
    }
}
