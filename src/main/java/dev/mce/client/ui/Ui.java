package dev.mce.client.ui;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.MceServices;
import dev.mce.core.Look;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * The look of MCE (D23): one palette and a few shapes every screen and HUD element is made of.
 * Night blue panels, warm gold for what matters now, ivory text. Pictures are in {@link Icon}, the rest is drawn in code.
 */
public final class Ui {
    private static final ResourceLocation EDGES = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");
    public static final int HOVER = 0x22FFFFFF;
    public static final int BAD = 0x48EF5050;
    private static final int SHADOW = 0x50000000;

    private Ui() {}

    /** A colour of the look that is on now (D70). */
    public static int tone(Look.Tone t) {
        return MceServices.look().tone(t);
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

    public static int gold() {
        return tone(Look.Tone.GOLD);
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

    public static int inset() {
        return tone(Look.Tone.INSET);
    }

    public static int picked() {
        return tone(Look.Tone.PICKED);
    }

    /** The dark ground under small things, with an alpha of 0..255. */
    public static int deep(int alpha) {
        return alpha << 24 | tone(Look.Tone.PANEL_LOW) & 0xFFFFFF;
    }

    /** Takes this much of each colour away at the edges of the picture. */
    public static void edges(GuiGraphics g, float red, float green, float blue) {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ZERO,
                GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        int w = g.guiWidth(), h = g.guiHeight();
        g.setColor(red, green, blue, 1);
        g.blit(EDGES, 0, 0, -90, 0, 0, w, h, w, h);
        g.setColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** What is behind a window that hides the world. */
    public static void backdrop(GuiGraphics g, int width, int height) {
        int up = tone(Look.Tone.PANEL), low = tone(Look.Tone.PANEL_LOW);
        g.fillGradient(0, 0, width, height, mix(up, 0, 0.2f), mix(low, 0, 0.3f));
    }

    /** The colour with its alpha multiplied by 0..1. */
    public static int fade(int argb, float alpha) {
        return argb & 0xFFFFFF | (int) ((argb >>> 24) * Mth.clamp(alpha, 0f, 1f)) << 24;
    }

    /** A colour between two, both opaque. */
    public static int mix(int a, int b, float part) {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            out = out << 8 | Math.round(Mth.lerp(part, a >> shift & 0xFF, b >> shift & 0xFF));
        }
        return out;
    }

    /** An opaque colour from a story colour, which has no alpha. */
    public static int solid(int rgb) {
        return 0xFF000000 | rgb;
    }

    /** Text needs an alpha over 3, the font draws less than that as fully opaque. */
    public static int text(int argb, float alpha) {
        int c = fade(argb, alpha);
        return c >>> 24 < 4 ? argb & 0xFFFFFF | 0x04000000 : c;
    }

    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        panel(g, x0, y0, x1, y1, 1f);
    }

    /** A surface with a thin border, cut corners and a light upper edge. */
    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1, float alpha) {
        Bounds.box(g, "ui", x0, y0, x1, y1);
        int w = x1 - x0, h = y1 - y0;
        boolean large = w >= 120 && h >= 60, tiny = w < 60 || h < 24;
        if (Slices.draw(g, large ? "window" : "panel", x0, y0, x1, y1, alpha)) return;
        boolean plain = !MceServices.look().ornaments();
        if (large) for (int i = 1; i <= 3; i++) frame(g, x0 - i, y0 - i, x1 + i, y1 + i, fade(0x48000000, alpha / i));
        g.fill(x0 + 1, y1, x1 - 1, y1 + 1, fade(SHADOW, alpha));
        g.fillGradient(
                x0 + 1,
                y0 + 1,
                x1 - 1,
                y1 - 1,
                fade(tone(Look.Tone.PANEL), alpha),
                fade(tone(Look.Tone.PANEL_LOW), alpha));
        if (large && !plain) Deco.weave(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, alpha);
        if (!tiny && !plain) Deco.glow(g, x0 + 1, y0 + 1, x1 - 1, gold(), Math.min(h / 2, 36), 0.055f * alpha);
        frame(g, x0, y0, x1, y1, fade(large ? tone(Look.Tone.RIM) : line(), alpha));
        g.fill(x0 + 2, y0 + 1, x1 - 2, y0 + 2, fade(0x24FFFFFF, alpha));
        if (large) frame(g, x0 + 2, y0 + 2, x1 - 2, y1 - 2, fade(0x16FFFFFF, alpha));
        if (!tiny && !plain)
            Deco.corners(g, x0, y0, x1, y1, large ? Math.min(40, h / 3) : 10, gold(), (large ? 0.85f : 0.5f) * alpha);
    }

