package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.MceSounds;
import dev.mce.client.SightEvent;
import dev.mce.client.ui.Keys;
import dev.mce.data.model.Action;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.Handing;
import dev.mce.runtime.bag.Belongings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Something goes from hand to hand (D117): what the player sees of it, and the choice of what to give. */
final class OfferView extends PlayView {
    private static final double NEAR = 3.9;
    /** When the thing changes hands and when they part; the server counts the same. */
    private static final int PASSES = 17, PARTS = 34;

    private static final Vector3f DOWN = new Vector3f(0.6f, -1.15f, -0.6f),
            OUT = new Vector3f(0.2f, -0.27f, -0.86f),
            SHOWN = new Vector3f(0.02f, -0.2f, -0.7f);

    private static final class One {
        Handing.Offer offer;
        Handing.Ask ask;
        String phase = "waits", given = "";
        Mood mood = Mood.NEUTRAL;
        int entity, age;
        final Set<Integer> got = new HashSet<>();
    }

    private final PlayTools tools;
    private final Map<String, One> all = new HashMap<>();
    /** The one the player looks at or has to do with now. */
    private One now;

    private List<ItemStack> things = List.of();
    private int chosen, faced = -1;
    private boolean open, pressed;
    private float at, atWas, unrolled, unrolledWas, hint, up, upWas, seen, seenWas;
    private final Vector3f hand = new Vector3f(DOWN), handWas = new Vector3f(DOWN);

    OfferView(PlayTools tools) {
        this.tools = tools;
    }

    void listen(IEventBus bus) {
        bus.addListener(InputEvent.MouseScrollingEvent.class, this::wheel);
        bus.addListener(EventPriority.HIGHEST, true, RenderHandEvent.class, this::draw);
        // whoever holds out a hand is not asked to talk
        bus.addListener(SightEvent.Prompt.class, e -> {
            if (all.values().stream().anyMatch(o -> o.entity == e.who.getId())) e.hidden = true;
        });
    }

    @Override
    void on(JsonObject o) {
        One one = all.computeIfAbsent(o.get("npc").getAsString(), k -> new One());
        String phase = o.get("phase").getAsString();
        if (!phase.equals(one.phase)) one.age = 0;
        one.phase = phase;
        one.entity = o.get("entity").getAsInt();
        if (o.has("given")) {
            one.given = o.get("given").getAsString();
            one.mood = Mood.named(o.get("mood").getAsString()).orElse(Mood.NEUTRAL);
            one.got.clear();
            o.getAsJsonArray("got").forEach(i -> one.got.add(i.getAsInt()));
        }
        for (String extra : new String[] {"phase", "entity", "given", "mood", "got"}) o.remove(extra);
        Action.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(a -> {
            one.offer = a instanceof Handing.Offer x ? x : null;
            one.ask = a instanceof Handing.Ask x ? x : null;
        });
    }

    @Override
    void off(JsonObject o) {
        One one = all.remove(o.get("name").getAsString());
        if (one == null) return;
        tools.speakers().calm(one.entity);
        if (now == one) {
            now = null;
            close();
        }
    }

    @Override
    void reset() {
        all.clear();
        now = null;
        close();
        unrolled = up = seen = 0;
        tools.anims().handShown = -1;
    }

    /** The same view under the name of the other action, so that it is not drawn twice. */
    PlayView asks() {
        OfferView all = this;
        return new PlayView() {
            @Override
            void on(JsonObject o) {
                all.on(o);
            }

            @Override
            void off(JsonObject o) {
                all.off(o);
            }

            @Override
            void reset() {}
        };
    }

    /** The roll lies where the hotbar is. */
    boolean open() {
        return unrolled > 0.02f;
    }

    /** The hand of the player does something: the thing it held before is not seen. */
    boolean busy() {
        return up > 0.02f;
    }

    String describe() {
        if (now == null) return all.isEmpty() ? "" : "\noffer far";
        String of = things.isEmpty() || !open
                ? ""
                : " " + BuiltInRegistries.ITEM.getKey(things.get(chosen).getItem());
        return "\noffer " + now.phase + (open ? " open" : "") + of;
    }

    // --- time ---

    private LivingEntity who(One o) {
        return Minecraft.getInstance().level.getEntity(o.entity) instanceof LivingEntity l ? l : null;
    }

