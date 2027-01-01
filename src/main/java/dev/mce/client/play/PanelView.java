package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.PanelDef;
import dev.mce.data.model.PanelDef.Hides;
import dev.mce.data.model.Show;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.lwjgl.glfw.GLFW;

/** The panels of authors on the screen, and the keys they have given a meaning (D236). */
final class PanelView extends PlayView {
    private static final Map<Hides, Set<ResourceLocation>> LAYERS = Map.of(
            Hides.HOTBAR, Set.of(VanillaGuiLayers.HOTBAR, VanillaGuiLayers.SELECTED_ITEM_NAME),
            Hides.HEALTH, Set.of(VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.VEHICLE_HEALTH),
            Hides.FOOD, Set.of(VanillaGuiLayers.FOOD_LEVEL),
            Hides.ARMOR, Set.of(VanillaGuiLayers.ARMOR_LEVEL),
            Hides.AIR, Set.of(VanillaGuiLayers.AIR_LEVEL),
            Hides.XP, Set.of(VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.JUMP_METER),
            Hides.CROSSHAIR, Set.of(VanillaGuiLayers.CROSSHAIR),
            Hides.EFFECTS, Set.of(VanillaGuiLayers.EFFECTS));

    /** One that is there now. */
    static final class Live {
        final String name;
        PanelDef def;
        boolean shown;
        final Set<Integer> gone = new HashSet<>();
        private JsonObject of = new JsonObject();
        /** How full the bars are drawn; they run after their numbers. */
        private float[] full = {};

        private Live(String name) {
            this.name = name;
        }

        private void news(JsonObject o) {
            shown = o.get("shown").getAsBoolean();
            of = o.getAsJsonObject("of");
            gone.clear();
            o.getAsJsonArray("gone").forEach(e -> gone.add(e.getAsInt()));
        }

        void draw(GuiGraphics g, PanelPaint.Source from, int hot) {
            if (full.length != def.parts().size()) {
                full = new float[def.parts().size()];
                for (int i = 0; i < full.length; i++) full[i] = PanelPaint.full(def.parts().get(i), from);
            }
            float step = Math.min(1, Minecraft.getInstance().getTimer().getRealtimeDeltaTicks() * 0.35f);
            for (int i = 0; i < full.length; i++) {
                if (gone.contains(i)) continue;
                PanelDef.Part p = def.parts().get(i);
                full[i] += (PanelPaint.full(p, from) - full[i]) * step;
                PanelPaint.draw(g, p, g.guiWidth(), g.guiHeight(), from, full[i], i == hot);
            }
        }
    }

    private final PlayTools tools;
    private final Map<String, Live> all = new LinkedHashMap<>();
    private final Set<String> keys = new HashSet<>();

    PanelView(PlayTools tools) {
        this.tools = tools;
    }

    void listen(IEventBus bus) {
        bus.addListener(InputEvent.Key.class, e -> {
            if (e.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().screen == null) pressed(name(e.getKey(), e.getScanCode()));
        });
        bus.addListener(EventPriority.HIGH, ScreenEvent.Opening.class, e -> {
            LocalPlayer p = Minecraft.getInstance().player;
            if (!(e.getNewScreen() instanceof InventoryScreen) || p == null || p.isCreative()) return;
            if (!keys.contains(PanelDef.INVENTORY)) return;
            e.setCanceled(true);
            pressed(PanelDef.INVENTORY);
        });
    }

    /** As it is written in a story: {@code r}, {@code f6}, {@code left.shift}. */
    static String name(int key, int scan) {
        String s = InputConstants.getKey(key, scan).getName();
        return s.startsWith("key.keyboard.") ? s.substring("key.keyboard.".length()) : s;
    }

    private void pressed(String key) {
        if (!keys.contains(key)) return;
        JsonObject o = new JsonObject();
        o.addProperty("key", key);
        send("keys", o);
    }

    /** Listens to the keys the server has named. */
    PlayView keys() {
        return new PlayView() {
            @Override
            void on(JsonObject o) {
                keys.clear();
                o.getAsJsonArray("keys").forEach(k -> keys.add(k.getAsString()));
            }

            @Override
            void off(JsonObject o) {
                keys.clear();
            }

            @Override
            void reset() {
                keys.clear();
            }
        };
    }

