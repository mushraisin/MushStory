package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** The credits (D134): one after another comes to the light of a candle; it burns down meanwhile and goes out at the end. */
final class CandleScreen extends ReelScreen {
    private static final int GO = 24, STAY = 66, OUT = 62, TABLE = 50, DISH = 86, CANDLE = 150;
    /** How much of the candle is seen at the beginning and at the end. */
    private static final int LONG = 92, SHORT = 13;

    private record Line(String role, String name, String text, HeroFigure who) {}

    private final List<Line> lines = new ArrayList<>();
    private boolean smokes;

    CandleScreen(PlayTools tools, JsonObject o, Runnable done) {
        super(Component.translatable("mce.play.credits"), done);
        JsonArray all = o.has("lines") ? o.getAsJsonArray("lines") : new JsonArray();
        float pace = o.has("speed") ? o.get("speed").getAsFloat() : 1;
        for (int i = 0; i < all.size(); i++) {
            JsonObject l = all.get(i).getAsJsonObject();
            String role = text(tools, l, "role"), name = text(tools, l, "name"), text = text(tools, l, "text");
            float begins = stops.isEmpty() ? 0 : end();
            float stays = STAY + Math.min(200, (role.length() + name.length() + text.length()) * 0.8f);
            stops.add(new Stop(i, begins, GO / pace, stays / pace));
            HeroFigure who = !l.has("npc") ? null : figure(tools, l, i);
            lines.add(new Line(role, name, text, who));
        }
        if (stops.isEmpty()) stops.add(new Stop(0, 0, 1, 1));
        MceSounds.play(SoundEvents.FLINTANDSTEEL_USE, 1.1f, 0.4f);
    }

    private static HeroFigure figure(PlayTools tools, JsonObject l, int i) {
        Optional<ResourceLocation> move =
                Optional.ofNullable(l.get("move")).map(m -> ResourceLocation.parse(m.getAsString()));
        return new HeroFigure(
                tools,
                new HeroCard(i, l.get("npc").getAsString(), "", "", move, Optional.empty(), Optional.empty(), null));
    }

    private static String text(PlayTools tools, JsonObject l, String field) {
        return l.has(field) ? tools.text().apply(l.get(field).getAsString()) : "";
    }

    private static ResourceLocation part(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/reel/" + name + ".png");
    }

    @Override
    void sets(int i) {
        if (i > 0) MceSounds.play(SoundEvents.CANDLE_AMBIENT, 0.8f, 1);
    }

    /** A draught bends the flame down, and in the dark somebody else has come. */
    private float burns(int i) {
        Stop s = stops.get(i);
        float comes = Mth.clamp((time - s.begins() - 5) / (s.goes() - 5), 0, 1);
        float goes = i + 1 < stops.size() ? Mth.clamp((s.ends() - time) / 8, 0, 1) : time < end() ? 1 : 0;
        float quiet = 0.95f + 0.05f * Mth.sin(time * 0.37f) * Mth.sin(time * 0.23f + 1);
        return (float) ease(Math.min(comes, goes)) * quiet;
    }

    @Override
    void paint(GuiGraphics g, float dt, int i) {
        float after = time - end();
        if (after >= OUT) {
            onClose();
            return;
        }
        if (after > 0 && !smokes) {
            smokes = true;
            MceSounds.play(SoundEvents.CANDLE_EXTINGUISH, 0.9f, 1);
        }
        float light = burns(i), part = Mth.clamp(time / end(), 0, 1);
        int table = height - TABLE, cx = (int) (width * 0.46), seen = Math.round(Mth.lerp(part, LONG, SHORT));
        int stands = table + 14, wick = stands - 10 - seen;
        var lamp = new FarRoom.Light(cx, wick - 10, width * 0.62, 0.98f, 0.56f, 0.24f).dim(light);
        FarRoom.blocks(g, "dark_oak_planks", 0, 0, width, table, 1.5f, List.of(lamp), 0.8);
        FarLook.glow(g, cx, wick - 10, (int) (height * 0.42), 0xFFFF9A40, light * 0.3f);
        Line l = i < lines.size() ? lines.get(i) : null;
        if (l != null && l.who != null) person(g, l, table, light);
        FarRoom.table(g, "spruce_planks", width, height, table, 1.5f, List.of(lamp));
        candle(g, cx, stands, wick, light, after);
        FarRoom.dust(g, width, height, lamp, 0.8f);
        if (l != null)
            told(
                    g,
                    l,
                    cx + 58,
                    Math.min(1, light * 1.1f) * Mth.clamp((time - stops.get(i).there() + 8) / 10, 0, 1));
        veil(g, Mth.clamp((after - OUT + 14) / 14, 0, 1));
    }

