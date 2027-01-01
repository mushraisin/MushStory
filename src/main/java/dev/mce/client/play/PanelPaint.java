package dev.mce.client.play;

import dev.mce.client.SkinEvent;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Projection;
import dev.mce.data.model.PanelDef;
import dev.mce.data.model.PanelDef.Kind;
import dev.mce.data.model.PanelDef.Part;
import dev.mce.data.model.PanelDef.Way;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** Draws the parts of a panel an author has made (D236); the game and the editor show the same. */
public final class PanelPaint {
    private static final ResourceLocation HEART = ResourceLocation.withDefaultNamespace("textures/gui/sprites/hud/heart/full.png");

    /** Where the numbers come from. */
    public interface Source {
        /** A number, words, or null when nobody knows. */
        Object of(String source, Part part);

        /** What it is when it is full. */
        double most(String source);

        ItemStack slot(int slot);

        boolean chosen(int slot);

        UnaryOperator<String> text();
    }

    private PanelPaint() {}

    /** @param part how much of a bar is full now, from 0 to 1, so that it can run after the number */
    public static void draw(GuiGraphics g, Part p, int wide, int high, Source from, float part, boolean hot) {
        int x = p.left(wide), y = p.top(high), x1 = x + p.width(), y1 = y + p.height();
        String look = !p.look().equals("none") ? p.look() : p.back().isPresent() ? "none" : p.kind() == Kind.SLOT ? "inset" : p.kind() == Kind.BUTTON ? "button" : "none";
        if (p.kind() == Kind.BOX && look.equals("none")) {
            int see = p.most() > 0 ? (int) Math.round(Math.min(p.most(), 100) * 2.55) << 24 : 0xFF000000;
            g.fill(x, y, x1, y1, see | p.back().orElse(0x15161C));
            p.color().ifPresent(c -> frame(g, x, y, x1, y1, 0xFF000000 | c));
            return;
        }
        if (!look.equals("none")) Game.part(g, look.equals("button") && hot ? "button_lit" : look, x, y, x1, y1, 1);
        else if (p.back().isPresent() && p.kind() != Kind.ROW) g.fill(x, y, x1, y1, 0xFF000000 | p.back().get());
        switch (p.kind()) {
            case TEXT -> words(g, p, x, y, from);
            case BAR -> bar(g, p, x, y, x1, y1, part);
            case ROW -> row(g, p, x, y, part);
            case PICTURE -> p.picture().ifPresent(id -> picture(g, id, x, y, p.width(), p.height()));
            case ITEM -> item(g, p, x, y, from);
            case SLOT -> slot(g, p, x, y, x1, y1, from, hot);
            case BUTTON -> button(g, p, x, y, from, hot);
            case BOX -> {}
        }
    }

    private static void frame(GuiGraphics g, int x, int y, int x1, int y1, int c) {
        g.fill(x, y, x1, y + 1, c);
        g.fill(x, y1 - 1, x1, y1, c);
        g.fill(x, y + 1, x + 1, y1 - 1, c);
        g.fill(x1 - 1, y + 1, x1, y1 - 1, c);
    }

    // --- words ---

    /** The words with {@code {0}} replaced by the number, or the number alone. */
    static String said(Part p, Source from) {
        Object v = p.of().map(o -> from.of(o, p)).orElse(null);
        String n = v == null ? "" : v instanceof Double d ? number(p.of().orElse(""), d) : v.toString();
        String s = p.text().map(from.text()).orElse(n);
        return s.replace("{0}", n);
    }

