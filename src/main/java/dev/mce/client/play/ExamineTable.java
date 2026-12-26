package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * A table under a lamp (D157). Where a side has something, a sheet of paper comes; the player rubs charcoal over it and
 * the side with its words comes out. Finished sheets lie in the corner and can be taken back.
 */
final class ExamineTable extends ExamineLook {
    private static final ResourceLocation COAL =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/examine/charcoal.png");
    private static final ResourceLocation ROLL =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/examine/roll.png");
    private static final int COAL_SIZE = 60, ROLL_WIDE = 132, ROLL_HIGH = 92;
    /** So many strokes with a key fill a sheet. */
    private static final int BANDS = 9;


    private final ThingPicture picture = new ThingPicture();
    private final RubbingSheet[] sheets;
    /** The sheet before the player, or -1; {@code wanted} is laid down with the next picture. */
    private int now = -1, wanted = -1;
    /** The side that faced the player last; a sheet taken by hand stays until the thing is turned. */
    private int faced = -1;
    /** How far the thing has gone to the left to make room. */
    private float aside, last;
    private boolean rubbing, hidden;
    private double fromX, fromY;
    private int noise, strokes;

    ExamineTable(ExamineScreen of) {
        super(of);
        sheets = new RubbingSheet[of.details.size()];
    }

    private RubbingSheet sheet() {
        return now < 0 ? null : sheets[now];
    }