    /** Stands behind the table, lit from the side where the candle is. */
    private void person(GuiGraphics g, Line l, int table, float light) {
        float tall = l.who.tall();
        boolean small = tall < 1.2f; // sits on the table then
        float size = small ? height * 0.42f / Math.max(0.6f, tall) : height * 0.72f / tall * 1.35f;
        double feet = small ? table + 10 : table + size * tall * 0.38;
        var by = new FarRoom.Light(0, 0, 0, 1.12f * light, 0.9f * light, 0.68f * light);
        g.enableScissor(0, 0, width, small ? table + 12 : table);
        FarRoom.stands(g, l.who, width * 0.25, feet, size, -24, by);
        g.pose().pushPose();
        g.pose().translate(0, 0, 160);
        int cell = 3, from = (int) (width * 0.25 - size * 0.62), to = (int) (width * 0.25 + size * 0.62);
        double high = small ? table - size * tall * 0.5 : table - size * 0.35;
        g.drawManaged(() -> {
            for (int y = Math.max(0, (int) (feet - size * 2.2)); y < table; y += cell)
                for (int x = from; x < to; x += cell) { // the far side and the top stay darker
                    double far = Math.hypot((to - x) * 0.95, Math.max(0, high - y) * 0.75) / size;
                    double dark = Math.clamp((far - 0.42) / 0.95, 0, 1);
                    g.fill(x, y, x + cell, Math.min(table, y + cell), Ui.fade(0xFF060202, (float) (0.86 * dark)));
                }
        });
        g.pose().popPose();
        g.disableScissor();
    }

    private void candle(GuiGraphics g, int cx, int stands, int wick, float light, float after) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        RenderSystem.enableBlend();
        FarLook.glow(g, cx - 2, stands + 8, 52, 0xFF000000, 0.55f);
        float dim = after < 0 ? 0.2f + 0.8f * light : 0.34f;
        g.setColor(dim, dim * 0.95f, dim * 0.88f, 1);
        g.enableScissor(0, 0, width, stands);
        g.blit(part("candle"), cx - 15, wick - 6, 0, 0, 30, CANDLE, 30, CANDLE);
        g.disableScissor();
        g.blit(part("dish"), cx - 38, stands - 10, 0, 0, DISH, 34, DISH, 34);
        if (after < 0) {
            int frame = (int) (time / 2.4) % 4, tall = Math.round(30 * (0.34f + 0.66f * Math.min(1, light)));
            g.setColor(1, 1, 1, 1);
            g.enableScissor(0, wick - 30, width, height);
            g.blit(part("flame"), cx - 8, wick - 2 - tall, 16, tall, frame * 16, 0, 16, 30, 64, 30);
            g.disableScissor();
            FarLook.glow(g, cx, wick - 12, 34, 0xFFFFC070, 0.55f * light);
        } else
            for (int k = 0; k < 40; k++) { // a thread of smoke
                float old = after - k * 1.1f;
                if (old < 0) break;
                double x = cx + Math.sin(old * 0.16 + time * 0.05) * old * 0.16;
                int s = 1 + (int) (old / 16);
                g.fill(
                        (int) x,
                        (int) (wick - 5 - old * 1.5),
                        (int) x + s,
                        (int) (wick - 5 - old * 1.5) + s,
                        Ui.fade(0xFFB8B4C0, Mth.clamp(0.7f - old / 80, 0, 1)));
            }
        if (after >= 0 && after < 30) g.fill(cx - 1, wick - 5, cx + 1, wick - 4, Ui.fade(0xFFFF7030, 1 - after / 30));
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    private void told(GuiGraphics g, Line l, int x, float alpha) {
        if (alpha < 0.03f) return;
        int most = width - x - 18, k = 3;
        List<FormattedCharSequence> name = font.split(Component.literal(l.name), most / k);
        if (name.size() > 1 && font.width(l.name) * 2 <= most || name.size() > 2) {
            k = 2;
            name = font.split(Component.literal(l.name), most / k);
        }
        var more = l.text.isEmpty() ? List.<FormattedCharSequence>of() : font.split(Component.literal(l.text), most);
        int tall = (l.role.isEmpty() ? 0 : 16) + name.size() * 10 * k + (more.isEmpty() ? 0 : 8 + more.size() * 12);
        int y = (int) (height * 0.42) - tall / 2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        if (!l.role.isEmpty()) {
            Game.words(g, font, Component.literal(l.role).getVisualOrderText(), x, y, Ui.text(0xFFD9A066, alpha));
            y += 16;
        }
        for (var row : name) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(k, k, 1);
            g.drawString(font, row, 0, 0, Ui.text(0xFFFFEBCB, alpha), true);
            g.pose().popPose();
            y += 10 * k;
        }
        y += 8;
        for (var row : more) {
            Game.words(g, font, row, x, y, Ui.text(0xFFE4CDB4, alpha));
            y += 12;
        }
        g.pose().popPose();
    }

    @Override
    public void removed() {
        super.removed();
        for (Line l : lines) if (l.who != null) l.who.gone();
    }
}
