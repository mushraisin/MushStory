package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.MceSounds;
import dev.mce.client.WoundsEvent;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Action;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Wounds;
import dev.mce.data.model.Wounds.Part;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/** What wounds do to the player, and how badly each part is hurt (D96). */
final class WoundsView extends PlayView {
    private static final int HEAD = 0, BODY = 1, ARMS = 2, LEGS = 4;
    /** Of the small figure: left, top, width, height of each part. */
    private static final int[][] SHAPE = {
        {4, 0, 6, 6}, {4, 7, 6, 8}, {0, 7, 3, 8}, {11, 7, 3, 8}, {4, 16, 3, 7}, {7, 16, 3, 7}
    };

    private final PlayTools tools;
    private final FearView fear;
    private final BeltView belt;
    private final KeyMapping key;
    private final KeyHints hints;
    /** The player has been told how wounds are treated. */
    private boolean told;

    private final Map<UUID, WoundsEvent.State> all = new HashMap<>();
    private Wounds rules;
    private int age, fresh, held, heard;
    /** The author looks at it; the window opens by itself. */
    private int tried;

    private final CareStage stage;
    /** What the player is putting on just now. */
    private int part = -1, cloth, much;

    WoundsView(PlayTools tools, FearView fear, BeltView belt, KeyMapping key, KeyHints hints) {
        this.belt = belt;
        this.key = key;
        this.hints = hints;
        this.tools = tools;
        this.fear = fear;
        stage = new CareStage(tools);
        NeoForge.EVENT_BUS.addListener(WoundsEvent.class, e -> {
            var s = all.get(e.player());
            if (s != null) e.answer(part >= 0 && s == mine() ? now(s) : s);
        });
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, this::tremble);
    }

    private WoundsEvent.State now(WoundsEvent.State s) {
        var parts = s.parts().clone();
        parts[part] = parts[part].with(cloth, much);
        return new WoundsEvent.State(parts, s.numb());
    }

    /** @param much 1 to 4: how much of it is on */
    void doing(int part, int cloth, int much) {
        this.part = part;
        this.cloth = cloth;
        this.much = much;
    }

    @Override
    void on(JsonObject o) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        if (!o.has("who")) { // the story has turned wounds off
            if (o.has("type")) off(new JsonObject());
            return;
        }
        UUID who = UUID.fromString(o.get("who").getAsString());
        var parts = new WoundsEvent.Spot[Part.EACH.size()];
        for (int i = 0; i < parts.length; i++) {
            var a = o.getAsJsonArray("parts").get(i).getAsJsonArray();
            parts[i] = new WoundsEvent.Spot(
                    a.get(0).getAsInt(),
                    a.get(1).getAsInt(),
                    a.get(2).getAsInt(),
                    a.get(3).getAsInt(),
                    4,
                    a.get(4).getAsInt(),
                    a.get(5).getAsInt() == 1);
        }
        var was = all.put(who, new WoundsEvent.State(parts, o.get("numb").getAsInt() > 0));
        if (!who.equals(p.getUUID())) return;
        if (o.has("quick")) quick = o.get("quick").getAsDouble();
        heard = age;
        for (int i = 0; i < parts.length; i++)
            if (parts[i].level() > (was == null ? 0 : was.parts()[i].level())) hurt(i);
        if (!o.has("type")) return;
        if (o.has("try")) tried = 50;
        List.of("who", "parts", "numb", "try", "quick").forEach(o::remove);
        Action.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(a -> rules = (Wounds) a);
    }

    /** How many times quicker the hands are by a skill. */
    double quick() {
        return quick;
    }

    private double quick = 1;

    private void hurt(int part) {
        fresh = 12;
        MceSounds.play(SoundEvents.PLAYER_HURT, 0.8f, 0.7f);
        if (!told && tried == 0) hints.show(key, "mce.play.wounds");
        told = true;
        if (part == HEAD) MceSounds.play("wound_ring", 1, 0.5f);
    }

    @Override
    void off(JsonObject o) {
        LocalPlayer p = Minecraft.getInstance().player;
        UUID who = o.has("who") ? UUID.fromString(o.get("who").getAsString()) : p == null ? null : p.getUUID();
        all.remove(who);
        if (p == null || p.getUUID().equals(who)) {
            rules = null;
            tried = 0;
            hold(0);
        }
    }

    @Override
    void reset() {
        all.clear();
        rules = null;
        fresh = tried = 0;
        part = -1;
        stage.shut();
        hold(0);
    }

    KeyMapping key() {
        return key;
    }

    WoundsEvent.State mine() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? null : all.get(p.getUUID());
    }

    /** Ticks until what holds this wound comes off. */
    int holds(int part) {
        return Math.max(0, mine().parts()[part].holds() - (age - heard));
    }

    private int at(int part) {
        var s = mine();
        return s == null || s.numb() ? 0 : s.parts()[part].level();
    }

    private int legs() {
        return at(LEGS) + at(LEGS + 1);
    }

    private void hold(int much) {
        if (held == much) return;
        held = much;
        tools.picture().hold("wounds", much == 0 ? null : Enums.Look.DRUNK, much * 0.09f, 30);
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        if (fresh > 0) fresh--;
        if (legs() >= 2) p.setSprinting(false);
        hold(at(HEAD));
        while (key.consumeClick()) if (free) open(null);
        if (tried > 0 && --tried == 0 && rules != null && !rules.with().isEmpty())
            Minecraft.getInstance()
                    .setScreen(new CareScreen(
                            this, stage, rules.with(), rules.with().get(0), true));
    }

    // --- the body is not as it was ---

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (mine() == null || p == null) return;
        float part = (float) e.getPartialTick(), t = age + part;
        int r = at(LEGS), l = at(LEGS + 1);
        if (r + l > 0 && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            // the step on the bad leg is short and deep
            float walked = Mth.lerp(part, p.walkDistO, p.walkDist), fast = Mth.lerp(part, p.oBob, p.bob) * 10;
            float bad = Math.max(0, Mth.sin(walked * Mth.PI) * (r >= l ? 1 : -1));
            e.setPitch(e.getPitch() + bad * bad * fast * 0.9f * Math.max(r, l));
            e.setRoll(e.getRoll() + (r >= l ? 1 : -1) * bad * bad * fast * 0.8f * Math.max(r, l));
        }
        int head = at(HEAD);
        if (head > 0) {
            e.setRoll(e.getRoll() + head * 0.8f * Mth.sin(t * 0.043f));
            e.setYaw(e.getYaw() + head * 0.4f * Mth.sin(t * 0.061f + 1));
        }
        if (fresh > 0) {
            float k = (fresh - part) / 12;
            e.setRoll(e.getRoll() + 5 * k * k * Mth.sin((12 - fresh + part) * 1.3f));
        }
    }

    private void tremble(RenderHandEvent e) {
        int arm = Math.max(at(ARMS), at(ARMS + 1));
        if (arm == 0) return;
        float t = age + e.getPartialTick();
        e.getPoseStack()
                .translate(arm * 0.0035f * Mth.sin(t * 1.9f), arm * (0.004f * Mth.sin(t * 2.7f + 1) - 0.02f), 0);
    }

    // --- what the player has in the hand helps ---

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (rules == null || !e.isUseItem() || mc.player == null) return;
        ItemStack held = mc.player.getItemInHand(e.getHand());
        var cure = cure(held);
        if (cure == null || cure.taken() && held.getUseDuration(mc.player) > 0)
            return; // it is drunk as anything else is
        e.setCanceled(true);
        e.setSwingHand(false);
        open(cure);
    }

    /** @param first the medicine in the hand, or null: the best one of the bag */
    void open(Wounds.Cure first) {
        if (rules == null || mine() == null) return;
        boolean any = false;
        for (var s : mine().parts()) any |= s.open();
        if (any || first != null)
            Minecraft.getInstance().setScreen(new CareScreen(this, stage, rules.with(), first, false));
    }

    private Wounds.Cure cure(ItemStack held) {
        if (held.isEmpty() || rules == null || mine() == null) return null;
        var cure = rules.with(BuiltInRegistries.ITEM.getKey(held.getItem())).orElse(null);
        if (cure == null || cure.taken()) return cure;
        for (var s : mine().parts()) if (s.open()) return cure; // it may be for another wound: the belt has them all
        return null;
    }

    // --- the place where wounds are treated ---

    @Override
    void placed(CameraPlacedEvent e) {
        stage.step();
        stage.camera(e);
    }

    @Override
    boolean instead() {
        return stage.on();
    }

    @Override
    void world(RenderLevelStageEvent e) {
        stage.render(e);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        stage.fov(e);
    }

    @Override
    void fog(ViewportEvent.RenderFog e) {
        stage.fog(e);
    }

    // --- the small figure ---

    @Override
    void render(GuiGraphics g, float partial) {
        var s = mine();
        if (Minecraft.getInstance().screen instanceof CareScreen) return;
        stage.veil(g);
        if (s == null || rules == null || !rules.meter() || belt.away.getAsBoolean()) return;
        boolean any = false;
        for (var i : s.parts()) any |= i.open() || i.cloth() > 0;
        if (!any) return;
        int x = g.guiWidth() / 2 + belt.beside(g, fear.metered() ? 37 : 9), y = g.guiHeight() - 26 - belt.over(g);
        figure(g, x, y, s, age + partial);
        ItemStack cure = pocket();
        if (cure.isEmpty()) return;
        g.renderItem(cure, x + 18, y + 6);
    }

    /** How many wounds are open. */
    int open() {
        var s = mine();
        int n = 0;
        if (s != null) for (var i : s.parts()) if (i.open()) n++;
        return n;
    }

    /** Something in the bag that would help, so that the player knows they have it. */
    private ItemStack pocket() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return ItemStack.EMPTY;
        for (ItemStack i : p.getInventory().items) {
            var c = cure(i);
            if (c != null && !c.taken() && fits(c)) return i;
        }
        return ItemStack.EMPTY;
    }

    private boolean fits(Wounds.Cure c) {
        for (int i = 0; i < Part.EACH.size(); i++) {
            var s = mine().parts()[i];
            if (s.open() && c.fits(Part.EACH.get(i), Wounds.Kind.values()[s.kind()])) return true;
        }
        return false;
    }

    static void figure(GuiGraphics g, int x, int y, WoundsEvent.State s, float t) {
        for (int[] b : SHAPE) g.fill(x + b[0] - 1, y + b[1] - 1, x + b[0] + b[2] + 1, y + b[1] + b[3] + 1, 0xE0090D18);
        for (int i = 0; i < SHAPE.length; i++) {
            int[] b = SHAPE[i];
            int c = color(s.parts()[i]);
            if (s.parts()[i].level() == Wounds.WORST) c = Ui.mix(c, 0xFFFFB0A0, 0.35f + 0.35f * Mth.sin(t * 0.25f));
            int x0 = x + b[0], y0 = y + b[1], x1 = x0 + b[2], y1 = y0 + b[3];
            g.fill(x0, y0, x1, y1, c);
            g.fill(x0, y0, x1, y0 + 1, Ui.mix(c, 0xFFFFFFFF, 0.3f));
            g.fill(x0, y1 - 1, x1, y1, Ui.mix(c, 0xFF000000, 0.3f));
        }
    }

    /** From yellow to red; what is held back for a while is pale. */
    static int color(WoundsEvent.Spot s) {
        int bad = switch (s.level() + s.held()) {
            case 1 -> 0xFFE0B24A;
            case 2 -> 0xFFDD6F35;
            case 3 -> 0xFFC4302E;
            default -> s.cloth() > 0 ? 0xFFEDE6D6 : Ui.mix(Game.muted(), 0xFF1A2236, 0.45f);
        };
        return s.held() > 0 ? Ui.mix(bad, 0xFFEDE6D6, 0.55f) : bad;
    }
}
