package dev.mce.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** The sign of characters who belong together (D281): a cloth of their colour on a pole with their thing on it. */
public final class Pennant {
    /** Whole dots. */
    public static final int WIDE = 24, HIGH = 32;

    private static final int WOOD = 0xFF7A5533, WOOD_LIGHT = 0xFFA97C4E, WOOD_DARK = 0xFF48301B, GOLD = 0xFFE7BE5A, GOLD_DARK = 0xFF9A7326;

    private Pennant() {}

    /** @param x,y the upper left corner */
    public static void draw(GuiGraphics g, int x, int y, int color, ItemStack thing, float alpha) {
        int cloth = 0xFF000000 | color, light = Ui.mix(cloth, 0xFFFFFF, 0.22f) | 0xFF000000, dark = Ui.mix(cloth, 0x000000, 0.3f) | 0xFF000000;
        int edge = Ui.mix(cloth, 0x000000, 0.62f) | 0xFF000000;
        int left = x + 2, right = x + WIDE - 2, top = y + 4;
        // the cloth ends in two tails
        for (int i = 0; i < right - left; i++) {
            int in = Math.min(i, right - left - 1 - i), end = y + HIGH - 1 - in / 2;
            g.fill(left + i, top, left + i + 1, end, Ui.fade(edge, alpha));
            if (in == 0) continue;
            int fold = i % 7 < 2 ? dark : i % 7 == 4 ? light : cloth; // it hangs in folds
            g.fill(left + i, top, left + i + 1, end - 1, Ui.fade(fold, alpha));
            g.fill(left + i, top, left + i + 1, top + 2, Ui.fade(edge, alpha * 0.55f)); // the shadow of the pole
            g.fill(left + i, end - 3, left + i + 1, end - 2, Ui.fade(GOLD, alpha));
            g.fill(left + i, end - 2, left + i + 1, end - 1, Ui.fade(GOLD_DARK, alpha));
        }
        g.fill(left + 1, top, left + 2, y + HIGH - 5, Ui.fade(GOLD_DARK, alpha));
        g.fill(right - 2, top, right - 1, y + HIGH - 5, Ui.fade(GOLD_DARK, alpha));
        // the pole with its knobs
        g.fill(x, y + 1, x + WIDE, y + 5, Ui.fade(WOOD_DARK, alpha));
        g.fill(x + 1, y + 2, x + WIDE - 1, y + 4, Ui.fade(WOOD, alpha));
        g.fill(x + 1, y + 2, x + WIDE - 1, y + 3, Ui.fade(WOOD_LIGHT, alpha));
        for (int k : new int[] {x - 1, x + WIDE - 2}) {
            g.fill(k, y, k + 3, y + 6, Ui.fade(GOLD_DARK, alpha));
            g.fill(k, y + 1, k + 2, y + 4, Ui.fade(GOLD, alpha));
        }
        if (thing.isEmpty() || alpha < 0.5f) return;
        g.renderItem(thing, x + WIDE / 2 - 8, y + 9);
    }
}
