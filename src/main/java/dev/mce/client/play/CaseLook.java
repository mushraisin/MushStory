package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.ui.Bounds;
import dev.mce.data.model.Bag;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * The slots at hand as niches in a case of dark wood, with a moth of glass on it and a vial for the experience (D155).
 * The pictures are painted by {@code tools/make_case.py}, which has the same numbers.
 */
final class CaseLook {
    /** From the middle of the case to its left end. */
    static final int SIDE = 95;
    /** The same when only the middle with the vial is there. */
    static final int ALONE = 22;
    /** Its upper edge is so far from the lower edge of the screen; the moth stands higher by {@link #MOTH}. */
    static final int HIGH = 39, MOTH = 22;

    private static final int WIDE = 340, TALL = 52, MIDDLE = 124, EDGE = 12, BOX_WIDE = 202, BOX_TALL = 40;
    private static final int NICHE_WIDE = 28, NICHE_TALL = 38, VIAL = 16;

    /** The wings close and open again: what is left of it, in ticks. */
    private int beat;

    private int age;
    private float shine, shineWas;

    /** @param woken another niche is chosen, or something new is in one */
    void tick(boolean woken, float spark) {
        age++;
        if (woken) {
            beat = 6;
            shine = Math.max(shine, 0.7f);
        } else if (beat > 0) beat--;
        shineWas = shine;
        shine = Math.max(spark, shine * 0.9f);
    }

    /** The heart and the lantern hang on them. */
    void branches(GuiGraphics g, int left, int right, int y, boolean heart, boolean lamp) {
        String s = BeltArt.style();
        RenderSystem.enableBlend();
        if (heart) BeltArt.blit(g, s + "case_left", left - 27, y - EDGE, 0, 0, 30, TALL, 30, TALL);
        if (lamp) BeltArt.blit(g, s + "case_right", right - 3, y - EDGE, 0, 0, 30, TALL, 30, TALL);
    }

    /** What stays the same: the wood and the box of the belt. */
    void body(GuiGraphics g, BeltRow row, int cx, int y, boolean items, boolean level) {
        String s = BeltArt.style();
        RenderSystem.enableBlend();
        int top = y - EDGE;
        if (!items) {
            if (level) BeltArt.blit(g, s + "case_mid", cx - 26, top, 0, 0, 52, TALL, 52, TALL);
        } else {
            if (row.boxed > 0)
                BeltArt.blit(
                        g,
                        s + "case_box",
                        cx + row.body - 6,
                        y + 1,
                        0,
                        (row.boxed - 1) * BOX_TALL,
                        BOX_WIDE,
                        BOX_TALL,
                        BOX_WIDE,
                        BOX_TALL * 7);
            String of = level ? "case" : "case_plain";
            BeltArt.blit(g, s + of, cx - MIDDLE, top, 0, row.small * TALL, WIDE, TALL, WIDE, TALL * 8);
        }
    }

    /** The vial is as full as the level is, or as the horse is ready to jump; under it stands the level. */
    void vial(GuiGraphics g, int cx, int y, float full, boolean horse, int level, float partial) {
        String s = BeltArt.style();
        int high = Math.round(VIAL * Mth.clamp(full, 0, 1));
        float lit = Mth.lerp(partial, shineWas, shine);
        if (lit > 0.02f) glow(g, cx, y + 16, 41, lit * 0.8f);
        if (horse) g.setColor(1, 0.72f, 0.42f, 1);
        if (high > 0) BeltArt.blit(g, s + "case_vial", cx - 3, y + 8 + VIAL - high, 0, 0, 7, high, 7, VIAL);
        g.setColor(1, 1, 1, 1);
        if (high > 5) { // a bubble goes up in it
            int up = age / 3 % (high + 14);
            if (up < high - 2) g.fill(cx - 1 + up / 4 % 3, y + 22 - up, cx + up / 4 % 3, y + 23 - up, 0xB0FFFFFF);
        }
        if (level <= 0) return;
        String of = "" + level;
        int x = cx - (of.length() * 4 - 1) / 2 - 1;
        for (int i = 0; i < of.length(); i++, x += 4)
            BeltArt.blit(g, s + "case_digits", x, y + 28, (of.charAt(i) - '0') * 5, 0, 5, 7, 50, 7);
    }

