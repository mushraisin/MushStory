package dev.mce.client.dialogue;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Gesture;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** Shows which answers the head can give (D123): heads that do it, one head as in a mirror, or a spark. */
final class HeadSigns {
    private static final ResourceLocation GLOW =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/far/glow.png");
    private static final int HEAD = 27, BIG = 44, ROOM = 74;

    private final HeadAnswer answer;
    private final ClientDialogue client;
    private final Deque<float[]> trail = new ArrayDeque<>();
    private final float[] lit = new float[8];
    private double last;

    HeadSigns(HeadAnswer answer, ClientDialogue client) {
        this.answer = answer;
        this.client = client;
    }

    /** @param floor under this nothing is drawn */
    void render(GuiGraphics g, float partial, int floor) {
        if (answer.choice == null || Minecraft.getInstance().screen instanceof DialogueScreen) {
            trail.clear();
            return;
        }
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < answer.choice.options().size(); i++) if (answer.by(i) != null) all.add(i);
        float alpha = answer.picked >= 0
                ? Mth.clamp((answer.flash - partial) / 6, 0, 1)
                : Ui.settle((answer.age + partial) / 8);
        double now = net.minecraft.Util.getMillis() / 50.0;
        float step = (float) Math.min(1, (now - last) * 0.35);
        last = now;
        for (int i : all)
            lit[i] += ((answer.part(i, partial) > 0.3f && !silent(i) || i == answer.picked ? 1 : 0) - lit[i]) * step;
        Font font = Minecraft.getInstance().font;
        int cx = g.guiWidth() / 2, top;
        switch (answer.choice.signs()) {
            case "mirror" -> top = mirror(g, font, all, cx, floor, partial, alpha);
            case "spark" -> top = spark(g, font, all, cx, g.guiHeight() / 2, partial, alpha);
            default -> top = heads(g, font, all, cx, floor, partial, alpha);
        }
        question(g, font, cx, top, alpha);
        Component hint = Component.translatable(
                "mce.gesture.hint", Keys.label(slot(all.getFirst())), Keys.label(slot(all.getLast())));
        if (all.size() == answer.choice.options().size()) // else the window under it says it
        g.drawString(font, hint, cx - font.width(hint) / 2, floor + 3, Ui.text(Game.bright(), alpha * 0.6f));
    }

    private static net.minecraft.client.KeyMapping slot(int i) {
        return Minecraft.getInstance().options.keyHotbarSlots[i];
    }

    private boolean silent(int i) {
        return answer.by(i) == Gesture.SILENT;
    }

    private static void glow(GuiGraphics g, int cx, int cy, int rx, int ry, int rgb, float alpha) {
        if (alpha < 0.01f) return;
        RenderSystem.enableBlend();
        g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha);
        g.blit(GLOW, cx - rx, cy - ry, 2 * rx, 2 * ry, 0, 0, 128, 128, 128, 128);
        g.setColor(1, 1, 1, 1);
    }

    /** What was asked, over the signs. */
    private void question(GuiGraphics g, Font font, int cx, int bottom, float alpha) {
        if (answer.question.isEmpty()) return;
        String said = answer.asks.isEmpty() ? answer.question : answer.asks + ": " + answer.question;
        List<FormattedCharSequence> rows = Game.rows(font, said, 300, 2);
        int y = bottom - rows.size() * 11;
        int wide = rows.stream().mapToInt(font::width).max().orElse(0) / 2 + 90;
        glow(g, cx, y + rows.size() * 11 / 2 - 1, wide, 26, Tint.SIGNS_DARK.now(), 0.85f * alpha);
        for (FormattedCharSequence row : rows) {
            Game.centered(g, font, row, cx, y, Ui.text(Game.bright(), alpha));
            y += 11;
        }
    }

    // --- heads that show it ---

    private int heads(GuiGraphics g, Font font, List<Integer> all, int cx, int floor, float partial, float alpha) {
        int most = all.stream().mapToInt(i -> font.width(words(i))).max().orElse(0);
        int room = Mth.clamp(most + 14, ROOM, Math.min(120, (g.guiWidth() - 20) / all.size()));
        List<List<FormattedCharSequence>> words = new ArrayList<>();
        int rows = 1;
        for (int i : all) {
            words.add(Game.rows(font, words(i), room - 8, 2));
            rows = Math.max(rows, words.getLast().size());
        }
        int text = floor - rows * 10 - 1, line = text - 6, y = line - 6 - HEAD / 2;
        for (int k = 0; k < all.size(); k++) {
            int x = Math.round(cx + (k - (all.size() - 1) / 2f) * room);
            glow(g, x, y + 10, room / 2 + 26, 52, Tint.SIGNS_DARK.now(), 0.95f * alpha);
        }
        for (int k = 0; k < all.size(); k++) {
            int i = all.get(k), x = Math.round(cx + (k - (all.size() - 1) / 2f) * room);
            boolean can = answer.choice.options().get(i).enabled();
            float on = lit[i], part = answer.part(i, partial);
            glow(g, x, y, 36, 36, Tint.SIGNS_WARM.now(), (0.5f * on + (i == answer.picked ? 0.3f : 0)) * alpha);
            float[] own = answer.turned(), show = show(answer.by(i), k * 9);
            float yaw = Mth.lerp(on, show[0], Mth.clamp(own[0], -100, 100)), pitch = Mth.lerp(on, show[1], own[1]);
            HeadPicture.draw(g, x, y, HEAD, yaw, pitch, can ? 0.62f + 0.38f * on : 0.2f, alpha);
            line(g, x, line, 26, part, on, alpha);
            int color = can ? Ui.mix(Game.calm(), Tint.SIGNS_LIT.now(), on) : Game.off();
            int ty = text;
            for (FormattedCharSequence row : words.get(k)) {
                Game.centered(g, font, row, x, ty, Ui.text(color, alpha));
                ty += 10;
            }
        }
        return y - HEAD / 2 - 9;
    }

    private void line(GuiGraphics g, int x, int y, int half, float part, float on, float alpha) {
        g.fill(x - half, y, x + half + 1, y + 1, Ui.fade(0xFF34466C, 0.8f * alpha));
        int to = Math.round(part * (2 * half + 1));
        g.fill(x - half, y, x - half + to, y + 1, Ui.fade(Ui.mix(Game.calm(), Tint.SIGNS_LIT.now(), on), alpha));
    }

    /** How a gesture looks when somebody shows it: yaw and pitch at this moment. */
    private static float[] show(Gesture by, int later) {
        double t = (net.minecraft.Util.getMillis() / 50.0 + later) % 52;
        float swing = t < 24 ? Mth.sin((float) t / 24 * Mth.TWO_PI * 2) * Mth.sin((float) t / 24 * Mth.PI) : 0;
        return switch (by) {
            case NOD -> new float[] {0, 4 + 22 * swing};
            case SHAKE -> new float[] {34 * swing, 3};
            case AWAY -> new float[] {105 * Ui.settle((float) t / 14) * (1 - Ui.settle((float) (t - 38) / 14)), 3};
            case SILENT -> new float[] {0, 6};
        };
    }

    private String words(int i) {
        return client.locale().text(answer.choice.options().get(i).textKey());
    }

    // --- one head, as in a mirror ---

    private int mirror(GuiGraphics g, Font font, List<Integer> all, int cx, int floor, float partial, float alpha) {
        int y = floor - 46 - BIG / 2;
        float most = 0;
        for (int i : all) most = Math.max(most, lit[i]);
        glow(g, cx, y + 8, 190, 86, Tint.SIGNS_DARK.now(), 0.95f * alpha);
        glow(g, cx, y, 54, 54, Tint.SIGNS_WARM.now(), (0.16f + 0.4f * most) * alpha);
        float[] own = answer.turned();
        HeadPicture.draw(g, cx, y, BIG, Mth.clamp(own[0], -110, 110), own[1], 0.82f + 0.18f * most, alpha);
        for (int i : all) {
            String s = Ui.fit(font, words(i), 110);
            float on = lit[i], part = answer.part(i, partial);
            int color = Ui.text(Ui.mix(Game.calm(), Tint.SIGNS_LIT.now(), on), alpha), half = BIG / 2 + 12;
            switch (answer.by(i)) {
                case NOD -> {
                    arrow(g, cx, y - half + 3, 0, -1, color);
                    arrow(g, cx, y + half - 3, 0, 1, color);
                    Game.centered(g, font, s, cx, y + half + 2, color);
                    line(g, cx, y + half + 12, 20, part, on, alpha);
                }
                case SHAKE -> {
                    arrow(g, cx - half - 2, y, -1, 0, color);
                    arrow(g, cx + half + 2, y, 1, 0, color);
                    Game.words(g, font, s, cx + half + 12, y - 4, color);
                    line(g, cx + half + 32, y + 7, 20, part, on, alpha);
                }
                case AWAY -> {
                    int w = Ui.ink(font, s);
                    Game.words(g, font, s, cx - half - 12 - w, y - 4, color);
                    line(g, cx - half - 32, y + 7, 20, part, on, alpha);
                }
                case SILENT -> {
                    int foot = floor - 9;
                    Game.centered(g, font, s, cx, foot, color);
                    line(g, cx, foot - 4, 34, part, on, alpha);
                }
            }
        }
        return y - BIG / 2 - 20;
    }

    private static void arrow(GuiGraphics g, int x, int y, int dx, int dy, int color) {
        for (int i = 0; i < 4; i++)
            for (int s = -1; s <= 1; s += i == 0 ? 2 : 2) {
                int px = x + (dx != 0 ? -dx * i : s * i), py = y + (dy != 0 ? -dy * i : s * i);
                g.fill(px, py, px + 1, py + 1, color);
            }
    }

    // --- a spark that goes with the look ---

    private int spark(GuiGraphics g, Font font, List<Integer> all, int cx, int cy, float partial, float alpha) {
        glow(g, cx, cy, 190, 100, Tint.SIGNS_DARK.now(), 0.85f * alpha);
        float[] own = answer.turned();
        float x = Mth.clamp(own[0] * 1.1f, -62, 62), y = Mth.clamp(own[1] * 1.6f, -30, 30);
        trail.addLast(new float[] {x, y});
        while (trail.size() > 70) trail.removeFirst();
        int n = 0;
        for (float[] p : trail) {
            int c = Ui.fade(0xFF000000 | Tint.SIGNS_WARM.now(), alpha * 0.5f * n++ / trail.size());
            int px = cx + Math.round(p[0]), py = cy + Math.round(p[1]);
            g.fill(px, py, px + 1, py + 1, c);
        }
        int sx = cx + Math.round(x), sy = cy + Math.round(y);
        glow(g, sx, sy, 15, 15, Tint.SIGNS_WARM.now(), alpha);
        g.fill(sx - 1, sy - 1, sx + 2, sy + 2, Ui.fade(0xFFFFF4D6, alpha));
        for (int i : all) {
            String s = Ui.fit(font, words(i), 110);
            float on = lit[i], part = answer.part(i, partial);
            int color = Ui.text(Ui.mix(Game.calm(), Tint.SIGNS_LIT.now(), on), alpha);
            switch (answer.by(i)) {
                case NOD -> {
                    Game.centered(g, font, s, cx, cy - 49, color);
                    line(g, cx, cy - 38, 20, part, on, alpha);
                    line(g, cx, cy + 38, 20, part, on, alpha);
                }
                case SHAKE -> {
                    Game.words(g, font, s, cx + 48, cy - 9, color);
                    g.fill(cx + 43, cy - 10, cx + 44, cy + 11, Ui.fade(0xFF34466C, 0.8f * alpha));
                    g.fill(cx - 43, cy - 10, cx - 42, cy + 11, Ui.fade(0xFF34466C, 0.8f * alpha));
                    int up = Math.round(21 * part);
                    g.fill(cx + 43, cy + 11 - up, cx + 44, cy + 11, color);
                    g.fill(cx - 43, cy + 11 - up, cx - 42, cy + 11, color);
                }
                case AWAY -> {
                    int w = Ui.ink(font, s);
                    Game.words(g, font, s, cx - 50 - w, cy - 4, color);
                    line(g, cx - 70, cy + 7, 20, part, on, alpha);
                }
                case SILENT -> {
                    Game.centered(g, font, s, cx, cy + 46, color);
                    line(g, cx, cy + 57, 34, part, on, alpha);
                }
            }
        }
        return cy - 62;
    }
}
