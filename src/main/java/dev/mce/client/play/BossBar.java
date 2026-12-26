package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.client.ui.Bounds;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Enums.BossLook;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * How strong an enemy still is, as a thing that is broken bit by bit (D160): a blade loses its end, horns become shorter,
 * a banner burns down. The pictures are painted by {@code tools/make_boss.py}.
 */
public final class BossBar {
    private static final int WIDE = 320, MID = WIDE / 2, ROW = 2;
    /** The layers of a picture, one below the other. DARK is the shadow of what is gone, or burnt cloth. */
    private static final int WHOLE = 0, DARK = 1, HOT = 2, BAND = 3, GLOW = 4, FRONT = 5, EYES = 6;

    /**
     * @param from where it begins to break off last, and {@code to} first; for horns from the middle outwards
     * @param top how much higher than the picture the edge of the screen is
     * @param nameX the middle of the name
     */
    private record Shape(String file, int high, int layers, int from, int to, int top, int nameX, int nameY, int low) {}

    private static final Shape BLADE = new Shape("blade", 60, 6, 90, 314, 2, 204, 47, 56);
    private static final Shape HORNS = new Shape("horns", 74, 7, 25, 153, 4, MID, 76, 86);
    private static final Shape BANNER = new Shape("banner", 70, 6, 18, 302, 1, MID, 61, 71);

    /** Something that has come off. */
    private static final class Shard {
        float x, y, wasX, wasY, vx, vy;
        int u, v, w, h, layer, age, life;
        boolean flake;
    }

    private final List<Shard> shards = new ArrayList<>();
    private final Random random = new Random();
    private BossLook look = BossLook.BLADE;
    private int[] teeth = new int[0];
    private float heat;
    private int age;

    /** So much of the upper edge is taken, in the coordinates of the interface. */
    public static int low(BossLook look) {
        return Math.round((shape(look).low() - shape(look).top()) * Stage.now().scale());
    }

    private static Shape shape(BossLook look) {
        return switch (look) {
            case HORNS -> HORNS;
            case BANNER -> BANNER;
            default -> BLADE;
        };
    }

    public void begin(BossLook look) {
        this.look = look;
        shards.clear();
        breaks();
    }

    /** Each time it breaks in another way. */
    private void breaks() {
        teeth = new int[shape(look).high() / ROW];
        float at = 0;
        for (int i = 0; i < teeth.length; i++) {
            at = at * 0.45f + (random.nextFloat() * 2 - 1) * 6;
            teeth[i] = Math.round(at);
        }
        heat = 1;
    }

    /** A blow has taken a part of it. */
    public void hit(float was, float now, List<Float> marks) {
        Shape s = shape(look);
        breaks();
        float a = s.from() + (s.to() - s.from()) * now, b = s.from() + (s.to() - s.from()) * was;
        int n = Mth.clamp(Math.round((b - a) * 0.8f), 8, 60);
        for (int i = 0; i < n; i++) piece(s, a + random.nextFloat() * (b - a), look == BossLook.BANNER);
        for (float m : marks)
            if (m < was && m >= now) {
                float x = s.from() + (s.to() - s.from()) * m;
                for (int y = 4; y < s.high() - 8; y += 9) band(s, x, y);
                MceSounds.play(
                        switch (look) {
                            case HORNS -> SoundEvents.BONE_BLOCK_BREAK;
                            case BANNER -> SoundEvents.FIRECHARGE_USE;
                            default -> SoundEvents.ANVIL_LAND;
                        },
                        look == BossLook.BLADE ? 1.7f : 0.8f,
                        0.35f);
            }
    }

    private int side() {
        return look != BossLook.HORNS ? 0 : random.nextBoolean() ? 1 : -1;
    }

    /** From how far along it is to the dot of the picture. */
    private static float across(float along, int side) {
        return side == 0 ? along : MID + side * along;
    }

