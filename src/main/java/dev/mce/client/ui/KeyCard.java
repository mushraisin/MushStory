package dev.mce.client.ui;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** A key and what it does on a small panel: the hints of controls and the answers of a choice. */
public final class KeyCard {
    private static final int PAD = 10, OVER = 4, SPACE = 6, END = 11;
    /** How high a card is. */
    public static final int HEIGHT = Layers.KEY_HIGH + 2 * OVER;

    private KeyCard() {}

    private static int cap(Font font, KeyMapping key) {
        return Keys.mouse(key) != null ? Ui.CAP : Ui.capWidth(font, Keys.label(key));
    }

    /** @param words what the key does, may be empty */
    public static int width(Font font, KeyMapping key, String words) {
        return PAD + cap(font, key) + (words.isEmpty() ? PAD : SPACE + Ui.ink(font, words) + END);
    }

    /** The words cut so that the card is not wider than {@code most}. */
    public static String fit(Font font, KeyMapping key, String words, int most) {
        return Ui.fit(font, words, most - PAD - cap(font, key) - SPACE - END);
    }

    /**
     * What lies on the panel, from its upper left corner.
     *
     * @param down the key is held, it lies lower
     */
    public static void content(
            GuiGraphics g, Font font, KeyMapping key, String words, boolean down, int text, float alpha) {
        int w = cap(font, key);
        Sign mouse = Keys.mouse(key);
        if (mouse != null) mouse.at(g, PAD + w / 2, HEIGHT / 2 - 1 + (down ? 1 : 0), alpha);
        else Game.cap(g, font, Keys.label(key), PAD, OVER, w, down, alpha);
        if (!words.isEmpty()) Game.words(g, font, words, PAD + w + SPACE, (HEIGHT - Ui.INK) / 2, Ui.text(text, alpha));
    }
}