    @Override
    void tick(int seen) {
        if (noise > 0) noise--;
        if (seen != faced && !rubbing) {
            faced = seen;
            if (seen >= 0 && seen != now) wanted = seen;
        }
        for (int i = 0; i < sheets.length; i++) {
            if (sheets[i] == null || !sheets[i].tick()) continue;
            MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 0.7f);
            of.find(i);
        }
    }

    // --- the hand ---

    @Override
    boolean press(double mx, double my) {
        for (int i = sheets.length - 1; i >= 0; i--)
            if (i != now && sheets[i] != null && sheets[i].done && sheets[i].over(mx, my)) {
                wanted = i;
                return true;
            }
        if (sheet() == null || !sheet().over(mx, my)) return false;
        rubbing = true;
        fromX = mx;
        fromY = my;
        rub(mx, my);
        return true;
    }

    @Override
    boolean drag(double mx, double my, double dx, double dy) {
        if (rubbing) rub(mx, my);
        return true;
    }

    private void rub(double mx, double my) {
        RubbingSheet s = sheet();
        if (s != null && !s.coming()) {
            s.rub(fromX, fromY, mx, my);
            if (noise == 0) {
                noise = 5;
                MceSounds.play(SoundEvents.BRUSH_GENERIC, 1.25f + (strokes++ % 3) * 0.08f, 0.35f);
            }
        }
        fromX = mx;
        fromY = my;
    }

    @Override
    void release() {
        rubbing = false;
    }

    /** One stroke after the other from the upper right down to the left. */
    @Override
    boolean go() {
        RubbingSheet s = sheet();
        if (s == null || s.coming()) return false;
        double band = (s.width + s.height) / (double) BANDS, at = strokes++ % BANDS * band;
        for (double k = 6; k < band + 6; k += 13) s.rub(s.x + at + k, s.y, s.x, s.y + at + k);
        MceSounds.play(SoundEvents.BRUSH_GENERIC, 1.25f, 0.35f);
        return true;
    }

    // --- the picture ---

    private void lay(int width, int height) {
        if (wanted < 0) return;
        int w = Math.min(236, width * 37 / 100), h = Math.min(268, height - 72);
        if (sheets[wanted] == null) {
            ExamineScreen.Detail d = of.details.get(wanted);
            sheets[wanted] = new RubbingSheet(of.stack, d.side(), d.words(), w, h, 7 + wanted * 31L);
            sheets[wanted].x = width + 8;
            sheets[wanted].y = (height - 22 - h) / 2f + 10;
        }
        now = wanted;
        wanted = -1;
        rubbing = false;
        MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 0.9f, 0.8f);
    }

    private void places(int width, int height, float ticks) {
        int pile = 0;
        for (int i = 0; i < sheets.length; i++) {
            RubbingSheet s = sheets[i];
            if (s == null) continue;
            if (i == now) {
                s.toX = Math.round(width * 0.685f - s.width / 2f);
                s.toY = Math.round((height - 22 - s.height) / 2f);
            } else if (s.done) {
                s.toX = width - 74 + pile * 9;
                s.toY = height - 128 + pile * 13;
                pile++;
            } else s.toX = width + 8;
            s.move(ticks);
        }
    }

    @Override
    void render(GuiGraphics g, int mx, int my, float time) {
        int width = g.guiWidth(), height = g.guiHeight();
        float ticks = Mth.clamp(time - last, 0, 4);
        last = time;
        lay(width, height);
        places(width, height, ticks);
        aside = Mth.lerp(1 - (float) Math.pow(0.8, ticks), aside, now < 0 ? 0 : 1);
        float in = Mth.clamp(time / 10, 0, 1), flicker = 1 + 0.02f * Mth.sin(time * 0.31f) * Mth.sin(time * 0.17f);
        var lamp = new FarRoom.Light(width * 0.48, height * 0.2, width * 0.8, 1.0f, 0.87f, 0.68f).dim(in * flicker);
        var room = new FarRoom.Light(width * 0.55, height * 0.7, width * 1.3, 0.2f, 0.18f, 0.19f).dim(in);
        List<FarRoom.Light> lights = List.of(lamp, room);
        FarRoom.blocks(g, "dark_oak_planks", 0, 0, width, height, 3, lights, 2.1);
        props(g, width, in);
        FarRoom.dust(g, width, height, lamp, 0.5f);
        for (int i = 0; i < sheets.length; i++) if (i != now && sheets[i] != null) sheets[i].draw(g, lights);

        float cx = Mth.lerp(aside, width * 0.5f, width * 0.235f), cy = height * 0.48f;
        float size = Math.min(width * 0.36f, height * 0.46f) * of.zoom * (0.85f + 0.15f * in);
        picture.paint(g, of.stack, of.turned(), cx, cy, size, new Vector3f(Mth.lerp(aside, 0.1f, 0.7f), -0.75f, 0.75f));
        float lean = (cx - width * 0.5f) / width;
        picture.shadow(g, size * (lean * 0.95f - 0.05f), size * 0.24f, 1.06f, size * 0.05f, 0.86f * in);
        if (sheet() != null) {
            var over = new FarRoom.Light(width * 0.6, height * 0.2, width * 0.85, 0.9f, 0.82f, 0.68f).dim(in * flicker);
            sheet().draw(g, List.of(over, room));
        }
        picture.draw(g, in, 0.94f * in, 0.82f * in);
        glints(g, cx, cy, size, time);
        words(g, cx, width, height, in);
        charcoal(g, mx, my);
    }

    private static void props(GuiGraphics g, int width, float in) {
        RenderSystem.enableBlend();
        int x = width - 74, y = 10;
        g.setColor(0, 0, 0, 0.5f * in);
        g.blit(ROLL, x + 4, y + 5, 0, 0, ROLL_WIDE, ROLL_HIGH, ROLL_WIDE, ROLL_HIGH);
        g.setColor(0.7f * in, 0.64f * in, 0.6f * in, 1);
        g.blit(ROLL, x, y, 0, 0, ROLL_WIDE, ROLL_HIGH, ROLL_WIDE, ROLL_HIGH);
        g.setColor(1, 1, 1, 1);
    }

    /** A side that hides something glimmers a little when it comes into sight. */
    private void glints(GuiGraphics g, float cx, float cy, float size, float time) {
        for (int i = 0; i < sheets.length; i++) {
            Vector3f at = of.place(i);
            if (of.found[i] || i == now || at.z < 0.1f) continue;
            float light = Mth.clamp((at.z - 0.1f) * 2, 0, 1) * (0.5f + 0.35f * Mth.sin(time * 0.18f + i));
            int x = Math.round(cx + at.x * size * 0.5f), y = Math.round(cy - at.y * size * 0.5f);
            int far = light > 0.6f ? 4 : 3, warm = Ui.fade(0xFFFFE2A4, light);
            g.fill(x - far, y, x + far + 1, y + 1, warm);
            g.fill(x, y - far, x + 1, y + far + 1, warm);
            g.fill(x - 1, y - 1, x + 2, y + 2, warm);
            g.fill(x, y, x + 1, y + 1, Ui.fade(0xFFFFFFFF, Math.min(1, light * 1.4f)));
        }
    }

    private void words(GuiGraphics g, float cx, int width, int height, float in) {
        Font font = Minecraft.getInstance().font;
        int room = (int) Mth.lerp(aside, width * 0.6f, width * 0.42f);
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        Ui.centered(g, font, Ui.fit(font, of.getTitle().getString(), room), cx, 14, Ui.fade(Tint.EXAMINE_WORDS.now(), in));
        if (of.found.length > 1)
            Game.pips(g, Math.round(cx), 30, of.found.length - of.left(), of.found.length, 0xFFFFD98A, in);
        var rows = Ui.rows(font, of.text, room, 4);
        int y = height - 34 - rows.size() * Ui.ROW;
        for (var row : rows) {
            Ui.centered(g, font, row, cx, y, Ui.fade(Tint.EXAMINE_WORDS.now(), in));
            y += Ui.ROW;
        }
        boolean sheet = sheet() != null;
        Ui.centered(g, font, I18n.get(sheet ? "mce.examine.turn" : "mce.examine.keys"), cx, height - 16, Ui.fade(Tint.EXAMINE_CALM.now(), in));
        if (sheet && !sheet().coming())
            Ui.centered(g, font, I18n.get("mce.examine.rub"), width * 0.685f, height - 16, Ui.fade(Tint.EXAMINE_CALM.now(), in * aside));
        g.pose().popPose();
    }

    /** Over the paper the hand holds charcoal instead of an arrow. */
    private void charcoal(GuiGraphics g, int mx, int my) {
        RubbingSheet s = sheet();
        boolean over = s != null && !s.coming() && (rubbing || s.over(mx, my));
        cursor(over);
        if (!over) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        RenderSystem.enableBlend();
        int x = mx - 5, y = my - COAL_SIZE + 6, up = rubbing ? 0 : 3;
        g.setColor(0, 0, 0, rubbing ? 0.4f : 0.28f);
        g.blit(COAL, x + 2 + up, y + 3 + up, 0, 0, COAL_SIZE, COAL_SIZE, COAL_SIZE, COAL_SIZE);
        g.setColor(1, 1, 1, 1);
        g.blit(COAL, x, y - up, 0, 0, COAL_SIZE, COAL_SIZE, COAL_SIZE, COAL_SIZE);
        g.pose().popPose();
    }

    private void cursor(boolean away) {
        if (hidden == away) return;
        hidden = away;
        long window = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, away ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }

    @Override
    void close() {
        cursor(false);
        picture.close();
        for (RubbingSheet s : sheets) if (s != null) s.close();
    }
}