    private void piece(Shape s, float along, boolean flake) {
        Shard p = new Shard();
        p.flake = flake;
        p.w = flake ? 1 + random.nextInt(2) : 3 + random.nextInt(5);
        p.h = flake ? p.w : 3 + random.nextInt(4);
        p.x = p.wasX = across(along, side()) - p.w / 2f;
        p.y = p.wasY = 6 + random.nextFloat() * (s.high() - 24);
        p.u = Mth.clamp((int) p.x, 0, WIDE - p.w);
        p.v = (int) p.y;
        p.vx = (random.nextFloat() - (flake ? 0.7f : 0.35f)) * (flake ? 0.7f : 1.9f);
        p.vy = flake ? -0.2f - random.nextFloat() * 0.5f : -1.6f * random.nextFloat();
        p.life = flake ? 24 + random.nextInt(24) : 16 + random.nextInt(12);
        p.layer = flake ? random.nextInt(3) == 0 ? DARK : HOT : WHOLE;
        shards.add(p);
    }

    private void band(Shape s, float along, int y) {
        for (int side = -1; side <= 1; side += 2) {
            Shard p = new Shard();
            p.w = 7;
            p.h = 9;
            p.x = p.wasX = across(along, look == BossLook.HORNS ? side : 0) - 3;
            p.y = p.wasY = y;
            p.u = (int) p.x;
            p.v = y;
            p.vx = side * (0.3f + random.nextFloat() * 0.6f);
            p.vy = -1.2f - random.nextFloat();
            p.life = 30;
            p.layer = BAND;
            shards.add(p);
            if (look != BossLook.HORNS) return;
        }
    }

    /** @param part how much is left of it */
    public void tick(float part, boolean on) {
        age++;
        heat *= 0.965f;
        for (Shard p : shards) {
            p.age++;
            p.wasX = p.x;
            p.wasY = p.y;
            p.x += p.vx + (p.flake ? Mth.sin((p.age + p.u) * 0.3f) * 0.35f : 0);
            p.y += p.vy;
            p.vy = p.flake ? p.vy * 0.98f : p.vy + 0.32f;
        }
        shards.removeIf(p -> p.age >= p.life);
        if (look == BossLook.BANNER && on && part < 0.999f && part > 0 && age % 3 == 0) {
            Shape s = BANNER;
            piece(s, s.from() + (s.to() - s.from()) * part - random.nextInt(5), true);
        }
    }

    // --- the picture ---

    private Quads out;
    private Shape s;

    private void quad(float x, float y, float w, float h, float u, float v, int layer, int color, float much) {
        out.add(x, y, w, h, u, v + layer * s.high(), color, much);
    }

    /** A piece of a row, from {@code a} to {@code b} along it; horns have it on both sides. */
    private void run(float a, float b, int y, int layer, float much, int sway) {
        if (look != BossLook.HORNS) quad(a + sway, y, b - a, ROW, a, y, layer, 0xFFFFFF, much);
        else {
            quad(MID + a, y, b - a, ROW, MID + a, y, layer, 0xFFFFFF, much);
            quad(MID - b, y, b - a, ROW, MID - b, y, layer, 0xFFFFFF, much);
        }
    }

