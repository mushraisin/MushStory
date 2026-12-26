package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** What a skill is and what each kind of memory makes of it (D109). */
final class GrowCard {
    private GrowCard() {}

    static ItemStack item(JsonObject kind) {
        return new ItemStack(BuiltInRegistries.ITEM.get(
                ResourceLocation.parse(GrowLook.string(kind, "item", "minecraft:amethyst_shard"))));
    }

    /** At half its size. */
    static void sign(GuiGraphics g, JsonObject kind, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.renderItem(item(kind), 0, 0);
        g.pose().popPose();
    }

    /** "+2 hearts": what so much of a gift is. */
    static String gift(String what, double much) {
        String n = (much < 0 ? "-" : "+")
                + (Math.abs(much % 1) < 1e-6
                        ? String.valueOf(Math.abs((long) much))
                        : String.format(Locale.ROOT, "%.1f", Math.abs(much)));
        if (I18n.exists("mce.grow.gift." + what)) return I18n.get("mce.grow.gift." + what, n);
        var id = ResourceLocation.tryParse(what);
        var a = id == null ? null : BuiltInRegistries.ATTRIBUTE.get(id);
        return (a == null ? what : I18n.get(a.getDescriptionId())) + " " + n;
    }

    /** One memory in a skill, or the place for it. */
    static void pip(GuiGraphics g, GrowLook all, String kind, int x, int y, int size, float alpha) {
        int c = kind.isEmpty() ? 0x1C2B50 : all.color(kind);
        g.fill(x, y, x + size, y + size, Ui.fade(0xFF000000 | GlassPaint.shade(c, kind.isEmpty() ? 1.9 : 0.45), alpha));
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, Ui.fade(0xFF000000 | c, alpha));
        if (!kind.isEmpty()) g.fill(x + 1, y + 1, x + size - 1, y + 2, Ui.fade(0x80FFFFFF, alpha));
    }

    /** One line of what a skill gives; a pair has two signs. */
    private record Row(List<FormattedCharSequence> words, List<JsonObject> kinds, int color, boolean would) {
        int high() {
            return words.size() * 10 + 3;
        }

        int in() {
            return kinds.isEmpty() ? 0 : 22;
        }
    }

    private static List<Row> now(GrowLook all, Font font, int room) {
        List<Row> out = new ArrayList<>();
        Map<String, Double> now = new LinkedHashMap<>();
        for (int s = 0; s < all.skills(); s++)
            for (JsonObject gift : all.gives(s)) {
                double many = all.times(s, gift);
                if (many > 0) now.merge(gift.get("what").getAsString(), many * much(gift), Double::sum);
            }
        now.forEach((what, much) ->
                out.add(new Row(font.split(Component.literal(gift(what, much)), room), List.of(), 0xFFE4EEFF, false)));
        return out.size() > 12 ? out.subList(0, 12) : out;
    }

    private static List<Row> rows(GrowLook all, int skill, String held, Font font, int room) {
        List<Row> out = new ArrayList<>();
        for (JsonObject gift : all.gives(skill)) {
            String kind = GrowLook.string(gift, "kind", ""), with = GrowLook.string(gift, "with", "");
            double many = all.times(skill, gift);
            boolean would = held != null && many == 0 && would(all, skill, held, kind, with);
            int c = many == 0 && !would
                    ? 0xFF7F8DAE
                    : kind.isEmpty() ? 0xFFFFFFFF : 0xFF000000 | GlassPaint.tone(all.color(kind), 0.76);
            List<JsonObject> signs = new ArrayList<>();
            if (!kind.isEmpty()) signs.add(all.kind(kind));
            if (!with.isEmpty()) signs.add(all.kind(with));
            String s = gift(gift.get("what").getAsString(), much(gift) * (many == 0 ? 1 : many));
            out.add(new Row(font.split(Component.literal(s), room - (signs.isEmpty() ? 0 : 22)), signs, c, would));
        }
        return out;
    }

    /** Whether a memory of this kind would bring it. */
    private static boolean would(GrowLook all, int skill, String held, String kind, String with) {
        if (with.isEmpty()) return kind.isEmpty() || kind.equals(held);
        String other = held.equals(kind) ? with : held.equals(with) ? kind : null;
        for (int i = 0; other != null && i < all.holds(skill); i++)
            if (all.kindIn(skill, i).equals(other)) return true;
        return false;
    }

    private static double much(JsonObject gift) {
        return gift.has("much") ? gift.get("much").getAsDouble() : 10;
    }

    /** What becomes a memory: by kinds, with how far each is. */
    static void deeds(GuiGraphics g, GrowLook all, int x0, int middle, int room, float scale, float alpha) {
        Font font = Minecraft.getInstance().font;
        int h = 20 + all.doing.size() * 11, y = 18;
        g.pose().pushPose();
        g.pose().translate(x0, Math.max(8, middle - h * scale / 2), 0);
        g.pose().scale(scale, scale, 1);
        head(g, font, I18n.get("mce.play.skills.deeds"), room, alpha);
        for (JsonObject d : all.doing) {
            String kind = d.get("kind").getAsString(),
                    name = all.text(d.get("name").getAsString());
            int done = d.get("done").getAsInt(), of = d.get("of").getAsInt();
            boolean has = all.memories.stream()
                    .anyMatch(m -> m.text.equals(d.get("name").getAsString()));
            String many = Math.min(done, of) + "/" + of;
            if (alpha > 0.5f) sign(g, all.kind(kind), 0, y);
            int c = has ? 0xFF000000 | GlassPaint.tone(all.color(kind), 0.76) : 0xFFB7C8EC;
            int w = Ui.ink(font, many);
            Game.words(g, font, Ui.fit(font, name, room - w - 18), 12, y, Ui.text(c, alpha));
            Game.words(g, font, many, room - w, y, Ui.text(done > 0 ? 0xFFE4EEFF : 0xFF7F8DAE, alpha));
            y += 11;
        }
        g.flush();
        g.pose().popPose();
    }

    private static void head(GuiGraphics g, Font font, String name, int room, float alpha) {
        Game.words(g, font, Ui.fit(font, name, room), 0, 0, Ui.text(0xFFFFFFFF, alpha));
        g.fill(0, 11, Ui.ink(font, name), 12, Ui.fade(0xFF6EA8FF, alpha));
    }

    /**
     * Words that stand in the dark beside the glass.
     *
     * @param skill which one, -1: what this window is for and what all skills give now
     * @param held the kind of the memory in the hand
     * @param words of the memory the mouse is over
     * @param room how wide, in dots of the letters; one of them is {@code scale} large
     */
    static void draw(
            GuiGraphics g,
            GrowLook all,
            int skill,
            String held,
            String words,
            int x0,
            int middle,
            int room,
            float scale,
            float alpha) {
        Font font = Minecraft.getInstance().font;
        JsonObject s = skill < 0 ? null : all.skill(skill);
        String name =
                s == null ? I18n.get("mce.play.skills") : all.text(s.get("name").getAsString());
        String about = s == null
                ? I18n.get(all.memories.isEmpty() ? "mce.play.skills.none" : "mce.play.skills.how")
                : s.has("about") ? all.text(s.get("about").getAsString()) : "";
        if (s != null && !words.isEmpty()) about = "";
        List<FormattedCharSequence> text = about.isEmpty() ? List.of() : font.split(Component.literal(about), room);
        List<FormattedCharSequence> said = words.isEmpty() ? List.of() : font.split(Component.literal(words), room - 8);
        if (said.size() > 3) said = said.subList(0, 3);
        List<Row> rows = s == null ? now(all, font, room) : rows(all, skill, held, font, room);
        int h = 20 + (s == null ? 0 : 13) + text.size() * 11 + (said.isEmpty() ? 0 : said.size() * 11 + 10);
        for (Row r : rows) h += r.high();
        if (!rows.isEmpty()) h += s == null ? 22 : 8;
        if (scale > 1 && h * scale > middle * 2 - 14) { // a long list is written smaller
            draw(g, all, skill, held, words, x0, middle, (int) (room * scale), 1, alpha);
            return;
        }
        if (h * scale > middle * 2 - 16 && s == null && !rows.isEmpty()) { // who has memories knows what to do with them
            h -= text.size() * 11;
            text = List.of();
        }
        g.pose().pushPose();
        g.pose().translate(x0, Math.max(8, middle - h * scale / 2), 0);
        g.pose().scale(scale, scale, 1);
        int y = 0;
        head(g, font, name, room, alpha);
        y += 18;
        if (s != null) {
            for (int i = 0; i < all.holds(skill); i++) pip(g, all, all.kindIn(skill, i), i * 11, y, 8, alpha);
            y += 14;
        }
        for (var r : text) {
            Game.words(g, font, r, 0, y, Ui.text(0xFFB7C8EC, alpha));
            y += 11;
        }
        if (!rows.isEmpty()) y += 8;
        if (s == null && !rows.isEmpty()) {
            Game.words(g, font, I18n.get("mce.play.skills.now"), 0, y, Ui.text(0xFF7F9AD0, alpha));
            y += 14;
        }
        for (Row r : rows) {
            if (r.would)
                for (int i = 0; i < 20; i++)
                    g.fill(
                            -5 + (room + 5) * i / 20,
                            y - 3,
                            -5 + (room + 5) * (i + 1) / 20,
                            y + r.high() - 4,
                            Ui.fade(r.color, alpha * 0.3f * (1 - i / 20f)));
            for (int i = 0; i < r.kinds.size() && alpha > 0.5f; i++)
                sign(g, r.kinds.get(i), r.kinds.size() == 1 ? 11 : i * 11, y);
            for (var w : r.words) {
                Game.words(g, font, w, r.in(), y, Ui.text(r.color, alpha));
                y += 10;
            }
            y += 3;
        }
        if (!said.isEmpty()) {
            y += 6;
            g.fill(0, y - 1, 2, y + said.size() * 11 - 2, Ui.fade(0xFFE8C27A, alpha));
            for (var r : said) {
                Game.words(g, font, r, 8, y, Ui.text(0xFFF2DDB0, alpha));
                y += 11;
            }
        }
        g.flush();
        g.pose().popPose();
    }
}
