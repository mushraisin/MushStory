package dev.mce.client.play;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.MceSounds;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** An abacus on a chart in a ship's cabin (D158): so many beads up on a wire, such is the digit. */
final class CodeBeads extends CodeLook {
    // the same as in tools/code_ship.py
    private static final int CX = 480, TOP = 128, STEP = 44, RAIL = 29, BEAD = 13, ROOM = 147, ALL = 9, FREE = ROOM - ALL * BEAD + 1;
    private static final int SLATE = 348, SLATE_W = 304, SLATE_H = 72;

    private static final ResourceLocation WATER =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/code/water.png");

    private final int n;
    private final int[] digits;
    /** Where each bead is: 0 below, 1 above. */
    private final float[][] at;

    private final int[] dots;
    private Painted chalk;
    private boolean drawn;
    private int next, wiped, shakes, wins;
    private boolean keys;

    CodeBeads(CodeScreen of) {
        super(of);
        n = Math.clamp(of.lock.length(), 1, 6);
        digits = new int[n];
        at = new float[n][ALL];
        dots = new int[SLATE_W * SLATE_H];
    }

    @Override
    String hint() {
        return "mce.code.abacus";
    }

    private int ox() {
        return of.wide() / 2 - CX;
    }

    private int oy() {
        return -Math.clamp(Math.round((CodeScreen.HIGH - of.high()) * 0.5f), 0, 122);
    }

    private int left() {
        return CX - n * STEP / 2;
    }

    // --- the hand ---

    private int wireAt(double x, double y) {
        if (y < TOP + RAIL || y >= TOP + RAIL + ROOM || x < left()) return -1;
        int i = (int) ((x - left()) / STEP);
        return i < n ? i : -1;
    }

    private static boolean onSlate(double x, double y) {
        return Math.abs(x - CX) < SLATE_W / 2.0 && y >= SLATE && y < SLATE + SLATE_H;
    }

    @Override
    void press(double mx, double my) {
        double x = mx - ox(), y = my - oy();
        int i = wireAt(x, y);
        keys = false;
        if (i >= 0) {
            double deep = y - TOP - RAIL;
            if (deep < digits[i] * BEAD) set(i, (int) (deep / BEAD)); // this one and those under it go down
            else if (deep >= digits[i] * BEAD + FREE) set(i, (int) ((deep - FREE) / BEAD) + 1);
        } else if (onSlate(x, y)) of.enter();
    }

    @Override
    void scroll(double mx, double my, int by) {
        int i = wireAt(mx - ox(), my - oy());
        if (i >= 0) set(i, digits[i] + by);
    }

