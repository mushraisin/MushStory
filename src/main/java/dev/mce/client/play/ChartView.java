package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** The maps the player has (D106): keeps what the server tells and opens {@link ChartScreen}. */
final class ChartView extends PlayView {
    static final ResourceLocation ITEM = ResourceLocation.fromNamespaceAndPath("mce", "map");
    private static final int NEWS = 110, HELD = 6;

    record Place(String id, String name, String about, String icon, boolean travel, Vec3 at) {}

    /** Somebody else who plays. */
    record Other(String id, String name, Vec3 at) {}

    static final class Chart {
        String name, look, world;
        List<Place> places = List.of();
        List<Other> others = List.of();
        ChartLand land;
        /** Where the known land ends in the world: west, north, east, south; null when only one part of it is shown. */
        int[] edges;
    }

    final PlayTools tools;
    final KeyMapping key;
    private final KeyHints hints;
    private final Map<String, Chart> all = new LinkedHashMap<>();
    private String news = "";
    private int newsAge, black;
    private float veil;

    ChartView(PlayTools tools, KeyMapping key, KeyHints hints, IEventBus modBus) {
        this.tools = tools;
        this.key = key;
        this.hints = hints;
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                for (String name : new String[] {"map", "land"})
                    e.registerShader(
                            new ShaderInstance(
                                    e.getResourceProvider(),
                                    ResourceLocation.fromNamespaceAndPath("mce", name),
                                    DefaultVertexFormat.BLOCK),
                            s -> {});
            } catch (IOException x) {
                // the land is not drawn then
            }
        });
    }

    private static String word(JsonObject o, String field, String other) {
        return o.has(field) ? o.get(field).getAsString() : other;
    }

    @Override
    void on(JsonObject o) {
        String name = word(o, "name", "map");
        if (o.has("only")) {
            Chart c = all.get(name);
            if (c != null) answer(c, o);
            return;
        }
        if (o.has("on") && !o.get("on").getAsBoolean()) {
            off(o);
            return;
        }
        Chart c = all.get(name);
        if (c == null) {
            all.put(name, c = new Chart());
            if (!o.has("quiet")) hints.show(key, "mce.play.map.key");
        }
        c.name = name;
        c.look = word(o, "look", "mist");
        c.world = word(o, "world", "");
        List<Place> places = new ArrayList<>();
        o.getAsJsonArray("places").forEach(e -> {
            JsonObject p = e.getAsJsonObject();
            String about = word(p, "about", "");
            places.add(new Place(
                    p.get("id").getAsString(),
                    tools.text().apply(p.get("name").getAsString()),
                    about.isEmpty() ? "" : tools.text().apply(about),
                    word(p, "icon", ""),
                    p.get("travel").getAsBoolean(),
                    vec(p.getAsJsonArray("at"))));
        });
        c.places = places;
        String fresh = word(o, "news", "");
        for (Place p : places)
            if (p.id.equals(fresh)) {
                news = p.name;
                newsAge = 0;
                MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, 0.8f);
            }
        if (screen() != null) screen().fresh(c);
        if (o.has("open")) open(c, o.get("open").getAsString());
    }

    private void answer(Chart c, JsonObject o) {
        if (o.has("land") && screen() != null && screen().chart == c)
            screen().roam.told(o);
        if (o.has("who")) {
            List<Other> who = new ArrayList<>();
            o.getAsJsonArray("who").forEach(e -> {
                JsonObject p = e.getAsJsonObject();
                who.add(new Other(word(p, "id", ""), word(p, "name", ""), vec(p.getAsJsonArray("at"))));
            });
            c.others = who;
        }
        if (o.has("no") && screen() != null) screen().refused(o.get("no").getAsString());
        if (o.has("trip") && screen() != null)
            screen().trip(
                            o.get("trip").getAsString(),
                            o.get("ticks").getAsInt(),
                            o.get("time").getAsLong());
        if (o.has("came")) {
            veil = 1;
            black = HELD;
            if (screen() != null) Minecraft.getInstance().setScreen(null);
        }
    }

    private static ChartScreen screen() {
        return Minecraft.getInstance().screen instanceof ChartScreen s ? s : null;
    }

    @Override
    void off(JsonObject o) {
        all.remove(o.get("name").getAsString());
        if (screen() != null) Minecraft.getInstance().setScreen(null);
    }

    @Override
    void reset() {
        all.clear();
        news = "";
        veil = 0;
    }

    /** @param at the place it opens at, or "" */
    private void open(Chart c, String at) {
        Minecraft.getInstance().setScreen(new ChartScreen(this, c, at));
        MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.8f);
    }

    static void ask(Chart c, String what, String value) {
        JsonObject o = new JsonObject();
        o.addProperty("name", c.name);
        o.addProperty(what, value);
        send("map", o);
    }

    /** That of the world the player is in, or the first one. */
    private void open() {
        if (all.isEmpty()) return;
        String here = Minecraft.getInstance().level.dimension().location().toString();
        open(
                all.values().stream()
                        .filter(c -> c.world.equals(here))
                        .min(java.util.Comparator.comparing(c -> c.places.isEmpty())) // that of a story first
                        .orElse(all.values().iterator().next()),
                "");
    }

    /** The map after this one, or null when there is only one. */
    Chart next(Chart now) {
        List<Chart> list = List.copyOf(all.values());
        return list.size() < 2 ? null : list.get((list.indexOf(now) + 1) % list.size());
    }

    void turn(Chart to) {
        open(to, "");
    }

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isUseItem() || e.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack held = Minecraft.getInstance().player.getMainHandItem();
        if (!BuiltInRegistries.ITEM.getKey(held.getItem()).equals(ITEM)) return;
        e.setSwingHand(false);
        e.setCanceled(true);
        open();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        while (key.consumeClick()) if (free) open();
        if (black > 0) black--;
        else veil = Math.max(0, veil - 0.055f);
        if (!news.isEmpty() && ++newsAge > NEWS) news = "";
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (veil > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF02040A, Ui.settle(veil)));
        Minecraft mc = Minecraft.getInstance();
        if (news.isEmpty() || newsAge == 0 || mc.screen != null) return;
        float t = newsAge + partial, alpha = Math.clamp(Math.min(t / 8, (NEWS - t) / 12), 0f, 1f);
        String head = I18n.get("mce.play.map.found"), cap = Keys.label(key), does = I18n.get("mce.play.map.key");
        int keys = Ui.capWidth(mc.font, cap) + 5 + Ui.ink(mc.font, does);
        int inner = Math.max(Math.max(Ui.ink(mc.font, news), Ui.ink(mc.font, head)), keys);
        int w = 58 + inner + 14, h = 60, y = g.guiHeight() - h - 34;
        int x = g.guiWidth() - w - 10 + Math.round((1 - Ui.settle(Math.min(1, t / 8))) * 20);
        FarLook.glow(g, x + 32, y + h / 2, 46, 0xFF5C9CF0, alpha * 0.6f);
        Game.panel(g, x, y, x + w, y + h, alpha);
        g.pose().pushPose();
        g.pose().translate(x + 13, y + 14, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(ITEM)), 0, 0);
        g.pose().popPose();
        Game.words(g, mc.font, head, x + 56, y + 12, Ui.text(Game.soft(), alpha));
        Game.words(g, mc.font, news, x + 56, y + 23, Ui.text(Game.bright(), alpha));
        int end = x + 56 + Game.chip(g, mc.font, cap, x + 56, y + 38, alpha) + 5;
        Game.words(g, mc.font, does, end, y + 38, Ui.text(Game.text(), alpha));
    }
}
