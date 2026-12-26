package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Far;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;

/** The radio, the phone and the mirror the player has, and who calls (D105). */
final class FarView extends PlayView {
    private static final int EVERY = 44;

    private record Has(String look, List<FarContact> people, JsonObject log) {}

    private record Rings(String by, String look, FarContact who) {}

    final PlayTools tools;
    private final KeyHints hints;
    private final Map<String, Has> all = new LinkedHashMap<>();
    private final Map<String, Rings> calls = new LinkedHashMap<>();
    private int age;
    /** Where the radio was left. */
    double tuned = Far.LOW + 1;
    /** Goes up when something was said or somebody came. */
    int news;

    FarView(PlayTools tools, KeyHints hints) {
        this.tools = tools;
        this.hints = hints;
    }

    /** The part for the action {@code call}. */
    PlayView calls() {
        return new PlayView() {
            @Override
            void on(JsonObject o) {
                String by = o.has("by") ? o.get("by").getAsString() : "phone";
                if (calls.isEmpty()) age = 0;
                calls.put(by, new Rings(by, look(o), FarContact.of(o, tools.text())));
            }

            @Override
            void off(JsonObject o) {
                calls.remove(o.get("name").getAsString());
                age = 0;
            }

            @Override
            void reset() {
                calls.clear();
            }
        };
    }

    /** Who waits longest. */
    private Rings rings() {
        return calls.isEmpty() ? null : calls.values().iterator().next();
    }

    private static String look(JsonObject o) {
        return o.has("look") ? o.get("look").getAsString() : "";
    }

    @Override
    void on(JsonObject o) {
        String by = o.has("by") ? o.get("by").getAsString() : "radio";
        List<FarContact> people = new ArrayList<>();
        o.getAsJsonArray("people").forEach(p -> people.add(FarContact.of(p.getAsJsonObject(), tools.text())));
        if (!all.containsKey(by)) hints.show(KeyHints.hand(), "mce.play.device." + by);
        all.put(by, new Has(look(o), people, o.getAsJsonObject("log")));
        news++;
    }

    @Override
    void off(JsonObject o) {
        all.remove(o.get("name").getAsString());
    }

    @Override
    void reset() {
        all.clear();
        tuned = Far.LOW + 1;
    }

    List<FarContact> people(String by) {
        return all.containsKey(by) ? all.get(by).people : List.of();
    }

    /** What was said with this one, or null when nothing is kept. */
    List<FarContact.Said> log(String by, String who) {
        return all.containsKey(by) ? FarContact.Said.all(all.get(by).log, who, tools.text()) : null;
    }

    /** Which of them the player holds, or null: it works only in a hand. */
    private static String held() {
        LocalPlayer p = Minecraft.getInstance().player;
        for (ItemStack s : List.of(p.getMainHandItem(), p.getOffhandItem()))
            for (Far.By by : Far.By.values())
                if (BuiltInRegistries.ITEM.getKey(s.getItem()).equals(by.item())) return by.id;
        return null;
    }

    private void open(String by) {
        Rings now = calls.get(by);
        FarContact who = now == null ? null : now.who;
        String look = now == null ? "" : now.look;
        if (look.isEmpty() && all.containsKey(by)) look = all.get(by).look;
        if (now != null) {
            JsonObject o = new JsonObject();
            o.addProperty("take", true);
            o.addProperty("name", by);
            send("call", o);
        }
        Minecraft.getInstance()
                .setScreen(
                        switch (by) {
                            case "phone" -> new PhoneScreen(this, look, who);
                            case "mirror" -> new MirrorScreen(this, look, who);
                            default -> new RadioScreen(this, look, who);
                        });
        MceSounds.play(net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.4f, 0.5f);
    }

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        String by = held();
        if (!e.isUseItem() || by == null) return;
        ResourceLocation thing = Far.By.valueOf(by.toUpperCase(Locale.ROOT)).item();
        if (!BuiltInRegistries.ITEM
                .getKey(Minecraft.getInstance()
                        .player
                        .getItemInHand(e.getHand())
                        .getItem())
                .equals(thing)) return; // the other hand has something to do first
        e.setSwingHand(false);
        e.setCanceled(true);
        open(by);
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (calls.isEmpty() || !free) return;
        if (age++ % EVERY == 0) ring(rings().by);
    }

    private static void ring(String by) {
        switch (by) {
            case "phone" -> MceSounds.play("far_ring", 1, 0.55f);
            case "mirror" -> MceSounds.play(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 0.9f);
            default -> MceSounds.play("far_beep", 1, 0.5f);
        }
    }

    /** In the corner: what it is, who it is and which key answers. */
    @Override
    void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Rings rings = rings();
        if (rings == null || age == 0 || mc.screen != null) return;
        float alpha = Math.min(1, (age + partial) / 8f), t = (age + partial) % EVERY;
        String who = rings.by.equals("radio")
                ? I18n.get("mce.play.far.somebody", String.format(Locale.ROOT, "%.1f", rings.who.at()))
                : rings.who.called();
        boolean ready = rings.by.equals(held());
        KeyMapping key = mc.options.keyUse;
        String does = I18n.get((ready ? "mce.play.far.answer." : "mce.play.far.hold.") + rings.by);
        int cap = ready ? Keys.width(mc.font, key) + 5 : 0,
                inner = Math.max(Ui.ink(mc.font, who), cap + Ui.ink(mc.font, does));
        int w = 58 + inner + 14,
                h = 52,
                x = g.guiWidth() - w - 10 + Math.round((1 - alpha) * 20),
                y = g.guiHeight() - h - 34;
        FarLook.glow(
                g,
                x + 32,
                y + h / 2,
                46,
                rings.by.equals("radio") ? 0xFFE08A30 : 0xFF5C9CF0,
                alpha * (t < 22 ? 0.75f : 0.4f));
        Game.panel(g, x, y, x + w, y + h, alpha);
        int shake = t < 20 ? (int) (t / 1.5f) % 2 * 2 - 1 : 0;
        g.pose().pushPose();
        g.pose().translate(x + 13 + shake, y + 10, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(
                new ItemStack(BuiltInRegistries.ITEM.get(
                        Far.By.valueOf(rings.by.toUpperCase(Locale.ROOT)).item())),
                0,
                0);
        g.pose().popPose();
        Game.words(g, mc.font, who, x + 56, y + 14, Ui.text(Game.bright(), alpha));
        if (ready) Keys.draw(g, mc.font, key, x + 56, y + 30, alpha);
        Game.words(g, mc.font, does, x + 56 + cap, y + 30, Ui.text(ready ? Game.text() : Game.soft(), alpha));
    }
}
