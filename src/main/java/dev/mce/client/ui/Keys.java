package dev.mce.client.ui;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Short key names for hints. */
public final class Keys {
    private static final String KEYBOARD = "key.keyboard.";

    private Keys() {}

    /** The picture of a mouse button, or null for a key. */
    public static Sign mouse(KeyMapping mapping) {
        return switch (mapping.getKey().getName()) {
            case "key.mouse.left" -> Sign.MOUSE_LEFT;
            case "key.mouse.right" -> Sign.MOUSE_RIGHT;
            default -> null;
        };
    }

    private static final int MOUSE = Sign.SIZE + 2;

    /** How wide {@link #draw} will be. */
    public static int width(Font font, KeyMapping mapping) {
        return mouse(mapping) != null ? MOUSE : Ui.capWidth(font, label(mapping));
    }

    /** The cap of a key, or a mouse with the right button lit; {@code y} is where words begin; returns its width. */
    public static int draw(GuiGraphics g, Font font, KeyMapping mapping, int x, int y, float alpha) {
        Sign mouse = mouse(mapping);
        if (mouse == null) return Game.chip(g, font, label(mapping), x, y, alpha);
        mouse.at(g, x + MOUSE / 2, y + Ui.INK / 2, alpha);
        return MOUSE;
    }

    /** A key and what it does, for {@link #row}. */
    public record Does(KeyMapping key, String words) {}

    /** Keys with what they do beside each other on one panel around {@code cx}; {@code y} is where words begin. */
    public static void row(GuiGraphics g, Font font, int cx, int y, float alpha, List<Does> all) {
        int w = -APART;
        for (Does d : all) w += width(font, d.key) + 6 + Ui.ink(font, d.words) + APART;
        int x = cx - w / 2;
        Game.slip(g, x - 10, y - 8, x + w + 10, y + 15, alpha);
        for (Does d : all) {
            x += draw(g, font, d.key, x, y, alpha) + 6;
            Game.words(g, font, d.words, x, y, Ui.text(Game.text(), alpha));
            x += Ui.ink(font, d.words) + APART;
        }
    }

    private static final int APART = 14;
    /** So far over the lower edge the words of a {@link #row} begin when the hotbar with its moth is below. */
    public static final int LOW = 80;

    /**
     * Letters and digits as they are printed on the key, whatever layout the system has on: a hint
     * says W, not Ц. Everything else goes by its usual name.
     */
    public static String label(KeyMapping mapping) {
        String name = mapping.getKey().getName();
        if (name.startsWith(KEYBOARD) && name.length() == KEYBOARD.length() + 1) {
            return name.substring(KEYBOARD.length()).toUpperCase(Locale.ROOT);
        }
        return switch (name) {
            case "key.keyboard.left" -> "←";
            case "key.keyboard.right" -> "→";
            case "key.keyboard.up" -> "↑";
            case "key.keyboard.down" -> "↓";
            case "key.mouse.left" ->
                Component.translatable("mce.control.mouse_left").getString();
            case "key.mouse.right" ->
                Component.translatable("mce.control.mouse_right").getString();
            default -> mapping.getTranslatedKeyMessage().getString();
        };
    }
}