    private One nearest(LocalPlayer p) {
        One best = null;
        double least = NEAR;
        for (One o : all.values()) {
            LivingEntity w = who(o);
            if (w == null) continue;
            if (!o.phase.equals("waits")) return o;
            Vec3 way = w.getEyePosition().subtract(p.getEyePosition());
            double far = w.distanceTo(p);
            if (far < least && way.normalize().dot(p.getLookAngle()) > 0.72) {
                best = o;
                least = far;
            }
        }
        return best;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()) pressed = false;
        all.values().forEach(o -> o.age++);
        One was = now;
        now = nearest(p);
        if (open && (now != was || !free || now == null || !now.phase.equals("waits"))) close();
        if (now != null && open) choose(p);
        unrolledWas = unrolled;
        unrolled = Mth.clamp(unrolled + (open ? 0.12f : -0.16f), 0, 1);
        atWas = at;
        at += (chosen - at) * 0.4f;
        boolean waits = now != null && now.phase.equals("waits");
        hint = Mth.clamp(hint + (free && waits ? 0.1f : -0.2f), 0, 1);
        if (now != null && !waits && now.ask != null) face(now.mood);
        boolean shown = now != null && now.offer != null && now.phase.equals("shown");
        seenWas = seen;
        seen = Mth.clamp(seen + (shown ? 0.09f : -0.2f), 0, 1);
        move();
    }

    /** What is in the bag may change while the roll is open. */
    private void choose(LocalPlayer p) {
        things = Belongings.of(p);
        if (things.isEmpty()) {
            close();
            return;
        }
        chosen = Math.min(chosen, things.size() - 1);
        ItemStack s = things.get(chosen);
        int want = now.ask.of(s, now.got);
        // they show what they think of it before it is given
        face(want >= 0 ? now.ask.wants().get(want).mood() : now.ask.takes() ? Mood.NEUTRAL : Mood.TIRED);
    }

    private void face(Mood mood) {
        if (faced == mood.ordinal()) return;
        faced = mood.ordinal();
        tools.speakers().face(now.entity, mood);
    }

    private void close() {
        open = false;
        faced = -1;
        if (now != null && now.phase.equals("waits")) tools.speakers().calm(now.entity);
    }

    /** Where the hand goes now. */
    private void move() {
        handWas.set(hand);
        upWas = up;
        Vector3f to = DOWN;
        if (now != null) {
            boolean takes = now.offer != null;
            switch (now.phase) {
                case "waits" -> to = open ? OUT : DOWN;
                case "gives" -> to = now.age < PASSES + 2 ? palm() : takes && now.offer.looks() ? SHOWN : DOWN;
                case "back" -> to = now.age < PASSES + 2 ? palm() : DOWN;
                case "shown" -> to = SHOWN;
                default -> {}
            }
        }
        hand.lerp(to, to == DOWN ? 0.16f : 0.24f);
        LocalPlayer p = Minecraft.getInstance().player;
        tools.anims().handShown = now != null && !now.phase.equals("waits") && p != null ? p.getId() : -1;
        up = to == DOWN && hand.distance(DOWN) < 0.16f ? 0 : 1;
    }

    /** The hand of the other one from the eyes of the player, not farther than an arm is long. */
    private Vector3f palm() {
        LivingEntity w = who(now);
        Minecraft mc = Minecraft.getInstance();
        if (w == null) return OUT;
        Vec3 way = place(w, 1).subtract(mc.gameRenderer.getMainCamera().getPosition());
        Vector3f v = new Vector3f((float) way.x, (float) way.y, (float) way.z)
                .rotate(new Quaternionf(mc.gameRenderer.getMainCamera().rotation()).conjugate());
        return v.length() > 1.05f ? v.normalize(1.05f) : v;
    }

    static Vec3 place(LivingEntity w, float partial) {
        double a = Math.toRadians(Mth.rotLerp(partial, w.yBodyRotO, w.yBodyRot));
        Vec3 ahead = new Vec3(-Math.sin(a), 0, Math.cos(a)), side = new Vec3(-Math.cos(a), 0, -Math.sin(a));
        return w.getPosition(partial)
                .add(ahead.scale(0.62))
                .add(side.scale(0.22))
                .add(0, 1.18, 0);
    }

    // --- what the player does ---

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        if (now == null || !e.isUseItem() && !e.isAttack()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (pressed) return;
        pressed = true;
        JsonObject o = new JsonObject();
        o.addProperty("name", (now.offer != null ? now.offer.name() : now.ask.name()));
        if (now.phase.equals("shown")) {
            o.addProperty("seen", true);
            send("offer", o);
            MceSounds.play(SoundEvents.BUNDLE_INSERT, 0.9f, 0.7f);
            return;
        }
        if (!now.phase.equals("waits")) return;
        if (now.offer != null) {
            if (e.isAttack() && now.offer.must()) return;
            o.addProperty(e.isAttack() ? "refuse" : "take", true);
            send("offer", o);
        } else if (open) {
            if (e.isAttack()) close();
            else give(o);
        } else if (e.isAttack()) {
            o.addProperty("refuse", true);
            send("ask", o);
        } else {
            things = Belongings.of(Minecraft.getInstance().player);
            open = !things.isEmpty();
            chosen = 0;
            at = atWas = 0;
            if (open) MceSounds.play(SoundEvents.BUNDLE_DROP_CONTENTS, 0.8f, 0.8f);
        }
    }

    private int need(ItemStack s) {
        int w = now == null || now.ask == null ? -1 : now.ask.of(s, now.got);
        return w < 0 ? 0 : now.ask.wants().get(w).count();
    }

    private void give(JsonObject o) {
        ItemStack s = things.get(chosen);
        if (need(s) > s.getCount()) {
            MceSounds.play(SoundEvents.VILLAGER_NO, 1, 0.4f);
            return;
        }
        o.addProperty("give", chosen);
        o.addProperty("item", BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
        send("ask", o);
    }

    private void wheel(InputEvent.MouseScrollingEvent e) {
        if (!open || Minecraft.getInstance().screen != null || e.getScrollDeltaY() == 0) return;
        e.setCanceled(true);
        int to = Mth.clamp(chosen - (int) Math.signum(e.getScrollDeltaY()), 0, things.size() - 1);
        if (to == chosen) return;
        chosen = to;
        MceSounds.play(SoundEvents.BUNDLE_REMOVE_ONE, 1.1f, 0.4f);
    }

    // --- the hand ---

    private ItemStack held() {
        if (now == null) return ItemStack.EMPTY;
        boolean passed = now.age >= PASSES;
        return switch (now.phase) {
            case "waits" -> open && !things.isEmpty() ? things.get(chosen) : ItemStack.EMPTY;
            case "gives" ->
                now.offer != null
                        ? passed ? thing(now.offer.item()) : ItemStack.EMPTY
                        : passed ? ItemStack.EMPTY : thing(ResourceLocation.parse(now.given));
            case "back" -> passed && now.age < PARTS ? thing(ResourceLocation.parse(now.given)) : ItemStack.EMPTY;
            case "shown" -> thing(now.offer.item());
            default -> ItemStack.EMPTY;
        };
    }

    static ItemStack thing(ResourceLocation id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    private void draw(RenderHandEvent e) {
        if (up <= 0 && upWas <= 0) return;
        e.setCanceled(true);
        if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        float partial = e.getPartialTick(), s = Mth.lerp(partial, seenWas, seen);
        Vector3f to = new Vector3f(handWas).lerp(hand, partial);
        float turn = 180 + s * 14 * Mth.sin((Minecraft.getInstance().player.tickCount + partial) * 0.05f);
        HandPaint.draw(
                e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), to, held(), 0.3f + 0.12f * s, turn);
    }

    // --- the screen ---

    @Override
    void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        float r = Mth.lerp(partial, unrolledWas, unrolled), s = Mth.lerp(partial, seenWas, seen);
        if (r > 0.01f && !things.isEmpty())
            OfferRoll.draw(
                    g,
                    now == null || now.ask == null
                            ? ""
                            : now.ask.roll().map(x -> x.id).orElse(""),
                    things,
                    Mth.lerp(partial, atWas, at),
                    chosen,
                    r,
                    need(things.get(chosen)));
        if (now == null) return;
        if (s > 0.02f && now.offer != null) OfferWords.shown(g, tools, now.offer, s);
        if (hint <= 0.05f || !now.phase.equals("waits")) return;
        var o = mc.options;
        List<Keys.Does> keys = new ArrayList<>();
        if (now.offer != null) {
            keys.add(new Keys.Does(o.keyUse, I18n.get("mce.play.offer.take")));
            if (!now.offer.must()) keys.add(new Keys.Does(o.keyAttack, I18n.get("mce.play.offer.refuse")));
            LivingEntity w = who(now);
            if (w != null) OfferWords.label(g, tools, now.offer, w, place(w, partial), hint);
        } else if (r > 0.5f) {
            keys.add(new Keys.Does(o.keyUse, I18n.get("mce.play.offer.give")));
            keys.add(new Keys.Does(o.keyAttack, I18n.get("mce.play.offer.away")));
        } else {
            keys.add(new Keys.Does(o.keyUse, I18n.get("mce.play.offer.choose")));
            keys.add(new Keys.Does(o.keyAttack, I18n.get("mce.play.offer.refuse")));
        }
        Keys.row(g, mc.font, g.guiWidth() / 2, g.guiHeight() - (r > 0.5f ? 88 : Keys.LOW), hint, keys);
    }
}