    void moth(GuiGraphics g, int cx, int y, float partial) {
        float lit = Mth.lerp(partial, shineWas, shine);
        glow(g, cx, y - 6, 61, 0.22f + 0.05f * Mth.sin((age + partial) * 0.06f) + lit * 0.5f);
        int calm = age % 150; // now and then it moves its wings by itself
        int at = beat > 0 ? (beat == 3 || beat == 4 ? 2 : 1) : calm > 143 && calm < 149 ? 1 : 0;
        Bounds.box(g, Bounds.CREST, cx - 19, y - MOTH + 1, cx + 20, y);
        BeltArt.blit(g, BeltArt.style() + "case_moth", cx - 20, y - MOTH - (at == 2 ? 1 : 0), 0, at * 34, 40, 34, 40, 102);
    }

    private static void glow(GuiGraphics g, int cx, int cy, int size, float alpha) {
        boolean cold = BeltArt.style().isEmpty();
        BeltArt.glow(g, cold ? "glow_cold" : "glow_warm", cx, cy, size, -1, Math.min(1, alpha));
    }

    /**
     * One niche with what is in it.
     *
     * @param loop null: the left hand
     * @param on how much it is the chosen one, 0 to 1
     * @param burns how bright the lamp in it burns, 0 to 1
     */
    void niche(
            GuiGraphics g,
            LocalPlayer p,
            ItemStack of,
            int x,
            int y,
            BeltRow.Place at,
            float on,
            float burns,
            float partial) {
        Minecraft mc = Minecraft.getInstance();
        String s = BeltArt.style();
        boolean large = at.slot() >= 0 && at.slot() < BeltRow.LONG, light = at.loop() == Bag.Loop.LIGHT;
        String of1 = large ? "long" : light ? "light" : at.loop() == Bag.Loop.QUICK ? "quick" : "small";
        int top = y + (large ? 3 : 10) - 4, left = x - 4;
        RenderSystem.enableBlend();
        if (on > 0.02f) glow(g, x + 10, y + 33, 41, on * 0.8f);
        if (at.boxed()) part(g, s + "niche_" + of1, left, top, 1);
        if (burns > 0) {
            float warm = burns * (0.85f + 0.08f * Mth.sin((p.tickCount + partial) * 0.37f));
            BeltArt.glow(g, "glow_warm", x + 10, y + 21, 61, -1, warm * 0.7f);
            part(g, s + "niche_light_warm", left, top, warm);
        }
        if (on > 0.02f) part(g, s + "niche_" + of1 + "_on", left, top, Math.min(1, on));
        if (on > 0.5f && mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) {
            float ready = p.getAttackStrengthScale(0);
            int low = y + 32, high = large ? 26 : 20;
            if (ready < 1) g.fill(x + 1, low - Math.round(high * ready), x + 19, low, 0x30FFFFFF);
        }
        if (light && !of.isEmpty()) BeltPocket.cold(g, burns);
        BeltPocket.thing(g, p, of, at.loop(), at.slot() < 0, x + 2, y + BeltRow.THING - Math.round(on), partial);
        g.setColor(1, 1, 1, 1);
        if (at.loop() == Bag.Loop.HIDDEN) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200); // before the thing
            part(g, s + "niche_lock", left, top, 1);
            g.pose().popPose();
        }
    }

    private static void part(GuiGraphics g, String name, int x, int y, float alpha) {
        g.setColor(1, 1, 1, alpha);
        RenderSystem.enableBlend();
        BeltArt.blit(g, name, x, y, 0, 0, NICHE_WIDE, NICHE_TALL, NICHE_WIDE, NICHE_TALL);
        g.setColor(1, 1, 1, 1);
    }
}
