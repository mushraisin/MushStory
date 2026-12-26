package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.MceSounds;
import dev.mce.client.SightEvent;
import dev.mce.client.ui.Keys;
import dev.mce.data.model.Action;
import dev.mce.data.model.Lens;
import dev.mce.data.model.Lens.Shows;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Things before the eyes (D115): a camera for the dark, a glass for spirits, a device that finds who lives. */
final class LensView extends PlayView {
    /** When it is so far up the picture begins. */
    private static final float SEES = 0.62f;

    private static final class One {
        Lens what;
        Shows shows;
        Lens.Body body;
        int color;
        float reach, left;
        String fuel;
        final Set<String> hides = new HashSet<>();
        final List<LensPaint.Words> words = new ArrayList<>();
    }

    private final PlayTools tools;
    private final LensPaint paint = new LensPaint();
    private final LensPaint.Sight sight = new LensPaint.Sight();
    private final Map<String, One> all = new HashMap<>();
    /** The one that is or was last before the eyes. */
    private One now;

    private boolean up, pressed;
    private CameraType was;
    private float raised, raisedWas, power, zoom = 1, near = 1, nearWas = 1, close, hint;
    private double nearest = 100;
    private int age, seconds, click;

    LensView(PlayTools tools) {
        this.tools = tools;
    }

