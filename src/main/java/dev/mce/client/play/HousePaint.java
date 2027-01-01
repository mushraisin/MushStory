package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The plates of {@link HouseScreen}, lit by the lamps of the house. */
final class HousePaint {
    // as in tools/make_house.py and tools/make_realms.py
    private static final int SLIP = 400, SLIP_H = 24, TAB = 300, TAB_H = 26, TAG = 100, TAG_H = 13, NAME = 400, NAME_H = 30, GO = 220, GO_H = 30;

    private final LitPaint.Place place;
    private final Font font;
    private final String style;
    float alpha = 1;

    HousePaint(LitPaint.Place place, Font font, String style) {
        this.place = place;
        this.font = font;
        boolean own = !style.isEmpty() && there("textures/gui/house/" + style + "/slip0.png") && there("textures/gui/realms/" + style + "/crest.png");
        this.style = own ? style + "/" : "";
    }

    private static boolean there(String path) {
        return Minecraft.getInstance().getResourceManager().getResource(HouseScreen.id(path)).isPresent();
    }

    private ResourceLocation own(String name) {
        return HouseScreen.id("textures/gui/house/" + style + name + ".png");
    }

    private ResourceLocation old(String name) {
        return HouseScreen.id("textures/gui/realms/" + style + name + ".png");
    }

    private LitPaint p(boolean lit) {
        return new LitPaint(place, lit ? 1.7f : 1.15f);
    }

    int fade(int color) {
        return Ui.fade(color, alpha);
    }

    /** So wide is a plate with these words; always even. */
    int wide(String s, int least) {
        int w = Math.max(least, font.width(s) + 36);
        return w + w % 2;
    }

    /** How wide a small lock is, with the gap after it. */
    static final int LOCK = 14;

    // --- before the house ---

    /** The plate under a room. */
    void door(GuiGraphics g, String name, float cx, float low, int most, boolean shut, boolean lit, boolean now, boolean fresh) {
        String s = Ui.fit(font, name, most - 40);
        int w = Math.min(most, wide(s, 76) + (shut ? 12 : 0)), x = Math.round(cx) - w / 2, y = Math.round(low) - 15;
        w -= w % 2;
        p(lit).strip(g, own(now ? "tab1" : "tab0"), x, y, w, TAB_H, TAB, 2, alpha);
        int group = LOCK + font.width(s), from = Math.round(cx) - group / 2; // the lock and the name stand in the middle together
        if (shut) p(lit).sprite(g, old("pip_lock"), from - 2, y + 5, 13, 13, 0, alpha);
        Game.centered(g, font, s, shut ? from + LOCK + font.width(s) / 2f : cx, y + 9, fade(lit ? 0xFFFFFFFF : shut ? 0xFFB4B6C4 : 0xFFEFEAE0));
        if (fresh && !shut) p(true).sprite(g, old("pip_on"), x + w - 11, y - 4, 13, 13, 0, alpha);
    }

    /** What is said about something; its lower edge is at {@code low}. @param name may be null */
    void said(GuiGraphics g, String name, List<FormattedCharSequence> rows, int cx, int low) {
        int w = name == null ? 120 : Math.max(132, font.width(name) + 56);
        for (var row : rows) w = Math.max(w, font.width(row) + 40);
        w = Math.min(w + w % 2, NAME);
        int x = Mth.clamp(cx - w / 2, 6, Math.max(6, g.guiWidth() - 6 - w)), high = (name == null ? 13 : 26) + 10 * rows.size();
        Game.panel(g, x, low - high, x + w, low, alpha);
        int y = low - high + 8;
        if (name != null) {
            Game.centered(g, font, Ui.fit(font, name, w - 20), x + w / 2f, y, fade(Game.gold()));
            y += 13;
        }
        for (var row : rows) {
            Game.centered(g, font, row, x + w / 2f, y, fade(Game.text()));
            y += 10;
        }
    }

    // --- in a room ---

    /** @return how wide it is */
    int name(GuiGraphics g, String s, String below, int x, int y) {
        String said = below.isEmpty() ? s : s + "  ·  " + below;
        int w = wide(said, 120);
        p(false).strip(g, old("name0"), x, y, w, NAME_H, NAME, 2, alpha);
        int from = x + (w - font.width(said)) / 2;
        g.drawString(font, s, from, y + 11, fade(0xFFF4F0E4));
        if (!below.isEmpty()) g.drawString(font, "  ·  " + below, from + font.width(s), y + 11, fade(Game.soft()));
        return w;
    }

    void tab(GuiGraphics g, String s, int x, int y, int w, boolean on, boolean lit) {
        p(lit || on).strip(g, own(on ? "tab1" : "tab0"), x, y, w, TAB_H, TAB, 2, alpha);
        Game.centered(g, font, s, x + w / 2f, y + 9, fade(on || lit ? 0xFFFFFFFF : 0xFFC4C8D8));
    }

