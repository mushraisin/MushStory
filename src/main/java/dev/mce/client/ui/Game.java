package dev.mce.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.MceServices;
import dev.mce.core.Look;
import dev.mce.core.Style;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * The look of what a player sees (D92). Windows, buttons and medals are built by the {@link Style} that is on, round
 * things are drawn dot by dot. The editor keeps {@link Ui}. Pictures and colours a look has of its own go first.
 *
 * <p>{@code gold(), text()...} are for words on a panel, {@code shine(), bright(), calm()} for words right over the world:
 * on paper they are not the same.
 */
public final class Game {
    private Game() {}

    /** The dark line around everything. */
    static int edge() {
        return MceServices.look().style().edge();
    }

    private static int tone(Look.Tone t) {
        return MceServices.look().onPanel(t);
    }

    public static int gold() {
        return tone(Look.Tone.GOLD);
    }

    public static int text() {
        return tone(Look.Tone.TEXT);
    }

    public static int soft() {
        return tone(Look.Tone.SOFT);
    }

    public static int muted() {
        return tone(Look.Tone.MUTED);
    }

    public static int off() {
        return tone(Look.Tone.OFF);
    }

    public static int green() {
        return tone(Look.Tone.GREEN);
    }

    public static int red() {
        return tone(Look.Tone.RED);
    }

    public static int blue() {
        return tone(Look.Tone.BLUE);
    }

    public static int line() {
        return tone(Look.Tone.LINE);
    }

    public static int picked() {
        return tone(Look.Tone.PICKED);
    }

    /** What matters now, over the world. */
    public static int shine() {
        return MceServices.look().overWorld(Look.Tone.GOLD);
    }

    /** Words over the world. */
    public static int bright() {
        return MceServices.look().overWorld(Look.Tone.TEXT);
    }

    /** Less important words over the world. */
    public static int calm() {
        return MceServices.look().overWorld(Look.Tone.SOFT);
    }

    public static int good() {
        return MceServices.look().overWorld(Look.Tone.GREEN);
    }

    public static int bad() {
        return MceServices.look().overWorld(Look.Tone.RED);
    }

    // --- words on a panel ---

    public static void words(GuiGraphics g, Font font, String s, int x, int y, int color) {
        g.drawString(font, s, x, y, color, MceServices.look().style().shadow());
    }

    public static void words(GuiGraphics g, Font font, Component s, int x, int y, int color) {
        words(g, font, s.getVisualOrderText(), x, y, color);
    }

    public static void words(GuiGraphics g, Font font, FormattedCharSequence s, int x, int y, int color) {
        g.drawString(font, s, x, y, color, MceServices.look().style().shadow());
    }

    public static void centered(GuiGraphics g, Font font, FormattedCharSequence s, float cx, float y, int color) {
        g.drawString(
                font,
                s,
                Projection.snap(cx - (font.width(s) - 1) / 2f),
                Projection.snap(y),
                color,
                MceServices.look().style().shadow());
    }

    public static void centered(GuiGraphics g, Font font, String s, float cx, float y, int color) {
        centered(g, font, Component.literal(s).getVisualOrderText(), cx, y, color);
    }

    /** Not more than {@code most} rows; what does not fit ends in dots. */
    public static List<FormattedCharSequence> rows(Font font, String s, int room, int most) {
        var all = font.getSplitter().splitLines(s, room, net.minecraft.network.chat.Style.EMPTY);
        List<FormattedCharSequence> out = new ArrayList<>();
        for (int i = 0; i < Math.min(most, all.size()); i++) {
            String row = all.get(i).getString().stripTrailing();
            if (i == most - 1 && all.size() > most)
                row = font.plainSubstrByWidth(row, room - font.width("...")).stripTrailing() + "...";
            out.add(Component.literal(row).getVisualOrderText());
        }
        return out;
    }

    // --- parts ---

    /** A part of the style that is on; false when it has none of this name. */
    public static boolean part(GuiGraphics g, String name, int x0, int y0, int x1, int y1, float alpha) {
        Bounds.box(g, name, x0, y0, x1, y1);
        int crest = MceServices.look().style().crest();
        if (crest > 0 && x1 - x0 >= CRESTED && (name.equals("window") || name.equals("book")))
            Bounds.box(g, Bounds.CREST, x1 - crest, y0 - 18, x1 - crest + 28, y0);
        return Layers.draw(g, MceServices.look().style(), name, x0, y0, x1, y1, alpha);
    }