    void listen(IEventBus bus) {
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> {
            if (!e.getLevel().isClientSide || e.getEntity() != Minecraft.getInstance().player) return;
            One o = all.get(
                    BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem()).toString());
            if (o == null) return;
            e.setCancellationResult(InteractionResult.CONSUME);
            e.setCanceled(true);
            if (!pressed) press(o);
            pressed = true;
        });
        bus.addListener(InputEvent.MouseScrollingEvent.class, e -> {
            if (!up) return;
            zoom = (float) Mth.clamp(zoom * Math.pow(1.15, e.getScrollDeltaY()), 1, 5);
            e.setCanceled(true);
        });
        bus.addListener(SightEvent.Dark.class, e -> {
            if (sees()) e.much = Math.max(e.much, power * (now.shows == Shows.NIGHT ? 1 : 0.4f));
        });
        bus.addListener(SightEvent.Seen.class, e -> e.hidden |= hidden(e.who));
    }

    // --- news ---

    @Override
    void on(JsonObject o) {
        if (!o.has("item")) return;
        String item = o.get("item").getAsString();
        float left = o.has("left") ? o.get("left").getAsFloat() : 1;
        if (!o.has("type")) {
            if (all.containsKey(item)) all.get(item).left = left;
            return;
        }
        JsonArray places = o.has("places") ? o.getAsJsonArray("places") : new JsonArray();
        o.remove("places");
        o.remove("left");
        Action.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(a -> all.put(item, one((Lens) a, left, places)));
        if (now != null && now.what.item().toString().equals(item)) now = all.get(item);
    }

    private One one(Lens what, float left, JsonArray places) {
        One o = new One();
        Lens.Full f = what.full();
        o.what = what;
        o.shows = f.shows();
        o.body = f.body();
        o.color = f.color();
        o.reach = (float) f.reach();
        o.fuel = f.minutes() > 0 ? f.fuel().map(Object::toString).orElse("") : null;
        o.left = left;
        for (int i = 0; i < what.hidden().size(); i++) {
            Lens.Hidden h = what.hidden().get(i);
            h.npc().ifPresent(n -> o.hides.add(n.toString()));
            JsonObject at = i < places.size() ? places.get(i).getAsJsonObject() : new JsonObject();
            if (h.text().isEmpty() || !at.has("at")) continue;
            o.words.add(new LensPaint.Words(
                    tools.text().apply(h.text().get()),
                    vec(at.getAsJsonArray("at")),
                    at.get("yaw").getAsFloat(),
                    (float) h.size(),
                    h.color().orElse(0xAFC0C4)));
        }
        return o;
    }

    @Override
    void off(JsonObject o) {
        One gone = all.remove(o.get("name").getAsString()); // it is called after its item
        if (gone != null && gone == now) raise(false);
    }

    @Override
    void reset() {
        all.clear();
        if (up && was != null) Minecraft.getInstance().options.setCameraType(was);
        up = false;
        raised = raisedWas = power = 0;
        now = null;
    }

    boolean up() {
        return raised > 0.3f;
    }

    String describe() {
        return now == null || !up ? "" : "\nlens " + now.shows.id + (now.left <= 0 ? " empty" : "");
    }

    private boolean sees() {
        return now != null && raised >= SEES && power > 0.02f;
    }

    /** One who is there only for somebody who looks through the right thing. */
    private boolean hidden(Entity who) {
        if (all.isEmpty() || !(who instanceof NpcEntity n) || n.npcId().isEmpty()) return false;
        String id = n.npcId().get().toString();
        if (sees() && now.hides.contains(id)) return false;
        for (One o : all.values()) if (o.hides.contains(id)) return true;
        return false;
    }

    // --- by hand ---

    private void press(One o) {
        LocalPlayer p = Minecraft.getInstance().player;
        boolean may = o.fuel != null && !o.fuel.isEmpty() && (o.left <= 0 || p.isShiftKeyDown() && o.left < 0.95f);
        if (may && has(o)) {
            JsonObject out = new JsonObject();
            out.addProperty("name", o.what.name());
            out.addProperty("fill", true);
            send("lens", out);
            return;
        }
        now = o;
        raise(!up);
    }

    private static boolean has(One o) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p.hasInfiniteMaterials()
                || p.getInventory()
                        .contains(s -> BuiltInRegistries.ITEM
                                .getKey(s.getItem())
                                .toString()
                                .equals(o.fuel));
    }

    private void raise(boolean on) {
        if (on == up || now == null) return;
        up = on;
        var options = Minecraft.getInstance().options;
        if (on) {
            was = options.getCameraType();
            options.setCameraType(CameraType.FIRST_PERSON);
            zoom = 1;
            seconds = 0;
        } else {
            zoom = 1;
            if (was != null) options.setCameraType(was);
        }
        MceSounds.play(on ? SoundEvents.SPYGLASS_USE : SoundEvents.SPYGLASS_STOP_USING, 1, 0.9f);
        JsonObject o = new JsonObject();
        o.addProperty("name", now.what.name());
        o.addProperty("up", on);
        send("lens", o);
    }

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        if (!up) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (!e.isUseItem() && !e.isAttack() || pressed) return;
        pressed = true;
        if (e.isAttack()) raise(false);
        else press(now);
    }

    private static boolean holds(LocalPlayer p, One o) {
        for (ItemStack s : p.getHandSlots())
            if (BuiltInRegistries.ITEM.getKey(s.getItem()).equals(o.what.item())) return true;
        return false;
    }

    // --- time ---

    @Override
    void tick(LocalPlayer p, boolean free) {
        Minecraft mc = Minecraft.getInstance();
        age++;
        if (!mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()) pressed = false;
        boolean gone = now == null || !holds(p, now) || !free && mc.screen == null || p.isDeadOrDying();
        if (up && (gone || mc.options.getCameraType() != CameraType.FIRST_PERSON)) raise(false);
        raisedWas = raised;
        raised = Mth.clamp(raised + (up ? 0.17f : -0.2f), 0, 1);
        nearWas = near;
        near += ((raised > SEES ? zoom * 1.12f : 1) - near) * 0.4f;
        float to = up && raised >= SEES && now.left > 0 ? 1 : 0;
        if (to > 0 && now.fuel != null && now.left < 0.12f && Mth.sin(age * 1.7f) * Mth.sin(age * 0.31f) > 0.55f)
            to = 0.25f;
        power += (to - power) * (to > power ? 0.3f : 0.6f);
        if (raised < SEES || power < 0.01f) power = 0;
        One hand = held(p);
        // whoever stands before the player is asked first
        boolean wants =
                free && !up && hand != null && !(mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult);
        hint = Mth.clamp(hint + (wants ? 0.1f : -0.2f), 0, 1);
        if (!up) return;
        if (age % 20 == 0) seconds++;
        look(p);
        if (now.shows == Shows.LIVING && power > 0.5f && nearest < now.reach && --click <= 0) {
            click = (int) Mth.lerp(Mth.clamp(nearest / now.reach, 0, 1), 3, 30);
            MceSounds.play(SoundEvents.SCULK_CLICKING, 0.9f + 0.7f * close, 0.35f + 0.4f * close);
        }
    }

    private One held(LocalPlayer p) {
        for (One o : all.values()) if (holds(p, o)) return o;
        return null;
    }

    /** How near the nearest one is. */
    private void look(LocalPlayer p) {
        nearest = 100;
        for (Entity x : Minecraft.getInstance().level.entitiesForRendering())
            if (x != p && about(x)) nearest = Math.min(nearest, x.distanceTo(p));
        float to = (float) Mth.clamp(1 - (nearest - 1.5) / Math.max(4, now.reach - 1.5), 0, 1);
        close += (to - close) * 0.15f;
    }

    /** The thing is about this one. */
    private boolean about(Entity x) {
        if (now.shows == Shows.LIVING)
            return x instanceof LivingEntity l
                    && l.isAlive()
                    && !x.isSpectator()
                    && !(x instanceof net.minecraft.world.entity.decoration.ArmorStand);
        return x instanceof NpcEntity n
                && n.npcId().filter(i -> now.hides.contains(i.toString())).isPresent();
    }

    private boolean cold(Entity x) {
        return x.getType().is(EntityTypeTags.UNDEAD)
                || x instanceof NpcEntity n
                        && n.npcId()
                                .filter(i -> now.hides.contains(i.toString()))
                                .isPresent();
    }

    // --- the picture ---

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        double n = Mth.lerp(e.getPartialTick(), nearWas, near);
        if (n > 1.001) e.setFOV(e.getFOV() / n);
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (now == null || raised < SEES) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            Vec3 eye = e.getCamera().getPosition();
            double far = now.reach * 1.1;
            paint.figures(e, x -> about(x) && x.position().distanceTo(eye) < far, this::cold, List.copyOf(now.words));
        }
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        sight.shows = now.shows;
        sight.color = now.color;
        sight.reach = now.reach;
        sight.power = power;
        sight.near = now.shows == Shows.LIVING ? 0 : Math.max(0, close - 0.35f) / 0.65f;
        paint.lay(e, sight);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float r = Mth.lerp(partial, raisedWas, raised);
        Minecraft mc = Minecraft.getInstance();
        if (r > 0.01f && now != null) {
            float walked = mc.player.walkDist + (mc.player.walkDist - mc.player.walkDistO) * partial;
            LensFrame.draw(
                    g,
                    r,
                    Mth.sin(walked * 6) * 1.4f,
                    new LensFrame.Shown(
                            now.body,
                            now.left,
                            now.fuel != null,
                            close,
                            nearest > now.reach ? 100 : nearest,
                            near / 1.12f,
                            seconds,
                            now.color));
        }
        One hand = held(mc.player);
        if (hand == null || hint <= 0.05f || mc.screen != null || r > 0.3f) return;
        boolean empty = hand.left <= 0 && hand.fuel != null && !hand.fuel.isEmpty();
        String called = empty
                ? BuiltInRegistries.ITEM
                        .get(net.minecraft.resources.ResourceLocation.parse(hand.fuel))
                        .getDescription()
                        .getString()
                : "";
        String words = !empty ? "mce.play.lens.look" : "mce.play.handlight." + (has(hand) ? "fill" : "need");
        Keys.row(
                g,
                mc.font,
                g.guiWidth() / 2,
                g.guiHeight() - Keys.LOW,
                hint,
                List.of(new Keys.Does(mc.options.keyUse, I18n.get(words, called))));
    }
}