    @Override
    void on(JsonObject o) {
        String name = o.get("name").getAsString();
        if (o.has("def")) {
            var def = PanelDef.CODEC.parse(JsonOps.INSTANCE, o.get("def")).result();
            if (def.isEmpty()) return;
            Live l = all.computeIfAbsent(name, Live::new); // an open window stays open while its author changes it
            l.def = def.get();
            l.full = new float[0];
        }
        Live l = all.get(name);
        if (l != null && o.has("news")) l.news(o.getAsJsonObject("news"));
    }

    @Override
    void off(JsonObject o) {
        Live l = all.remove(o.get("name").getAsString());
        if (l != null && Minecraft.getInstance().screen instanceof PanelScreen s && s.of == l) s.shut();
    }

    @Override
    void reset() {
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (!free) return;
        for (Live l : all.values()) {
            if (!l.def.window() || !l.shown) continue;
            Minecraft.getInstance().setScreen(new PanelScreen(l, source(l)));
            return;
        }
    }

    boolean hides(Hides what) {
        for (Live l : all.values()) if (l.shown && l.def.hides().contains(what)) return true;
        return false;
    }

    /** The belt without what the panels show themselves. */
    Show.Belt less(Show.Belt b) {
        if (all.isEmpty()) return b;
        return new Show.Belt(
                b.look(),
                b.health() && !hides(Hides.HEALTH),
                b.food() && !hides(Hides.FOOD),
                b.items() && !hides(Hides.HOTBAR),
                b.level() && !hides(Hides.XP),
                b.quiet());
    }

    void onLayer(RenderGuiLayerEvent.Pre e) {
        if (all.isEmpty()) return;
        LAYERS.forEach((what, layers) -> {
            if (layers.contains(e.getName()) && hides(what)) e.setCanceled(true);
        });
    }

    @Override
    void render(GuiGraphics g, float partial) {
        for (Live l : all.values()) if (l.shown && !l.def.window()) l.draw(g, source(l), -1);
    }

    private PanelPaint.Source source(Live l) {
        return new Own(l, tools.text());
    }

    /** What the player has, and what the server has told. */
    private record Own(Live live, UnaryOperator<String> text) implements PanelPaint.Source {
        private static LocalPlayer me() {
            return Minecraft.getInstance().player;
        }

        @Override
        public Object of(String source, PanelDef.Part part) {
            LocalPlayer p = me();
            return switch (source) {
                case "health" -> (double) p.getHealth() + p.getAbsorptionAmount();
                case "food" -> (double) p.getFoodData().getFoodLevel();
                case "armor" -> (double) p.getArmorValue();
                case "air" -> Math.max(0.0, p.getAirSupply() / 20.0);
                case "xp" -> p.experienceProgress * 100.0;
                case "level" -> (double) p.experienceLevel;
                case "chosen" -> p.getInventory().selected + 1.0;
                case "items" -> (double) part.item().map(i -> p.getInventory().countItem(BuiltInRegistries.ITEM.get(i))).orElse(0);
                default -> {
                    if (!live.of.has(source)) yield null;
                    var v = live.of.getAsJsonPrimitive(source);
                    yield v.isNumber() ? (Object) v.getAsDouble() : v.getAsString();
                }
            };
        }

        @Override
        public double most(String source) {
            return switch (source) {
                case "health" -> me().getMaxHealth();
                case "food", "armor" -> 20;
                case "air" -> me().getMaxAirSupply() / 20.0;
                case "chosen" -> 9;
                case "hour" -> 24;
                default -> 100;
            };
        }

        @Override
        public ItemStack slot(int slot) {
            return slot < 0 ? me().getMainHandItem() : me().getInventory().getItem(slot);
        }

        @Override
        public boolean chosen(int slot) {
            return slot >= 0 && slot < 9 && me().getInventory().selected == slot;
        }
    }

    static void closed(Live l) {
        JsonObject o = new JsonObject();
        o.addProperty("name", l.name);
        send("panel", o);
    }

    static void clicked(Live l, int part) {
        JsonObject o = new JsonObject();
        o.addProperty("name", l.name);
        o.addProperty("click", part);
        send("panel", o);
    }

    /** For self-tests. */
    String describe() {
        JsonArray a = new JsonArray();
        all.values().stream().filter(l -> l.shown).forEach(l -> a.add(l.name));
        return a.isEmpty() ? "" : " panels " + a;
    }
}
