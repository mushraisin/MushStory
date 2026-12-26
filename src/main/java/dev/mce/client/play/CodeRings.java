package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.MceSounds;
import java.io.IOException;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** A padlock on a door: rings are turned, then the lock is pulled (D158). The pictures: tools/make_code.py. */
final class CodeRings extends CodeLook {
    private static final int LEFT = 240, TOP = 190, WIDE = 480, HIGH = 300; // of the layers, around the rings
    private static final int CAP = 50, GAP = 3, R = RingFace.RADIUS;
    /** So far the lock is pulled until it is tried, and so far it gives way. */
    private static final int PULL = 16, GIVES = 5;

    private final int n;
    private final int size;
    /** Where each ring stands and where it turns to, in signs. */
    private final double[] at, goal;

    private final double[] shown;
    private RingFace[] faces;
    private Painted[] pictures;
    private int next, held = -1, tries, shakes, opened;
    private boolean pulling, moved, keys;
    private double fromY, fromAt;
    private float pull;

    CodeRings(CodeScreen of) {
        super(of);
        n = Math.clamp(of.lock.length(), 1, 12);
        size = n <= 3 ? 54 : n <= 5 ? 48 : n <= 8 ? 36 : 26;
        at = new double[n];
        goal = new double[n];
        shown = new double[n];
        Random random = new Random(of.lock.token() * 7919L);
        for (int i = 0; i < n; i++) at[i] = goal[i] = random.nextInt(signs());
        Arrays.fill(shown, -9);
    }

    @Override
    String hint() {
        return "mce.code.rings";
    }

    private int signs() {
        return of.lock.signs().length();
    }

    // --- places ---

    private int cx() {
        return of.wide() / 2 - Math.min(20, (CodeScreen.WIDE - of.wide()) / 2);
    }

    private int cy() {
        int high = of.high();
        return Math.clamp(Math.round(high * 0.594f), Math.max(190, high - 240), 300);
    }

    /** The left edge of a ring, from the middle of the lock. */
    private int left(int i) {
        return Mth.floor(-(n * (size + GAP) + 2 * CAP + GAP) / 2f) + CAP + GAP + i * (size + GAP);
    }

    private int ringAt(double mx, double my) {
        if (Math.abs(my - cy()) > R) return -1;
        for (int i = 0; i < n; i++) if (mx >= cx() + left(i) && mx < cx() + left(i) + size) return i;
        return -1;
    }

    private boolean onLock(double mx, double my) {
        double half = -left(0) + CAP + GAP;
        return Math.abs(mx - cx()) < half && my > cy() - 170 && my < cy() + 70;
    }

    // --- the hand ---

    @Override
    void press(double mx, double my) {
        held = ringAt(mx, my);
        moved = keys = false;
        fromY = my;
        if (held >= 0) fromAt = at[held];
        else pulling = onLock(mx, my);
    }

    @Override
    void drag(double mx, double my) {
        if (Math.abs(my - fromY) > 2) moved = true;
        if (held >= 0 && moved) at[held] = goal[held] = fromAt - (my - fromY) / RingFace.STEP;
        if (pulling) {
            pull = (float) Math.clamp((my - fromY) / PULL, 0, 1);
            if (my - fromY >= PULL) attempt();
        }
    }

    @Override
    void release() {
        if (held >= 0) {
            if (moved) goal[held] = Math.round(at[held]);
            else turn(held, fromY > cy() ? 1 : -1);
        } else if (pulling && !moved) attempt();
        held = -1;
        pulling = false;
    }

    @Override
    void scroll(double mx, double my, int by) {
        int i = ringAt(mx, my);
        if (i >= 0) turn(i, -by);
    }

    private void turn(int i, int by) {
        goal[i] = Math.round(goal[i]) + by;
    }

    @Override
    void type(char sign) {
        keys = true;
        if (next >= n) next = 0;
        double to = of.lock.signs().indexOf(sign), s = signs(), way = Mth.positiveModulo(to - goal[next], s);
        goal[next] = Math.round(goal[next] + (way > s / 2 ? way - s : way));
        if (++next == n) tries = 1;
    }

    @Override
    void erase() {
        keys = true;
        tries = 0;
        next = Math.max(0, next - 1);
    }

    @Override
    void step(int dx, int dy) {
        if (dx != 0) next = Math.floorMod(Math.min(next, n - 1) + (keys ? dx : 0), n);
        keys = true;
        if (dy != 0) turn(Math.min(next, n - 1), dy);
    }

    @Override
    String answer() {
        StringBuilder out = new StringBuilder();
        for (double g : goal) out.append(of.lock.signs().charAt(Math.floorMod(Math.round(g), signs())));
        return out.toString();
    }

    private void attempt() {
        pulling = false;
        for (int i = 0; i < n; i++) goal[i] = Math.round(goal[i]);
        if (of.enter()) MceSounds.play(SoundEvents.CHAIN_STEP, 0.8f, 0.8f);
    }