    /** A sunken area: lists, text fields, the empty part of a bar. */
    public static void inset(GuiGraphics g, int x0, int y0, int x1, int y1) {
        if (Slices.draw(g, "inset", x0, y0, x1, y1, 1)) return;
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, inset());
        g.fillGradient(x0 + 1, y0 + 1, x1 - 1, Math.min(y1 - 1, y0 + 5), 0x60000000, 0); // it lies deeper
        frame(g, x0, y0, x1, y1, line());
        g.fill(x0 + 2, y1, x1 - 2, y1 + 1, 0x12FFFFFF);
    }

    /** A border without its four corner pixels. */
    public static void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, color);
        g.fill(x0 + 1, y1 - 1, x1 - 1, y1, color);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
    }

    /** A dark band that melts into the world at both ends, with a coloured lower edge. */
    public static void ribbon(GuiGraphics g, int cx, int y0, int y1, int half, int color, float alpha) {
        int soft = half / 2,
                core = half - soft / 2,
                dark = fade(tone(Look.Tone.BAND), alpha),
                line = fade(color, alpha);
        g.fill(cx - core, y0, cx + core, y1, dark);
        g.fill(cx - core, y1, cx + core, y1 + 1, line);
        melt(g, cx + core, cx + core + soft, y0, y1, dark);
        melt(g, cx - core, cx - core - soft, y0, y1, dark);
        melt(g, cx + core, cx + core + soft, y1, y1 + 1, line);
        melt(g, cx - core, cx - core - soft, y1, y1 + 1, line);
    }

    /** A band that is full at the left and gone at the right. */
    static void band(GuiGraphics g, int x0, int x1, int y0, int y1, int color) {
        melt(g, x0, x1, y0, y1, color);
    }

    /** A colour at {@code from} that is gone at {@code to}, to the left or to the right. */
    private static void melt(GuiGraphics g, int from, int to, int y0, int y1, int color) {
        var out = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var at = g.pose().last().pose();
        int x0 = Math.min(from, to), x1 = Math.max(from, to), clear = color & 0xFFFFFF;
        int left = from < to ? color : clear, right = from < to ? clear : color;
        out.addVertex(at, x0, y0, 0).setColor(left);
        out.addVertex(at, x0, y1, 0).setColor(left);
        out.addVertex(at, x1, y1, 0).setColor(right);
        out.addVertex(at, x1, y0, 0).setColor(right);
        g.flush();
    }

    /** A full circle with a smooth edge. */
    public static void disc(GuiGraphics g, float cx, float cy, float r, int color) {
        ring(g, cx, cy, r / 2, r, 0, 360, color);
    }

    /**
     * A piece of a ring with smooth edges and round ends.
     *
     * @param r from the middle to the middle of the line
     * @param from degrees clockwise from up
     */
    public static void ring(GuiGraphics g, float cx, float cy, float r, float w, float from, float to, int color) {
        if (to - from < 0.01f || color >>> 24 == 0) return;
        float soft = 0.5f / Icon.dots(g); // the edge fades over one dot of the screen
        boolean open = to - from < 359.9f;
        int steps = Math.max(3, Mth.ceil((to - from) / 5)), cap = open ? 5 : 0;
        float end = w / 2 / r * Mth.RAD_TO_DEG;
        float[] angle = new float[steps + 1 + 2 * cap], thick = new float[angle.length];
        for (int i = 0; i < angle.length; i++) {
            int k = i - cap;
            float over = k < 0 ? -k / (float) cap : k > steps ? (k - steps) / (float) cap : 0;
            angle[i] = Mth.clamp(from + (to - from) * k / steps, from, to) + Math.signum(k) * over * end;
            thick[i] = w / 2 * Mth.sqrt(1 - over * over);
        }
        var out = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var at = g.pose().last().pose();
        int clear = color & 0xFFFFFF;
        for (int i = 0; i + 1 < angle.length; i++) {
            for (int part = 0; part < 3; part++) { // the inner edge, the line, the outer edge
                for (int c = 0; c < 4; c++) { // outer left, inner left, inner right, outer right
                    int side = c < 2 ? i : i + 1, edge = part + (c == 0 || c == 3 ? 1 : 0);
                    float t = thick[side],
                            d =
                                    edge == 0
                                            ? -t - soft
                                            : edge == 1
                                                    ? Math.min(0, soft - t)
                                                    : edge == 2 ? Math.max(0, t - soft) : t + soft;
                    float far = Math.max(0, r + d), a = angle[side] * Mth.DEG_TO_RAD;
                    out.addVertex(at, cx + Mth.sin(a) * far, cy - Mth.cos(a) * far, 0)
                            .setColor(edge == 0 || edge == 3 ? clear : color);
                }
            }
        }
        g.flush();
    }

    /** A line that fades out to the right, under names and titles. */
    public static void rule(GuiGraphics g, int x0, int x1, int y, int color, float alpha) {
        melt(g, x0, x1, y, y + 1, fade(color, alpha * 0.8f));
    }

    /** How much of something is done or left, 0..1. */
    public static void bar(GuiGraphics g, int x0, int x1, int y, float part, int color, float alpha) {
        g.fill(x0, y, x1, y + 2, fade(0x90000000, alpha));
        g.fill(x0, y, x0 + Math.round((x1 - x0) * Mth.clamp(part, 0f, 1f)), y + 2, fade(color, alpha));
    }

    /** The height of capital letters and digits. The font counts 9, the last 2 rows are for tails. */
    public static final int INK = 7;

    /** A box for a key: its height and where the letter starts in it. */
    public static final int CAP = 13, CAP_TEXT = (CAP - INK) / 2;

    /** How wide the letters are; the font adds an empty column after the last one. */
    public static int ink(Font font, String s) {
        return Math.max(0, font.width(s) - 1);
    }

    /** A box for a key: square for one letter, and always with the same room on both sides. */
    public static int capWidth(Font font, String label) {
        int ink = ink(font, label);
        return Math.max(ink + 8, CAP + (ink + CAP) % 2);
    }

    /** A small box with a key or a number in it, {@code y} is where the text starts; returns its width. */
    public static int chip(GuiGraphics g, Font font, String label, int x, int y, int color, float alpha) {
        int w = capWidth(font, label), y0 = y - CAP_TEXT;
        g.fill(x + 1, y0 + 1, x + w - 1, y0 + CAP - 1, fade(0x60000000, alpha));
        frame(g, x, y0, x + w, y0 + CAP, fade(color, alpha * 0.6f));
        g.drawString(font, label, x + (w - ink(font, label)) / 2, y, text(color, alpha), false);
        return w;
    }

    /** Text with its letters exactly around {@code cx}, to a dot of the screen. */
    /** Words that lie on a picture: with an edge around them, so they are read on anything. */
    public static void outlined(GuiGraphics g, Font font, String s, int x, int y, int color, int edge) {
        for (int i = 0; i < 9; i++) if (i != 4) g.drawString(font, s, x + i % 3 - 1, y + i / 3 - 1, edge, false);
        g.drawString(font, s, x, y, color, false);
    }

    public static void centered(GuiGraphics g, Font font, FormattedCharSequence s, float cx, float y, int color) {
        float x = Projection.snap(cx - (font.width(s) - 1) / 2f);
        g.drawString(font, s, x, Projection.snap(y), color, true);
    }

    public static void centered(GuiGraphics g, Font font, String s, float cx, float y, int color) {
        centered(g, font, Component.literal(s).getVisualOrderText(), cx, y, color);
    }

    /** From one line of text to the next. */
    public static final int ROW = 11;

    /** The text in at most three lines. */
    public static List<FormattedCharSequence> rows(Font font, String s, int room) {
        return rows(font, s, room, 3);
    }

    public static List<FormattedCharSequence> rows(Font font, String s, int room, int most) {
        List<FormattedCharSequence> all = font.split(Component.literal(s), room);
        return all.subList(0, Math.min(most, all.size()));
    }

    /** The text, cut with dots when it is wider than there is room. */
    public static String fit(Font font, String s, int room) {
        if (font.width(s) <= room) return s;
        return font.plainSubstrByWidth(s, Math.max(0, room - font.width("..."))).strip() + "...";
    }

    /** What a window says, red when it begins with "!", cut to the room there is. */
    public static void note(GuiGraphics g, Font font, String s, int x, int y, int room) {
        if (!s.isEmpty()) g.drawString(font, font.plainSubstrByWidth(s, room), x, y, s.startsWith("!") ? red() : muted());
    }

    /** A task mark: an empty or a filled square. */
    public static void check(GuiGraphics g, int x, int y, boolean done, int color, float alpha) {
        frame(g, x, y, x + 7, y + 7, fade(color, alpha));
        if (done) g.fill(x + 2, y + 2, x + 5, y + 5, fade(color, alpha));
    }

    /** Fast at first, then settling: for things that slide in. */
    public static float settle(float t) {
        float k = 1f - Mth.clamp(t, 0f, 1f);
        return 1f - k * k * k;
    }
}