    private static String number(String of, double v) {
        if (of.equals("hour")) return String.format("%d:%02d", (int) v, (int) Math.round((v - Math.floor(v)) * 60) % 60);
        return Math.abs(v - Math.rint(v)) < 0.05 ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    /** From the side of the screen it keeps to; {@code most} times larger than usual. */
    private static void words(GuiGraphics g, Part p, int x, int y, Source from) {
        Font font = Minecraft.getInstance().font;
        float k = p.most() > 0 ? (float) Mth.clamp(p.most(), 0.5, 8) : 1;
        int color = 0xFF000000 | p.color().orElse(p.look().equals("none") ? Game.bright() : Game.text());
        List<FormattedCharSequence> rows = Game.rows(font, said(p, from), Math.max(8, (int) (p.width() / k)), Math.max(1, (int) ((p.height() / k + 2) / 10)));
        g.pose().pushPose();
        g.pose().translate(x, y + Math.max(0, (p.height() - rows.size() * 10 * k + 2 * k) / 2), 0);
        g.pose().scale(k, k, 1);
        for (int i = 0; i < rows.size(); i++) {
            float at = (float) ((p.width() / k - font.width(rows.get(i))) * p.side().x);
            g.drawString(font, rows.get(i), Projection.snap(Math.max(0, at)), i * 10f, color, true);
        }
        g.pose().popPose();
    }

    /** A scissor that also holds where the picture is drawn smaller. */
    private static void clip(GuiGraphics g, int x, int y, int x1, int y1) {
        var m = g.pose().last().pose();
        var a = m.transformPosition(x, y, 0, new org.joml.Vector3f());
        var b = m.transformPosition(x1, y1, 0, new org.joml.Vector3f());
        g.enableScissor(Math.round(a.x), Math.round(a.y), Math.round(b.x), Math.round(b.y));
    }

    // --- numbers ---

    /** How much of it is full, from 0 to 1. */
    public static float full(Part p, Source from) {
        if (p.of().isEmpty()) return 1;
        double most = p.most() > 0 ? p.most() : from.most(p.of().get());
        return from.of(p.of().get(), p) instanceof Double d && most > 0 ? (float) Mth.clamp(d / most, 0, 1) : 0;
    }

    private static void bar(GuiGraphics g, Part p, int x, int y, int x1, int y1, float part) {
        int in = p.look().equals("none") ? 0 : 2, w = x1 - x - 2 * in, h = y1 - y - 2 * in;
        boolean flat = p.way() == Way.RIGHT || p.way() == Way.LEFT;
        int long_ = Math.round((flat ? w : h) * part);
        if (long_ <= 0) return;
        int a = x + in, b = y + in, c = a + w, d = b + h;
        switch (p.way()) {
            case RIGHT -> c = a + long_;
            case LEFT -> a = c - long_;
            case DOWN -> d = b + long_;
            case UP -> b = d - long_;
        }
        if (p.picture().isPresent()) {
            clip(g, a, b, c, d);
            picture(g, p.picture().get(), x + in, y + in, w, h);
            g.disableScissor();
            return;
        }
        int color = 0xFF000000 | p.color().orElse(0xC8443C);
        g.fill(a, b, c, d, color);
        if (d - b > 3) { // a little light above and shade below, as on the things of the game
            g.fill(a, b, c, b + 1, 0x40FFFFFF);
            g.fill(a, d - 1, c, d, 0x40000000);
        }
    }

    /** As many of them as fit, square; the last one may be only partly full. */
    private static void row(GuiGraphics g, Part p, int x, int y, float part) {
        int size = Math.min(p.height(), p.width()), n = Math.max(1, (p.width() + 1) / (size + 1));
        float full = part * n;
        for (int i = 0; i < n; i++) {
            int at = p.way() == Way.LEFT ? x + p.width() - (i + 1) * (size + 1) + 1 : x + i * (size + 1);
            float has = Mth.clamp(full - i, 0, 1);
            if (has < 1) {
                g.setColor(0.22f, 0.22f, 0.26f, 0.8f);
                one(g, p, at, y, size);
                g.setColor(1, 1, 1, 1);
            }
            if (has <= 0) continue;
            int w = Math.max(1, Math.round(size * has)), from = p.way() == Way.LEFT ? at + size - w : at;
            clip(g, from, y, from + w, y + size);
            one(g, p, at, y, size);
            g.disableScissor();
        }
    }

    private static void one(GuiGraphics g, Part p, int x, int y, int size) {
        if (p.item().isPresent()) thing(g, new ItemStack(BuiltInRegistries.ITEM.get(p.item().get())), x, y, size);
        else picture(g, p.picture().orElse(HEART), x, y, size, size);
    }

    // --- things ---

    /** A picture of a story, or a texture of the game or of a mod. */
    static void picture(GuiGraphics g, ResourceLocation id, int x, int y, int w, int h) {
        ResourceLocation t = id.getPath().startsWith("textures/")
                ? id
                : NeoForge.EVENT_BUS.post(new SkinEvent(id.toString())).texture();
        if (t != null) g.blit(t, x, y, w, h, 0, 0, 1, 1, 1, 1);
    }

    private static void thing(GuiGraphics g, ItemStack s, int x, int y, int size) {
        if (s.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size / 16f, size / 16f, 1);
        g.renderItem(s, 0, 0);
        g.pose().popPose();
    }

    private static void item(GuiGraphics g, Part p, int x, int y, Source from) {
        int size = Math.min(p.width(), p.height());
        ItemStack s = p.item().map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i))).orElseGet(() -> from.slot(-1));
        thing(g, s, x + (p.width() - size) / 2, y + (p.height() - size) / 2, size);
        if (p.of().isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        String n = said(p, from);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.drawString(font, n, x + p.width() - font.width(n) + 1, y + p.height() - 8, 0xFF000000 | p.color().orElse(0xFFFFFF), true);
        g.pose().popPose();
    }

    private static void slot(GuiGraphics g, Part p, int x, int y, int x1, int y1, Source from, boolean hot) {
        int size = Math.max(8, Math.min(p.width(), p.height()) - 2);
        ItemStack s = from.slot(p.slot());
        p.picture().ifPresent(id -> picture(g, id, x, y, p.width(), p.height()));
        if (!s.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(x + (p.width() - size) / 2f, y + (p.height() - size) / 2f, 0);
            g.pose().scale(size / 16f, size / 16f, 1);
            g.renderItem(s, 0, 0);
            g.renderItemDecorations(Minecraft.getInstance().font, s, 0, 0);
            g.pose().popPose();
        }
        if (hot) g.fill(x + 1, y + 1, x1 - 1, y1 - 1, 300, 0x50FFFFFF);
        if (from.chosen(p.slot())) frame(g, x - 1, y - 1, x1 + 1, y1 + 1, 0xFF000000 | p.color().orElse(Game.shine()));
    }

    private static void button(GuiGraphics g, Part p, int x, int y, Source from, boolean hot) {
        Font font = Minecraft.getInstance().font;
        String s = said(p, from);
        int icon = p.item().isPresent() || p.picture().isPresent() ? Math.min(16, p.height() - 2) : 0;
        int room = p.width() - 8 - (icon > 0 && !s.isEmpty() ? icon + 3 : icon);
        FormattedCharSequence row = s.isEmpty() ? null : Game.rows(font, s, Math.max(8, room), 1).get(0);
        int w = icon + (row == null ? 0 : font.width(row) + (icon > 0 ? 3 : 0)), at = x + (p.width() - w) / 2;
        if (icon > 0) one(g, p, at, y + (p.height() - icon) / 2, icon);
        if (row != null)
            Game.words(g, font, row, at + (icon > 0 ? icon + 3 : 0), y + (p.height() - 8) / 2, hot ? Game.gold() : p.color().map(c -> 0xFF000000 | c).orElse(Game.text()));
    }
}
