package dev.mce.client.play;

import dev.mce.data.model.Bag;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** One slot at hand: a pocket of glass or a loop of a belt, with what is in it (D101, D154). */
final class BeltPocket {
    private static final int LOW = 27, SHORT = 20, LOOP = 21;

    private BeltPocket() {}

    /**
     * @param loop what it is for; null: the left hand
     * @param warm how bright the light in it burns now
     */
    static void draw(
            GuiGraphics g,
            LocalPlayer p,
            ItemStack of,
            int x,
            int y,
            boolean large,
            Bag.Loop loop,
            float lifted,
            boolean on,
            float warm,
            float partial) {
        Minecraft mc = Minecraft.getInstance();
        boolean own = loop != null && loop != Bag.Loop.PLAIN;
        int high = large ? LOW : own ? LOOP : SHORT;
        g.pose().pushPose();
        double dot = mc.getWindow().getGuiScale();
        g.pose().translate(0, -Math.round(lifted * dot) / dot, 0);
        if (on) {
            boolean moth = BeltArt.style().isEmpty();
            BeltArt.glow(
                    g, moth ? "glow_cold" : "glow_warm", x + 10, y + 5 + high, moth ? 41 : 61, -1, moth ? 1 : 0.6f);
        }
        if (warm > 0)
            BeltArt.glow(g, "glow_warm", x + 10, y + 19, 61, -1, warm * (0.7f + 0.06f * Mth.sin(p.tickCount * 0.37f)));
        String pic = own ? "loop_" + loop.id : large ? "pocket_long" : "pocket";
        if (loop == Bag.Loop.LIGHT) cold(g, warm);
        BeltArt.styled(g, pic + (on ? "_on" : ""), x, y + 5, 20, high + 3);
        if (on && mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) {
            float ready = p.getAttackStrengthScale(0);
            if (ready < 1) g.fill(x + 1, y + 6 + Math.round(high * (1 - ready)), x + 19, y + 6 + high, 0x40BFE4FF);
        }
        thing(g, p, of, loop, loop == null, x + 2, y + (own ? 10 : 7 + (high - 16) / 2), partial);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    /** A lamp that is out is cold. */
    static void cold(GuiGraphics g, float warm) {
        g.setColor(Mth.lerp(warm, 0.46f, 1), Mth.lerp(warm, 0.52f, 1), Mth.lerp(warm, 0.8f, 1), 1);
    }

    /** What is in a slot, or a shadow of what it is for. */
    static void thing(
            GuiGraphics g, LocalPlayer p, ItemStack of, Bag.Loop loop, boolean other, int ix, int iy, float partial) {
        if (of.isEmpty()) ghost(g, other ? null : loop, ix, iy);
        else {
            float pop = of.getPopTime() - partial;
            g.pose().pushPose();
            if (pop > 0) {
                float k = 1 + pop / 5;
                g.pose().translate(ix + 8, iy + 12, 0);
                g.pose().scale(1 / k, (k + 1) / 2, 1);
                g.pose().translate(-(ix + 8), -(iy + 12), 0);
            }
            g.renderItem(p, of, ix, iy, ix);
            g.pose().popPose();
            g.renderItemDecorations(Minecraft.getInstance().font, of, ix, iy);
        }
    }

    /** What an empty one is for. */
    private static void ghost(GuiGraphics g, Bag.Loop loop, int x, int y) {
        String of = loop == null
                ? "empty_armor_slot_shield"
                : loop == Bag.Loop.LIGHT ? "lantern" : loop == Bag.Loop.QUICK ? "empty_slot_sword" : null;
        if (of == null) return;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(0.8f, 0.9f, 1.2f, loop == Bag.Loop.LIGHT ? 0.22f : 0.5f);
        g.blit(ResourceLocation.withDefaultNamespace("textures/item/" + of + ".png"), x, y, 0, 0, 16, 16, 16, 16);
        g.setColor(1, 1, 1, 1);
    }

    static void number(GuiGraphics g, Font font, String s, int cx, int y) {
        int x = cx - font.width(s) / 2;
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            g.drawString(font, s, x + d[0], y + d[1], 0xFF0B0E1C, false);
        g.drawString(font, s, x, y, BeltArt.style().isEmpty() ? 0xFFC4EAFF : 0xFFD8F59A, false);
    }
}
