package dev.mce.client.story;

import dev.mce.client.dialogue.Faces;
import dev.mce.client.npc.ClientNpcs;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.FightPayloads;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Who goes with the player (D82): face, health, what they do now. */
public final class BesideHud {
    private static final int W = 116, H = 32, TOLD = 200;

    private final StoryLocale locale;
    private final ClientNpcs npcs;
    private final KeyMapping key;
    private final Map<Integer, FightPayloads.Beside> all = new LinkedHashMap<>();
    private int told;

    public BesideHud(StoryLocale locale, ClientNpcs npcs, KeyMapping key) {
        this.locale = locale;
        this.npcs = npcs;
        this.key = key;
    }

    public void on(FightPayloads.Beside b) {
        if (!b.on()) {
            all.remove(b.entity());
            return;
        }
        if (all.isEmpty() && b.orders()) told = TOLD;
        all.put(b.entity(), b);
    }

    public void reset() {
        all.clear();
        told = 0;
    }

    /** @param free the player leads themselves now */
    public void tick(boolean free) {
        Minecraft mc = Minecraft.getInstance();
        if (told > 0 && free) told--;
        while (key.consumeClick())
            if (free && mc.screen == null && all.values().stream().anyMatch(FightPayloads.Beside::orders))
                mc.setScreen(new OrderWheel(key));
    }

    public void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (all.isEmpty() || mc.options.hideGui) return;
        Font font = mc.font;
        int y = g.guiHeight() / 2 - all.size() * (H + 3) / 2;
        for (FightPayloads.Beside b : all.values()) {
            row(g, font, b, y);
            y += H + 3;
        }
        if (told > 0) {
            float a = Math.min(1, told / 20f);
            String cap = Keys.label(key);
            Game.chip(g, font, cap, 8, y + 5, a);
            g.drawString(
                    font, locale.text("mce.order.key"), 14 + Ui.capWidth(font, cap), y + 5, Ui.text(Game.bright(), a));
        }
    }

    private void row(GuiGraphics g, Font font, FightPayloads.Beside b, int y) {
        int x = 5;
        Game.slip(g, x, y, x + W, y + H, 1);
        ResourceLocation face = npcs.skinOf(b.entity());
        float dim = b.down() > 0 ? 0.45f : 1;
        Game.portrait(g, x + 12, y + 9, 16, 1);
        if (face != null) Faces.draw(g, face, x + 12, y + 9, 16, dim);
        else Sign.NPC.at(g, x + 20, y + 17, 1);
        String name = b.name().map(locale::text).orElse("");
        Game.words(g, font, Ui.fit(font, name, W - 58), x + 34, y + 9, Ui.text(Game.text(), dim));
        OrderWheel.sign(b.order()).draw(g, x + W - 20, y + 8, 1);
        // who lies gets up when it is full
        float part = b.down() > 0 ? 1 - b.down() : b.part();
        int c = b.down() > 0 ? 0xFF9A8E8A : part < 0.35f ? 0xFFD8404A : 0xFF6CB84A;
        Game.bar(g, x + 34, y + 19, x + W - 11, y + 24, part, c, 1);
    }
}