    void go(GuiGraphics g, String s, int x, int y, int w, boolean lit, boolean may) {
        p(lit).strip(g, old(lit ? "go1" : "go0"), x, y, w, GO_H, GO, 2, alpha);
        Game.centered(g, font, s, x + w / 2f, y + 11, fade(lit ? 0xFFFFFFFF : 0xFFDCE4F4));
    }

    void head(GuiGraphics g, String s, int x, int y, int w) {
        g.drawString(font, s, x, y, fade(Game.gold()));
        Game.rule(g, x + font.width(s) + 6, x + w - 8, y + 4, Game.line(), alpha);
    }

    void row(GuiGraphics g, String s, String state, int x, int y, int w, boolean lit, boolean may, int points) {
        p(lit).strip(g, own(lit ? "slip1" : "slip0"), x, y, w, SLIP_H, SLIP, 1, alpha * (may ? 1 : 0.8f));
        int right = x + w - 14 - font.width(state);
        g.drawString(font, state, right, y + 8, fade(may ? Game.gold() : Game.muted()));
        if (points > 0 && may) {
            String n = "+" + points;
            right -= font.width(n) + 18;
            g.drawString(font, n, right, y + 8, fade(Game.soft()));
            sign(g, "points", right + font.width(n) + 2, y + 8);
        }
        g.drawString(font, Ui.fit(font, s, right - x - 22), x + 14, y + 8, fade(lit ? 0xFFFFFFFF : may ? 0xFFE8E4DA : 0xFF9A9CAC));
    }

    // --- prices ---

    /** What is paid with, 8 wide. */
    private void sign(GuiGraphics g, String price, int x, int y) {
        if (price.equals("points")) {
            Game.diamond(g, x + 4, y + 3, 3, Game.gold(), alpha);
            return;
        }
        ItemStack what = price.equals("levels") ? new ItemStack(Items.EXPERIENCE_BOTTLE)
                : new ItemStack(BuiltInRegistries.ITEM.get(HouseScreen.id("fragment")));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.renderItem(what, 0, 0);
        g.pose().popPose();
    }

    /** What the player has to pay with, its right edge at {@code right}. */
    void purse(GuiGraphics g, String price, int has, int right, int y) {
        String s = net.minecraft.client.resources.language.I18n.get("mce.roles.has." + price, has);
        int w = wide(s, 70) + 10;
        p(false).strip(g, own("tab0"), right - w, y, w, TAB_H, TAB, 2, alpha);
        sign(g, price, right - w + 15, y + 9);
        g.drawString(font, s, right - w + 28, y + 9, fade(Game.text()));
    }

    /** What a thing on the shelves costs. */
    void tag(GuiGraphics g, JsonObject s, String price, float cx, float y, boolean lit) {
        int has = s.get("has").getAsInt(), times = s.get("times").getAsInt();
        String may = s.get("may").getAsString();
        boolean done = may.equals("done");
        String words = done ? times > 1 ? String.valueOf(has) : "" : String.valueOf(s.get("cost").getAsInt());
        String count = !done && times > 1 ? has + "/" + times : "";
        int w = done ? Math.max(26, font.width(words) + 24) : font.width(words) + 24 + (count.isEmpty() ? 0 : font.width(count) + 8);
        w += w % 2;
        int x = Math.round(cx) - w / 2, top = Math.round(y);
        p(lit).strip(g, own("tag" + (done ? 2 : may.equals("can") ? 1 : 0)), x, top, w, TAG_H, TAG, 1, alpha * (may.equals("needs") || may.equals("shut") ? 0.75f : 1));
        if (done) {
            Ui.check(g, x + 7 - (words.isEmpty() ? 0 : 2), top + 2, true, fade(0xFFFFFFFF), alpha);
            if (!words.isEmpty()) g.drawString(font, words, x + 17, top + 3, fade(0xFFFFFFFF));
            return;
        }
        int at = x + 6;
        if (!count.isEmpty()) {
            g.drawString(font, count, at, top + 3, fade(Game.soft()));
            at += font.width(count) + 6;
        }
        sign(g, price, at, top + 2);
        g.drawString(font, words, at + 11, top + 3, fade(may.equals("can") ? 0xFFFFFFFF : 0xFFAEB0BE));
    }

    void pips(GuiGraphics g, int of, int at, int cx, int y) {
        for (int i = 0; i < of; i++)
            p(false).sprite(g, old(i == at ? "pip_on" : "pip_off"), cx - of * 7 + i * 14, y, 13, 13, 0, alpha);
    }
}
