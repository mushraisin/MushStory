package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Keys;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;

/** Which keys do what one has just learned; goes away by itself. */
final class KeyHints extends PlayView {
    /** So long it stays, and so much higher than other rows: the game has words of its own under it. */
    private static final int LONG = 170, OVER = 18;

    /** The right button, for what is done with a thing in the hand. */
    static KeyMapping hand() {
        return Minecraft.getInstance().options.keyUse;
    }

    private record Hint(KeyMapping key, String text, String about) {}

    private final List<Hint> all = new ArrayList<>();
    private int left;
    /** The mechanic that speaks now; its keys go when it does. */
    String about = "";

    void drop(String part) {
        all.removeIf(h -> h.about.equals(part));
        if (all.isEmpty()) left = 0;
    }

    /** A key that may be of use now or not; it is told when that is {@code news}. */
    void keep(boolean may, boolean news, KeyMapping key, String text) {
        if (!may) drop(about);
        else if (news) show(key, text);
    }

    void show(Object... keysAndTexts) {
        if (left <= 0) all.clear();
        for (int i = 0; i < keysAndTexts.length; i += 2) {
            Hint h = new Hint((KeyMapping) keysAndTexts[i], (String) keysAndTexts[i + 1], about);
            all.removeIf(x -> x.key == h.key && x.text.equals(h.text));
            all.add(h);
        }
        left = LONG;
    }

    @Override
    void on(JsonObject o) {}

    @Override
    void off(JsonObject o) {}

    @Override
    void reset() {
        left = 0;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (free && left > 0) left--;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (left <= 0 || Minecraft.getInstance().screen != null) return; // a window has words of its own
        float alpha = Math.min(1, Math.min(left, LONG - left + 1) / 12f);
        List<Keys.Does> does = new ArrayList<>();
        for (Hint h : all) does.add(new Keys.Does(h.key, I18n.get(h.text)));
        Keys.row(g, Minecraft.getInstance().font, g.guiWidth() / 2, g.guiHeight() - Keys.LOW - OVER, alpha, does);
    }
}