    @Override
    void result(boolean right) {
        next = 0;
        if (right) {
            opened = 1;
            MceSounds.play(SoundEvents.IRON_TRAPDOOR_OPEN, 0.8f, 0.9f);
            MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1);
        } else {
            shakes = 12;
            MceSounds.play(SoundEvents.CHAIN_HIT, 0.7f, 1);
        }
    }

    // --- the picture ---

    @Override
    void tick() {
        if (shakes > 0) shakes--;
        if (opened > 0) opened++;
        if (!pulling) pull *= 0.6f;
        if (tries > 0 && settled() && ++tries > 5) { // everything is typed
            tries = 0;
            attempt();
        }
    }

    private boolean settled() {
        for (int i = 0; i < n; i++) if (Math.abs(goal[i] - at[i]) > 0.02) return false;
        return true;
    }

    private void move(float ticks) {
        for (int i = 0; i < n; i++) {
            if (i == held && moved) continue;
            double way = goal[i] - at[i], was = at[i];
            at[i] += way * (1 - Math.pow(0.62, ticks));
            if (Math.abs(goal[i] - at[i]) < 0.01) at[i] = goal[i];
            if (Math.round(was) != Math.round(at[i])) click();
        }
    }

    private void click() {
        MceSounds.play(SoundEvents.TRIPWIRE_CLICK_ON, 1.9f, 0.25f);
    }

    @Override
    void render(GuiGraphics g, double mx, double my, float time, float ticks) {
        move(ticks);
        int cx = cx(), cy = cy(), dx = 0, dy = Math.round(pull * GIVES), bow = dy;
        if (shakes > 0) dx = Math.round(Mth.sin(time * 2.4f) * shakes * 0.3f);
        if (opened > 0) { // first the body comes off, then all of it falls
            float t = opened + Mth.frac(time);
            dy += Math.round(Math.min(10, t * 4) + Math.max(0, t - 12) * Math.max(0, t - 12) * 1.6f);
            bow += Math.round(Math.max(0, t - 13) * Math.max(0, t - 13) * 1.6f);
        }
        g.fill(0, 0, of.wide(), of.high(), 0xFF08070C);
        layer(g, "door", cx - CodeScreen.WIDE / 2, cy - 300, CodeScreen.WIDE, CodeScreen.HIGH);
        layer(g, "bow_" + n, cx - LEFT + dx / 2, cy - TOP + bow, WIDE, HIGH);
        layer(g, "staple", cx - 19, cy - 182, 40, 58);
        layer(g, "body_" + n, cx - LEFT + dx, cy - TOP + dy, WIDE, HIGH);
        rings(g, cx + dx, cy + dy, mx, my);
        float flicker = 0.10f + 0.03f * Mth.sin(time * 0.37f) * Mth.sin(time * 0.23f) + 0.015f * Mth.sin(time * 0.9f);
        FarLook.glow(g, cx + 262, cy - 64, 150, 0xFFFFA850, flicker);
    }

    private RingFace.Shade shade() {
        var at = ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/code/light_" + n + ".png");
        try (var in = Minecraft.getInstance().getResourceManager().open(at);
                NativeImage image = NativeImage.read(in)) {
            int w = image.getWidth(), h = image.getHeight();
            int[] out = new int[w * 2 * R];
            for (int i = 0; i < out.length; i++) {
                int c = image.getPixelRGBA(i % w, Math.min(h - 1, i / w)); // the first colour lies lowest
                out[i] = (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255;
            }
            return new RingFace.Shade(w, out);
        } catch (IOException e) { // a pack without it: the same light everywhere
            int[] even = new int[2 * R];
            Arrays.fill(even, 0x606020);
            return new RingFace.Shade(1, even);
        }
    }

    private void rings(GuiGraphics g, int cx, int cy, double mx, double my) {
        if (faces == null) {
            faces = new RingFace[n];
            pictures = new Painted[n];
            var signs = Letters.signs(of.lock.signs());
            RingFace.Shade shade = shade();
            for (int i = 0; i < n; i++) {
                faces[i] = new RingFace(size, signs, left(i), i * (size + GAP), shade, 31L * i + 5);
                pictures[i] = new Painted(size, 2 * R);
            }
        }
        int over = of.busy() ? -1 : held >= 0 ? held : keys ? Math.min(next, n - 1) : ringAt(mx, my);
        for (int i = 0; i < n; i++) {
            double now = at[i] + (i == over ? 1000 : 0); // the light is a part of what is shown
            if (shown[i] != now) {
                shown[i] = now;
                pictures[i].paint(faces[i].paint(at[i], i == over ? 1.5f : 1));
            }
            pictures[i].draw(g, cx + left(i), cy - R);
        }
    }

    @Override
    void close() {
        if (pictures != null) for (Painted p : pictures) p.close();
    }
}