    /**
     * @param in 0 not there, 1 there; {@code on} false: it goes
     * @param open it can be hurt more now
     */
    public void draw(
            GuiGraphics g, Font font, String name, float part, List<Float> marks, float in, boolean on, boolean open, float hit, float partial) {
        s = shape(look);
        Stage stage = Stage.now();
        float time = age + partial, away = 1 - in;
        boolean fallen = !on && part <= 0;
        float dy = -s.top() + (fallen ? away * away * 70 : -away * 26);
        int shake = Math.round(Mth.sin(time * 2.3f) * hit * 3 + (open ? Mth.sin(time * 1.1f) * 0.8f : 0));
        var pose = g.pose();
        pose.pushPose();
        pose.scale(stage.scale(), stage.scale(), 1);
        pose.translate(stage.wide() / 2 - MID + shake, Math.round(dy), 0);
        out = new Quads(g, "boss/" + s.file(), WIDE, s.high() * s.layers());
        out.alpha = Math.min(1, in * 1.6f);
        boolean cloth = look == BossLook.BANNER;
        if (!cloth) quad(0, 0, WIDE, s.high(), 0, 0, DARK, 0xFFFFFF, 1);
        float pulse = 0.5f + 0.5f * Mth.sin(time * (open ? 0.9f : 0.12f));
        length(part, marks, open ? 0.7f + 0.5f * pulse : 0.55f + 0.3f * pulse, time, cloth);
        quad(0, 0, WIDE, s.high(), 0, 0, FRONT, 0xFFFFFF, 1);
        // the eyes go out with the life, and for a moment when it is tired
        if (s.layers() > EYES && part > 0) quad(0, 0, WIDE, s.high(), 0, 0, EYES, 0xFFFFFF, open ? 0.25f + 0.2f * pulse : 0.8f + 0.2f * pulse);
        for (Shard p : shards) {
            float left = 1 - (p.age + partial) / p.life;
            int color = p.flake && p.layer == HOT ? Ui.mix(0xFF8A5040, 0xFFFFFFFF, left) : 0xFFFFFFFF;
            quad(Math.round(Mth.lerp(partial, p.wasX, p.x)), Math.round(Mth.lerp(partial, p.wasY, p.y)), p.w, p.h, p.u, p.v, p.layer, color, left * 2.5f);
        }
        out.end();
        Bounds.box(g, "boss", 0, s.top(), WIDE, s.nameY());
        if (!name.isEmpty()) words(g, font, name, s.nameX() - font.width(name) / 2, s.nameY(), open, Math.min(1, in * 1.6f));
        pose.popPose();
    }

    private void length(float part, List<Float> marks, float glow, float time, boolean cloth) {
        float reach = s.from() + (s.to() - s.from()) * part, most = look == BossLook.HORNS ? MID : WIDE;
        boolean full = part >= 0.999f;
        // whole to the end, and nothing sticks out where nothing is left
        float rag = Math.min(1, (1 - part) * 14) * Math.min(1, part * 12);
        for (int r = 0; r < teeth.length && part > 0.004f; r++) {
            int y = r * ROW;
            float tooth = cloth ? 3.4f * Mth.sin(r * 0.9f + time * 0.11f) + 2.2f * Mth.sin(r * 2.3f - time * 0.17f) - r * 0.35f + 5 : teeth[r];
            float end = full ? most : Math.max(s.from() - 6, Math.round(reach + tooth * rag));
            int sway = cloth ? Math.round(Mth.sin(time * 0.055f + r * 0.13f) * r / 13f) : 0;
            run(0, end, y, WHOLE, 1, sway);
            if (cloth && !full) run(end - 7, end - 1, y, DARK, 0.8f, sway);
            run(0, end, y, GLOW, glow, sway);
            for (float m : marks) {
                float x = Math.round(s.from() + (s.to() - s.from()) * m);
                int half = cloth ? 1 : 3;
                if (x + half + 1 > end) continue;
                run(x - half - 1, x + half + 1, y, DARK, 1, sway);
                run(x - half, x + half, y, BAND, 1, sway);
            }
            if (!full) run(end - 2, end, y, HOT, cloth ? 1 : 0.3f + 0.7f * heat, sway);
        }
    }

    /** Dark all around, for it is read before the sky as well. */
    private void words(GuiGraphics g, Font font, String name, int x, int y, boolean open, float alpha) {
        if (alpha < 0.03f) return;
        int dark = Ui.fade(0xFF0A0812, alpha), light = Ui.fade(open ? 0xFFFFE08A : 0xFFF0E4D0, alpha);
        for (int i = 0; i < 9; i++) if (i != 4) g.drawString(font, name, x + i % 3 - 1, y + i / 3 - 1, dark, false);
        g.drawString(font, name, x, y, light, false);
    }
}