    private static final int CRESTED = 200;

    /** Where words above a large window end: before what sits on it. */
    public static int endAbove(int left, int right) {
        int crest = right - left >= CRESTED ? MceServices.look().style().crest() : 0;
        return right - Math.max(4, crest + 4);
    }

    /** How far under the upper edge of the screen a panel as wide as this stands: what sits on it is seen too. */
    public static int under(int wide, int usual) {
        return wide >= CRESTED && MceServices.look().style().crest() > 0 ? Math.max(20, usual) : usual;
    }

    /** One of the pictures of {@code gui/sprites/game}. */
    public static void sprite(GuiGraphics g, String name, int x, int y, int w, int h, float alpha) {
        if (w <= 0 || h <= 0) return;
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.blitSprite(Layers.sprite(name), x, y, w, h);
        g.setColor(1, 1, 1, 1);
    }

    // --- windows ---

    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        panel(g, x0, y0, x1, y1, 1, false);
    }

    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1, float alpha) {
        panel(g, x0, y0, x1, y1, alpha, false);
    }

    /** A rich frame for windows, a thin one for what lies over the world. */
    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1, float alpha, boolean lit) {
        boolean large = x1 - x0 >= 120 && y1 - y0 >= 60;
        panel(g, large ? "window" : "panel", x0, y0, x1, y1, alpha, lit);
    }

    /** A thin frame of any size. */
    public static void slip(GuiGraphics g, int x0, int y0, int x1, int y1, float alpha) {
        panel(g, "panel", x0, y0, x1, y1, alpha, false);
    }

    private static void panel(GuiGraphics g, String as, int x0, int y0, int x1, int y1, float alpha, boolean lit) {
        if (Slices.draw(g, as, x0, y0, x1, y1, alpha)) {
            if (lit) Ui.frame(g, x0, y0, x1, y1, Ui.fade(gold(), alpha));
            return;
        }
        boolean plain = !MceServices.look().ornaments();
        if (!plain && part(g, lit && as.equals("panel") ? "panel_lit" : as, x0, y0, x1, y1, alpha)) return;
        g.fillGradient(
                x0 + 1,
                y0 + 1,
                x1 - 1,
                y1 - 1,
                Ui.fade(tone(Look.Tone.PANEL), alpha),
                Ui.fade(tone(Look.Tone.PANEL_LOW), alpha));
        Ui.frame(g, x0, y0, x1, y1, Ui.fade(edge(), alpha));
        Ui.frame(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, Ui.fade(lit ? gold() : line(), alpha));
    }

    /** For the words about a thing: two colours of the ground, two of its edge. Their letters are light, so it is dark. */
    public static int[] tip() {
        int top = tone(Look.Tone.PANEL), low = tone(Look.Tone.PANEL_LOW);
        boolean dark = (top >> 16 & 255) + (top >> 8 & 255) + (top & 255) < 230;
        int ground = 0xF6000000 | (dark ? top : edge()) & 0xFFFFFF, under = 0xF6000000 | (dark ? low : edge()) & 0xFFFFFF;
        return new int[] {ground, under, 0xFF000000 | gold() & 0xFFFFFF, 0xFF000000 | line() & 0xFFFFFF};
    }

    /** A sunken place. */
    public static void inset(GuiGraphics g, int x0, int y0, int x1, int y1) {
        if (Slices.draw(g, "inset", x0, y0, x1, y1, 1) || part(g, "inset", x0, y0, x1, y1, 1)) return;
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, tone(Look.Tone.INSET));
        Ui.frame(g, x0, y0, x1, y1, line());
    }

    /** A name on a plate, {@code x, y} is its upper left corner; returns its width. */
    public static int plate(GuiGraphics g, Font font, String name, int x, int y, int color, float alpha) {
        int w = Ui.ink(font, name) + 22;
        part(g, "plate", x, y, x + w, y + PLATE, alpha);
        // light enough for a dark plate, whatever colour the one who speaks has
        int light = Ui.mix(color, bright(), 0.5f);
        for (int i = 0; i < 4 && (light >> 8 & 255) < 190; i++) light = Ui.mix(light, bright(), 0.4f);
        g.drawString(font, name, x + 11, y + 4, Ui.text(0xFF000000 | light, alpha));
        return w;
    }

    /** How high a plate is. */
    public static final int PLATE = 15;

    /** A sunken frame with a face in it, {@code x, y} is where the face begins. */
    public static void portrait(GuiGraphics g, int x, int y, int size, float alpha) {
        if (!part(g, "inset", x - 2, y - 2, x + size + 2, y + size + 2, alpha))
            Ui.frame(g, x - 1, y - 1, x + size + 1, y + size + 1, Ui.fade(line(), alpha));
    }

    /** A round frame for a thing of the game (16 x 16) around the middle dot {@code x, y}. */
    public static void medal(GuiGraphics g, int x, int y, float alpha) {
        part(g, "medal", x - 14, y - 14, x + 15, y + 15, alpha);
    }

    /** A dark band of cloth with cut ends, a line of the colour above and below. */
    public static void ribbon(GuiGraphics g, int cx, int y0, int y1, int half, int color, float alpha) {
        Bounds.box(g, "ribbon", cx - half - 10, y0, cx + half + 10, y1);
        Style s = MceServices.look().style();
        if (MceServices.look().ornaments()
                && Layers.draw(g, s, "ribbon", cx - half - 10, y0, cx + half + 10, y1, alpha)) return;
        int dark = Ui.fade(MceServices.look().overWorld(Look.Tone.BAND), alpha), line = Ui.fade(color, alpha);
        int edge = Ui.fade(s.edge(), alpha);
        for (int y = y0; y < y1; y++) {
            int from = Math.min(y - y0, y1 - 1 - y), w = half + 10 - Math.min(from, NOTCH);
            boolean end = from == 0, thread = from == 2;
            g.fill(cx - w, y, cx + w, y + 1, end ? edge : dark);
            if (thread) g.fill(cx - w + 4, y, cx + w - 4, y + 1, line);
            if (end) continue;
            g.fill(cx - w, y, cx - w + 1, y + 1, edge);
            g.fill(cx + w - 1, y, cx + w, y + 1, edge);
        }
    }

    private static final int NOTCH = 6;

    /** A line under names that ends in single dots; {@code x1} may lie to the left. */
    public static void rule(GuiGraphics g, int x0, int x1, int y, int color, float alpha) {
        int way = x1 < x0 ? -1 : 1, all = Math.abs(x1 - x0), c = Ui.fade(color, alpha);
        int at = Math.max(0, all - 22);
        piece(g, x0, way, 0, at, y, c);
        for (int i = 0, w = 6; at + w + 2 <= all && w > 0; i++, w -= 2 - i % 2) {
            at += 2;
            piece(g, x0, way, at, at + w, y, c);
            at += w;
        }
    }

    private static void piece(GuiGraphics g, int x0, int way, int from, int to, int y, int c) {
        if (to > from)
            g.fill(Math.min(x0 + way * from, x0 + way * to), y, Math.max(x0 + way * from, x0 + way * to), y + 1, c);
    }

    /** A small square on its corner, {@code x, y} is its middle dot. */
    public static void diamond(GuiGraphics g, int x, int y, int r, int color, float alpha) {
        for (int i = -r - 1; i <= r + 1; i++) {
            int w = r + 1 - Math.abs(i);
            g.fill(x - w, y + i, x + w + 1, y + i + 1, Ui.fade(edge(), alpha));
        }
        for (int i = -r; i <= r; i++) {
            int w = r - Math.abs(i),
                    c = i < 0 ? Ui.mix(color, 0xFFFFFF, 0.35f) : i == 0 ? color : Ui.mix(color, 0, 0.3f);
            g.fill(x - w, y + i, x + w + 1, y + i + 1, Ui.fade(c, alpha));
        }
    }

    /** A line on both sides of a diamond. */
    public static void divide(GuiGraphics g, int cx, int y, int half, int color, float alpha) {
        rule(g, cx + 5, cx + half, y, color, alpha);
        rule(g, cx - 4, cx - half, y, color, alpha);
        diamond(g, cx, y, 2, color, alpha);
    }

    /** Words in the middle with a diamond and a line at both sides. */
    public static void heading(GuiGraphics g, Font font, String s, int cx, int y, int half, int color) {
        s = Ui.fit(font, s, half * 2);
        Ui.centered(g, font, s, cx + 0.5f, y, color);
        int in = (font.width(s) + 1) / 2 + 8, mid = y + Ui.INK / 2;
        if (half - in < 10) return;
        for (int way = -1; way <= 1; way += 2) {
            diamond(g, cx + way * in, mid, 1, color, 1);
            rule(g, cx + way * (in + 4) + (way < 0 ? 1 : 0), cx + way * half, mid, color, 0.7f);
        }
    }

    // --- small parts ---

    /** How much is done or left, 0..1: two dots high in a dark frame around {@code y}. */
    public static void bar(GuiGraphics g, int x0, int x1, int y, float part, int color, float alpha) {
        bar(g, x0, y - 1, x1, y + 3, part, color, alpha);
    }

    /** A bar of any height with light above and shadow below, like the one of the experience. */
    public static void bar(GuiGraphics g, int x0, int y0, int x1, int y1, float part, int color, float alpha) {
        g.fill(x0, y0, x1, y1, Ui.fade(edge(), alpha));
        int in = x0 + 1 + Math.round((x1 - x0 - 2) * Mth.clamp(part, 0f, 1f)), mid = (y0 + y1 + 1) / 2;
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, Ui.fade(0xFF3A302A, alpha));
        if (in <= x0 + 1) return;
        g.fill(x0 + 1, y0 + 1, in, mid, Ui.fade(Ui.mix(color, 0xFFFFFF, 0.15f), alpha));
        g.fill(x0 + 1, mid, in, y1 - 1, Ui.fade(Ui.mix(color, 0, 0.3f), alpha));
        if (y1 - y0 > 5) g.fill(x0 + 1, y0 + 1, in, y0 + 2, Ui.fade(Ui.mix(color, 0xFFFFFF, 0.5f), alpha));
    }

    /** What fills the bar of a style: five dots high, light above and dark below. */
    public static void liquid(GuiGraphics g, int x0, int x1, int y, int color, float alpha) {
        if (x1 <= x0) return;
        for (int i = 0; i < LIQUID; i++) {
            int c = i < 2 ? Ui.mix(color, 0xFFFFFF, 0.5f - 0.35f * i) : Ui.mix(color, 0x300018, (i - 2) * 0.32f);
            g.fill(x0, y + i, x1, y + i + 1, Ui.fade(0xFF000000 | c, alpha));
        }
    }

    /** How high {@link #liquid} is. */
    public static final int LIQUID = 5;

    /** How many are left, as small stones around the middle {@code cx}. */
    public static void pips(GuiGraphics g, int cx, int y, int left, int of, int color, float alpha) {
        int x = cx - (of - 1) * PIP / 2;
        for (int i = 0; i < of; i++, x += PIP) diamond(g, x, y, 3, i < left ? color : 0xFF3A3038, alpha);
    }

    /** From one stone to the next. */
    public static final int PIP = 11;

    private static final ResourceLocation FULL = ResourceLocation.withDefaultNamespace("hud/heart/full"),
            EMPTY = ResourceLocation.withDefaultNamespace("hud/heart/container");

    /** The hearts of the game; {@code way} is -1 when they go to the left from {@code x}. */
    public static void hearts(GuiGraphics g, int x, int y, int left, int of, int way) {
        for (int i = 0; i < of; i++) {
            int at = way > 0 ? x + i * 10 : x - 9 - i * 10;
            g.blitSprite(EMPTY, at, y, 9, 9);
            if (i < left) g.blitSprite(FULL, at, y, 9, 9);
        }
    }

    /** The cap of a key, {@code y} is where words beside it start; returns its width. */
    public static int chip(GuiGraphics g, Font font, String label, int x, int y, float alpha) {
        int w = Ui.capWidth(font, label);
        cap(g, font, label, x, y - Ui.CAP_TEXT, w, false, alpha);
        return w;
    }

    /** A key with its letter; one that is held lies lower. */
    static void cap(GuiGraphics g, Font font, String label, int x, int y, int w, boolean down, float alpha) {
        Bounds.box(g, "key", x, y + (down ? 1 : 0), x + w, y + Layers.KEY_HIGH);
        Layers.key(g, down, x, y, w, alpha);
        int at = x + (w - Ui.ink(font, label)) / 2;
        g.drawString(
                font,
                label,
                at,
                y + (down ? 4 : 3),
                Ui.text(MceServices.look().style().letter(), alpha),
                false);
    }
}
