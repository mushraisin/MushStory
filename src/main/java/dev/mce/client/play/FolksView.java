package dev.mce.client.play;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Pennant;
import dev.mce.client.ui.Ui;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What those who belong together think of the player (D281): the news about it, and all of it for the journal. */
public final class FolksView extends PlayView {
    private static final int LONG = 100, TURN = 22, MOVES = 16;
    public static final int USUAL = 0x4F7A57;

    /** @param from where each step begins, 0 to 100 @param members those the player knows by name */
    public record Folk(
            String name, String about, String step, int color, ItemStack item, double much, double was, List<Double> from, List<Member> members) {

        /** A bar with a mark where each step begins. */
        public void bar(GuiGraphics g, int x0, int x1, int y, double now, float alpha) {
            int c = now < 30 ? Game.bad() : now < 65 ? Game.gold() : Game.good();
            Game.bar(g, x0, y, x1, y + 7, (float) now / 100, c, alpha);
            for (double f : from) {
                if (f <= 0 || f >= 100) continue;
                int x = x0 + 1 + (int) Math.round((x1 - x0 - 2) * f / 100);
                g.fill(x, y + 1, x + 1, y + 6, Ui.fade(0xFF14100C, alpha * 0.8f));
            }
        }
    }

    /** @param face their skin, null while it is not there */
    public record Member(String name, Supplier<ResourceLocation> face) {}

    private final PlayTools tools;
    private final Deque<Folk> news = new ArrayDeque<>();
    private final Deque<Boolean> others = new ArrayDeque<>();
    private List<Folk> all = List.of();
    private int age;

    FolksView(PlayTools tools) {
        this.tools = tools;
    }

    /** For the journal. */
    public List<Folk> all() {
        return all;
    }

    private Folk read(JsonObject o) {
        ItemStack item = o.has("item")
                ? new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(o.get("item").getAsString())))
                : new ItemStack(Items.BREAD);
        List<Double> from = new ArrayList<>();
        o.getAsJsonArray("from").forEach(e -> from.add(e.getAsDouble()));
        List<Member> members = new ArrayList<>();
        if (o.has("members"))
            for (JsonElement e : o.getAsJsonArray("members")) {
                JsonObject m = e.getAsJsonObject();
                String skin = m.has("skin") ? m.get("skin").getAsString() : "";
                members.add(new Member(
                        tools.text().apply(m.get("name").getAsString()),
                        () -> skin.isEmpty() ? null : tools.talks().faces().texture(skin)));
            }
        double much = o.get("much").getAsDouble();
        return new Folk(
                tools.text().apply(o.get("name").getAsString()),
                o.has("about") ? tools.text().apply(o.get("about").getAsString()) : "",
                tools.text().apply(o.get("step").getAsString()),
                o.has("color") ? o.get("color").getAsInt() : USUAL,
                item,
                much,
                o.has("was") ? o.get("was").getAsDouble() : much,
                from,
                members);
    }

    @Override
    void on(JsonObject o) {
        if (o.has("all")) {
            List<Folk> now = new ArrayList<>();
            o.getAsJsonArray("all").forEach(e -> now.add(read(e.getAsJsonObject())));
            all = now;
            return;
        }
        Folk f = read(o);
        if (f.was == f.much && !o.has("show")) return;
        if (news.isEmpty()) age = 0;
        if (news.size() > 4) return;
        news.add(f);
        others.add(o.get("other").getAsBoolean());
    }

    @Override
    void off(JsonObject o) {}

    @Override
    void reset() {
        news.clear();
        others.clear();
        all = List.of();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (news.isEmpty() || !free && age == 0) return; // after the talk
        Folk n = news.peek();
        age++;
        if (age == TURN && n.much != n.was)
            MceSounds.play(n.much > n.was ? SoundEvents.NOTE_BLOCK_CHIME.value() : SoundEvents.NOTE_BLOCK_BASS.value(), n.much > n.was ? 1.1f : 0.7f, 0.6f);
        if (age < LONG) return;
        news.remove();
        others.remove();
        age = 0;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (news.isEmpty() || age == 0) return;
        Folk n = news.peek();
        float t = age + partial, alpha = Math.min(1, Math.min(t, LONG - t) / 9f);
        var font = Minecraft.getInstance().font;
        boolean up = n.much > n.was, same = n.much == n.was;
        String how = same || others.peek() ? n.step : I18n.get(up ? "mce.play.standing.up" : "mce.play.standing.down");
        int words = Math.max(110, Math.max(Ui.ink(font, n.name), Ui.ink(font, how)));
        int w = 10 + Pennant.WIDE + 10 + words + 12, h = Pennant.HIGH + 12, x = (g.guiWidth() - w) / 2, y = Game.under(w, 14);
        Game.panel(g, x, y, x + w, y + h, alpha);
        Pennant.draw(g, x + 10, y + 6, n.color, n.item, alpha);
        int left = x + 20 + Pennant.WIDE;
        Game.words(g, font, n.name, left, y + 8, Ui.text(Game.bright(), alpha));
        double now = Mth.lerp(Mth.clamp((t - TURN) / MOVES, 0, 1), n.was, n.much);
        n.bar(g, left, left + words, y + 20, now, alpha);
        if (!same && t < TURN + MOVES + 20) { // what came or went is seen for a moment
            int a = left + 1 + (int) Math.round((words - 2) * Math.min(n.was, n.much) / 100), b = left + 1 + (int) Math.round((words - 2) * Math.max(n.was, n.much) / 100);
            float flash = Mth.clamp((TURN + MOVES + 20 - t) / 20f, 0, 1) * alpha;
            g.fill(a, y + 21, b, y + 26, Ui.fade(up ? 0xFFFFF0C0 : 0xFFE06050, flash * 0.5f));
        }
        int color = same ? Game.muted() : up ? Game.good() : Game.bad();
        Game.words(g, font, how, left, y + 31, Ui.text(color, alpha));
    }
}
