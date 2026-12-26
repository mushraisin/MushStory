package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;

/** The heart of glass: how much is in it is the health of the player, and it moves with them (D101). */
final class Vessel {
    static final int WIDTH = 33, HEIGHT = 32;
    /** The rows of the picture where the liquid begins when it is full, and where it ends. */
    private static final int TOP = 5, BOTTOM = 28;

    /** What is shown, what was there before the last blow, and the gold above; 0 to 1. */
    private float health = 1, healthWas = 1, lost = 1, gold, goldWas;

    /** How the surface leans, how fast that changes, and how high the waves are. */
    private float lean, leanWas, turning, waves, wavesWas;

    private float yaw;
    private double vx, vz, vy;
    private int age, hurt, wait;

    void tick(LocalPlayer p) {
        age++;
        healthWas = health;
        goldWas = gold;
        leanWas = lean;
        wavesWas = waves;
        float most = Math.max(1, p.getMaxHealth()), now = Mth.clamp(p.getHealth() / most, 0, 1);
        if (now < health - 0.004f && p.hurtTime > 0) {
            wait = 14;
            waves = Math.min(4, waves + 1.4f + (health - now) * 8);
        }
        if (Math.abs(now - health) > 0.6f && p.tickCount < 5) health = lost = now; // somebody else, or a new life
        health += Mth.clamp(now - health, -0.08f, 0.02f);
        if (wait > 0) wait--;
        else lost = Math.max(health, lost - 0.02f);
        lost = Math.max(health, lost);
        gold += Mth.clamp(Mth.clamp(p.getAbsorptionAmount() / most, 0, 1) - gold, -0.05f, 0.05f);
        hurt = p.hurtTime;
        // the liquid stays behind when the player turns, starts and lands
        float turned = Mth.wrapDegrees(p.getYRot() - yaw);
        yaw = p.getYRot();
        var v = p.getDeltaMovement();
        double r = Math.toRadians(yaw), side = (v.x - vx) * Math.cos(r) + (v.z - vz) * Math.sin(r);
        turning += Mth.clamp(turned * 0.035f, -0.9f, 0.9f) + (float) side * 6 - lean * 0.16f;
        turning *= 0.86f;
        lean = Mth.clamp(lean + turning, -5, 5);
        waves += (float) Math.min(1.5, Math.abs(v.y - vy) * 1.6 + Math.hypot(v.x, v.z) * 0.12);
        waves = Math.min(4, waves * 0.93f);
        vx = v.x;
        vy = v.y;
        vz = v.z;
    }

    private static String liquid(LocalPlayer p) {
        if (p.hasEffect(MobEffects.POISON)) return "poison";
        if (p.hasEffect(MobEffects.WITHER)) return "wither";
        return p.isFullyFrozen() ? "frost" : "blood";
    }

    /** Little health is left: it beats. */
    private boolean beats() {
        return health < 0.3f && age % 24 < 3;
    }

    /** @param cracks wounds that are open */
    void draw(GuiGraphics g, LocalPlayer p, int x, int y, int cracks, boolean mends, float partial) {
        float t = age + partial;
        if (hurt > 6) x += hurt % 2 == 0 ? 1 : -1;
        if (beats()) y--;
        if (health < 0.3f) BeltArt.glow(g, "glow_warm", x + 16, y + 15, 61, 0xFFFF2A30, (beats() ? 0.75f : 0.3f));
        BeltArt.pic(g, "heart_back", x, y, WIDTH, HEIGHT);
        float now = Mth.lerp(partial, healthWas, health), more = Mth.lerp(partial, goldWas, gold);
        String of = liquid(p);
        if (lost > now + 0.01f) fill(g, x, y, "heart_gold_top", null, Math.min(1, lost), t, partial, 0.5f);
        if (more > 0.01f) fill(g, x, y, "heart_gold", "heart_gold_top", Math.min(1, now + more), t, partial, 1);
        if (now > 0) fill(g, x, y, "heart_" + of, "heart_" + of + "_top", now, t, partial, 1);
        if (mends) bubbles(g, x, y, now, t);
        if (cracks > 0) BeltArt.pic(g, "heart_crack_" + Math.min(3, cracks), x, y, WIDTH, HEIGHT);
        BeltArt.pic(g, "heart_front", x, y, WIDTH, HEIGHT);
        if (hurt > 5) {
            g.setColor(1, 1, 1, 0.45f);
            BeltArt.blit(g, "heart_frost_top", x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
            g.setColor(1, 1, 1, 1);
        }
        BeltArt.styled(g, "heart_setting_" + Mth.clamp(Mth.ceil(p.getArmorValue() / 5f), 0, 4), x, y, WIDTH, HEIGHT);
    }

    private int surface(int column, float full, float t, float partial) {
        if (full > 0.985f) return TOP - 1;
        float w = 0.35f + Mth.lerp(partial, wavesWas, waves);
        float at = TOP
                + (1 - full) * (BOTTOM - TOP - 2)
                + Mth.lerp(partial, leanWas, lean) * (column - 16) / 14
                + w * (0.6f * Mth.sin(column * 0.5f + t * 0.22f) + 0.4f * Mth.sin(column * 0.31f - t * 0.31f));
        return Mth.clamp(Math.round(at), TOP - 1, BOTTOM);
    }

    /** Columns of the same height are drawn at once. */
    private void fill(
            GuiGraphics g, int x, int y, String body, String top, float full, float t, float partial, float alpha) {
        RenderSystem.enableBlend();
        for (int from = 0; from < WIDTH; ) {
            int h = surface(from, full, t, partial), to = from + 1;
            while (to < WIDTH && surface(to, full, t, partial) == h) to++;
            g.setColor(1, 1, 1, alpha);
            BeltArt.blit(g, body, x + from, y + h, from, h, to - from, HEIGHT - h, WIDTH, HEIGHT);
            if (top != null && full < 0.985f) {
                BeltArt.blit(g, top, x + from, y + h, from, h, to - from, 1, WIDTH, HEIGHT);
                g.setColor(1, 1, 1, 0.4f);
                BeltArt.blit(g, top, x + from, y + h + 1, from, h + 1, to - from, 1, WIDTH, HEIGHT);
            }
            from = to;
        }
        g.setColor(1, 1, 1, 1);
    }

    /** They rise while health comes back. */
    private void bubbles(GuiGraphics g, int x, int y, float full, float t) {
        for (int i = 0; i < 4; i++) {
            float u = (t / 46 + i * 0.27f) % 1;
            int column = 16 + new int[] {-3, 2, 5, -1}[i] + (int) (Mth.sin(t * 0.1f + i * 2) * 1.4f);
            int top = surface(column, full, t, 1) + 2, at = Math.round(Mth.lerp(u, 24, top));
            if (at < top || at > 24 - Math.abs(column - 16)) continue;
            g.fill(x + column, y + at, x + column + 1, y + at + 1, Ui.fade(0xFFFFD8CC, 0.85f * (1 - u * 0.4f)));
        }
    }
}