    private void set(int i, int digit) {
        int to = Math.clamp(digit, 0, ALL);
        if (to == digits[i]) return;
        digits[i] = to;
        drawn = false;
        MceSounds.play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.5f + to * 0.04f, 0.4f);
        MceSounds.play(SoundEvents.AMETHYST_BLOCK_STEP, 1.2f + to * 0.05f, 0.25f);
    }

    @Override
    void type(char sign) {
        if (sign < '0' || sign > '9') return;
        keys = true;
        set(next, sign - '0');
        next = (next + 1) % n;
    }

    @Override
    void erase() {
        keys = true;
        next = Math.floorMod(next - 1, n);
        set(next, 0);
    }

    @Override
    void step(int dx, int dy) {
        if (dx != 0) next = Math.floorMod(next + (keys ? dx : 0), n);
        keys = true;
        set(next, digits[next] + dy);
    }

    @Override
    String answer() {
        StringBuilder out = new StringBuilder();
        for (int d : digits) out.append(d);
        return out.toString();
    }

    @Override
    void result(boolean right) {
        next = 0;
        if (right) {
            wins = 1;
            MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1);
            MceSounds.play(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f, 0.5f);
        } else {
            wiped = 24;
            shakes = 9;
            MceSounds.play(SoundEvents.WOOD_HIT, 0.8f, 0.8f);
            MceSounds.play(SoundEvents.SAND_HIT, 1.2f, 0.7f);
        }
    }

    @Override
    void tick() {
        if (shakes > 0) shakes--;
        if (wins > 0) wins++;
        if (wiped > 0) {
            wiped--;
            drawn = false;
        }
    }

    // --- the picture ---

    @Override
    void render(GuiGraphics g, double mx, double my, float time, float ticks) {
        int ox = ox(), oy = oy(), dx = shakes > 0 ? Math.round(Mth.sin(time * 2.6f) * shakes * 0.3f) : 0;
        g.fill(0, 0, of.wide(), of.high(), 0xFF060A10);
        layer(g, "cabin", ox, oy, CodeScreen.WIDE, CodeScreen.HIGH);
        layer(g, "frame_" + n, ox + CX - 190 + dx, oy + TOP - 30, 380, 276);
        int over = of.busy() ? -1 : keys ? next : wireAt(mx - ox, my - oy);
        for (int i = 0; i < n; i++) wire(g, i, ox + left() + dx, oy + TOP + RAIL, i == over, ticks);
        slate(g, ox + CX - SLATE_W / 2, oy + SLATE, !of.busy() && onSlate(mx - ox, my - oy));
        water(g, time);
    }

    private void wire(GuiGraphics g, int i, int x, int y, boolean over, float ticks) {
        int w = n * STEP;
        for (int b = 0; b < ALL; b++) {
            float to = b < digits[i] ? 1 : 0, was = at[i][b];
            // those that push go first, so they run after each other
            int turn = to > was ? b : ALL - b;
            float now = was + Math.clamp(to - was, -ticks * (0.42f - turn * 0.02f), ticks * (0.42f - turn * 0.02f));
            at[i][b] = now;
            boolean up = now > 0.5f; // each picture has the light of its place
            int place = b * BEAD + (up ? 0 : FREE), at = b * BEAD + Math.round((1 - now) * FREE);
            piece(g, "beads_" + n + (up ? "_up" : "_down"), x + i * STEP, y + at, i * STEP, place, STEP, BEAD, w, ROOM);
        }
        if (over) FarLook.glow(g, x + i * STEP + STEP / 2, y + digits[i] * BEAD + FREE / 2, 34, 0xFFFFE2B0, 0.20f);
    }

    private void slate(GuiGraphics g, int x, int y, boolean over) {
        if (chalk == null) chalk = new Painted(SLATE_W, SLATE_H);
        if (!drawn) {
            drawn = true;
            Arrays.fill(dots, 0);
            float light = wiped > 0 ? 0.25f + 0.65f * Math.abs(wiped - 12) / 12f : 0.92f;
            int color = wiped > 12 ? 0xF09A88 : 0xF2F0E2;
            for (int i = 0; i < n; i++) {
                int at = SLATE_W / 2 - n * STEP / 2 + i * STEP + (STEP - Chalk.WIDE) / 2;
                Chalk.digit(dots, SLATE_W, at, (SLATE_H - Chalk.HIGH) / 2, digits[i], light, color);
            }
            chalk.paint(dots);
        }
        if (over) FarLook.glow(g, x + SLATE_W / 2, y + SLATE_H / 2, 120, 0xFFBFE8F0, 0.12f);
        chalk.draw(g, x, y);
        if (keys && !of.busy()) { // the digit that is written next
            int at = x + SLATE_W / 2 - n * STEP / 2 + next * STEP;
            g.fill(at + 9, y + SLATE_H - 13, at + STEP - 9, y + SLATE_H - 12, 0xB0F2F0E2);
        }
        if (wins > 0) FarLook.glow(g, x + SLATE_W / 2, y + SLATE_H / 2, 190, 0xFFFFDC90, Math.min(0.5f, wins * 0.05f));
    }

    /** The sea throws its light on everything; it never stands still. */
    private void water(GuiGraphics g, float time) {
        int x = Mth.floor(time * 0.21f) + Mth.floor(Mth.sin(time * 0.021f) * 9), y = Mth.floor(time * 0.13f);
        float much = 0.10f + 0.03f * Mth.sin(time * 0.05f);
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        g.setColor(1, 1, 1, much);
        g.blit(WATER, 0, 0, x, y, of.wide(), of.high(), 256, 256);
        g.setColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
    }

    @Override
    void close() {
        if (chalk != null) chalk.close();
    }
}
