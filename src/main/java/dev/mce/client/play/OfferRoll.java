package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.MceServices;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** The roll with pockets the player chooses from (D117); pictures: tools/make_offer.py. */
final class OfferRoll {
    private static final int END = 12, POCKET = 22, HIGH = 32, SHOWN = 9;

    private OfferRoll() {}

    private static ResourceLocation picture(String look) {
        String of = look;
        if (of.isEmpty())
            of = switch (MceServices.look().style().id()) {
                case "", "moth", "deepslate" -> "night";
                case "paper" -> "cloth";
                default -> "leather";
            };
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/offer/" + of + ".png");
    }

    /**
     * @param at which one is chosen, on its way from one to the next
     * @param open 0 rolled up, 1 open
     * @param need how many are asked for; 0 when it is all the same
     */
    static void draw(GuiGraphics g, String look, List<ItemStack> all, float at, int chosen, float open, int need) {
        ResourceLocation file = picture(look);
        Font font = Minecraft.getInstance().font;
        int seen = Math.min(SHOWN, Math.max(3, all.size()));
        float ease = 1 - (1 - open) * (1 - open);
        int half = Math.round(seen * POCKET / 2f * ease);
        int cx = g.guiWidth() / 2, y = g.guiHeight() - 38 + Math.round((1 - ease) * 46);
        // a roll that is full enough stays where it is, a longer one runs below the chosen thing
        float first =
                all.size() <= seen ? (all.size() - seen) / 2f : Mth.clamp(at - (seen - 1) / 2f, 0, all.size() - seen);
        RenderSystem.enableBlend();
        g.enableScissor(cx - half, y - 40, cx + half, y + HIGH);
        for (int i = (int) Math.floor(first) - 1; i <= first + seen; i++) {
            int x = Math.round(cx - seen * POCKET / 2f + (i - first) * POCKET);
            g.blit(file, x, y, END, 0, POCKET, HIGH, 64, HIGH);
            if (i >= 0 && i < all.size()) {
                float up = Math.max(0, 1 - Math.abs(at - i));
                int top = y + 5 - Math.round(up * 13);
                if (up > 0.02f) glow(g, x + POCKET / 2, top + 8, up * open);
                g.renderItem(all.get(i), x + 3, top);
            }
            RenderSystem.enableBlend();
            g.pose().pushPose();
            g.pose().translate(0, 0, 160); // over the things
            g.blit(file, x, y, END + POCKET, 0, POCKET, HIGH, 64, HIGH);
            if (i >= 0 && i < all.size() && all.get(i).getCount() > 1) {
                String n = String.valueOf(all.get(i).getCount());
                g.drawString(font, n, x + POCKET - 3 - font.width(n), y + 21, 0xFFFFFFFF, true);
            }
            g.pose().popPose();
        }
        g.disableScissor();
        g.pose().pushPose();
        g.pose().translate(0, 0, 170);
        g.blit(file, cx - half - END, y, 0, 0, END, HIGH, 64, HIGH);
        g.blit(file, cx + half, y, END, HIGH, END, 0, -END, HIGH, 64, HIGH); // the same one mirrored
        g.pose().popPose();
        if (open < 0.9f || all.isEmpty()) return;
        ItemStack s = all.get(chosen);
        String name = s.getHoverName().getString();
        if (need > 1) name += "  " + Math.min(need, s.getCount()) + "/" + need;
        int w = Ui.ink(font, name), most = half + END;
        int x = Math.round(cx - seen * POCKET / 2f + (at - first + 0.5f) * POCKET);
        x = w / 2 + 10 > most ? cx : Mth.clamp(x, cx - most + w / 2 + 10, cx + most - w / 2 - 10);
        Game.slip(g, x - w / 2 - 10, y - 28, x + (w + 1) / 2 + 10, y - 11, open);
        boolean few = need > s.getCount();
        Game.words(g, font, name, x - w / 2, y - 23, Ui.text(few ? Game.red() : Game.text(), open));
    }

    private static void glow(GuiGraphics g, int x, int y, float much) {
        int color = Math.round(14 * much) << 24 | Game.shine() & 0xFFFFFF;
        for (int r = 5; r <= 14; r += 3)
            for (int dy = -r; dy < r; dy++) {
                int half = (int) Math.round(Math.sqrt(r * r - (dy + 0.5) * (dy + 0.5)));
                g.fill(x - half, y + dy, x + half, y + dy + 1, color);
            }
    }
}
