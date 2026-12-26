package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.HandLightEvent;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Keys;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.bag.Carried;
import dev.mce.runtime.play.Handlights;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Lights in the hands of players (D111): where they shine and how they get weak. */
final class HandlightView extends PlayView {
    /** Without news for so long it is gone, in milliseconds. */
    private static final long GONE = 4000;

    private static final double LOW = 0.3;

    private static final class Light {
        int entity, color;
        String name;
        Optional<ResourceLocation> fuel = Optional.empty();
        boolean lit, failed, beam;
        /** It is on the belt (D154). */
        boolean hangs, sleeps;
        double left, reach, power, flare;
        long told, drawn;
        Vec3 way = Vec3.ZERO;
    }

    private final PlayTools tools;
    private final Map<String, Light> all = new HashMap<>();
    private float hint;

    HandlightView(PlayTools tools) {
        this.tools = tools;
    }

    void listen(IEventBus modBus, IEventBus bus) {
        modBus.addListener(
                FMLClientSetupEvent.class,
                e -> e.enqueueWork(() -> {
                    ResourceLocation lit = ResourceLocation.fromNamespaceAndPath("mce", "lit");
                    for (String of :
                            List.of("flashlight", "oil_lamp", "candle", "camcorder", "spirit_glass", "scanner"))
                        ItemProperties.register(
                                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("mce", of)),
                                lit,
                                (s, level, who, seed) -> Handlights.lit(s) ? 1 : 0);
                }));
        modBus.addListener(RegisterClientExtensionsEvent.class, e -> {
            e.registerItem(held(ArmPoses.POINTS), item("flashlight"));
            e.registerItem(held(ArmPoses.LOOKS), item("camcorder"), item("spirit_glass"), item("scanner"));
        });
        modBus.addListener(EntityRenderersEvent.AddLayers.class, e -> {
            for (var model : e.getSkins())
                if (e.getSkin(model) instanceof PlayerRenderer r) r.addLayer(new BeltLayer(r, (p, s) -> burns(p, s) > 0.3f));
        });
        // the hand itself is drawn after all lights
        bus.addListener(HandLightEvent.class, e -> {
            Light l = mine();
            if (l != null) e.light = Math.max(e.light, (int) Math.round((l.beam ? 7 : 13) * Math.min(1, l.power)));
        });
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("mce", id));
    }

    /** How an arm is held while the thing is on. */
    private static IClientItemExtensions held(EnumProxy<HumanoidModel.ArmPose> pose) {
        return new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity who, InteractionHand hand, ItemStack s) {
                return Handlights.lit(s) ? pose.getValue() : null;
            }
        };
    }

    // --- news ---

    @Override
    void on(JsonObject o) {
        if (!o.has("entity")) return; // the rule itself
        Light l = all.computeIfAbsent(key(o), k -> new Light());
        boolean was = l.lit && !l.failed;
        l.entity = o.get("entity").getAsInt();
        l.name = o.get("name").getAsString();
        l.lit = o.get("lit").getAsBoolean();
        l.failed = o.get("failed").getAsBoolean();
        l.left = o.get("left").getAsDouble();
        l.hangs = o.has("hangs") && o.get("hangs").getAsBoolean();
        l.sleeps = o.has("sleeps");
        l.beam = o.get("shape").getAsString().equals("beam");
        l.reach = o.get("reach").getAsDouble();
        l.color = o.get("color").getAsInt();
        l.fuel =
                o.has("fuel") ? Optional.of(ResourceLocation.parse(o.get("fuel").getAsString())) : Optional.empty();
        l.told = Util.getMillis();
        if (!was && l.lit && !l.failed) l.flare = 1;
    }

    private static String key(JsonObject o) {
        return o.get("entity").getAsInt() + " " + o.get("name").getAsString();
    }

    @Override
    void off(JsonObject o) {
        if (o.has("entity")) all.remove(key(o));
    }

    @Override
    void reset() {
        all.clear();
    }

    private Light mine() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return null;
        Light best = null;
        for (Light l : all.values()) if (l.entity == p.getId() && (best == null || l.power > best.power)) best = l;
        return best;
    }

    String describe() {
        Light l = mine();
        return l == null ? "" : "\nhandlight " + (l.failed ? "failed" : l.lit ? "shines" : "off");
    }

    /** How bright a light on the belt burns now, 0 to 1. */
    float burns(Entity who, ItemStack s) {
        Light l = all.get(who.getId() + " " + BuiltInRegistries.ITEM.getKey(s.getItem()));
        return l == null ? 0 : (float) Mth.clamp(l.power, 0, 1);
    }

    // --- light ---

    @Override
    void world(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || all.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        all.values().removeIf(l -> now - l.told > GONE);
        Vec3 eye = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        for (var one : all.entrySet()) {
            Light l = one.getValue();
            Entity who = mc.level.getEntity(l.entity);
            if (who == null) continue;
            double dt = Math.min(0.1, (now - l.drawn) / 1000.0);
            l.drawn = now;
            if (l.lit && !l.failed && gone(who, l)) l.lit = false; // seen here sooner than the server says it
            strength(l, now / 1000.0, dt);
            if (l.power < 0.01) continue;
            boolean me = who == mc.player && mc.options.getCameraType() == CameraType.FIRST_PERSON;
            shine(one.getKey(), l, who, me ? eye : who.getEyePosition(partial).add(0, -0.15, 0), eye, partial, dt);
        }
    }

    /** The thing is no longer in the hands, or it is put out. */
    private static boolean gone(Entity who, Light l) {
        if (!(who instanceof LivingEntity b)) return false;
        if (l.hangs)
            return b instanceof LocalPlayer p
                    && Carried.of(p).lights(p.getInventory()).stream().noneMatch(s -> is(s, l));
        for (ItemStack s : List.of(b.getMainHandItem(), b.getOffhandItem()))
            if (is(s, l)) return Handlights.own(s) && !Handlights.lit(s);
        return true;
    }

    /** Weak light is not only darker: it is restless and warm. */
    private static void strength(Light l, double t, double dt) {
        l.flare = Math.max(0, l.flare - dt * 3);
        double to = 0;
        if (l.lit && l.failed) to = Math.sin(t * 37) * Math.sin(t * 5.3) > 0.82 ? 0.22 : 0; // a spark in the contact
        else if (l.lit) {
            to = l.left > LOW ? 1 : 0.3 + 0.7 * l.left / LOW;
            double restless = Math.sin(t * 3.1) + Math.sin(t * 7.7 + 1) + Math.sin(t * 13.3 + 2);
            if (l.beam && l.left < LOW && restless > 1.5 + 2 * l.left) to *= 0.25;
            to *= 1 + 0.6 * l.flare;
        }
        if (l.sleeps) l.power = Math.max(0, l.power - dt * 2.5); // nobody has put it out: it only goes to sleep
        else if (l.lit || to > 0) l.power += (to - l.power) * Math.min(1, dt * (to < l.power ? 18 : l.hangs ? 5 : 26));
        else l.power = 0; // out is out: a rest of it is still seen well in the dark
    }

    private void shine(String key, Light l, Entity who, Vec3 head, Vec3 eye, float partial, double dt) {
        Vec3 look = who.getViewVector(partial);
        // the hand comes a little after the head
        l.way = l.way.lengthSqr() < 0.1 || l.way.dot(look) < -0.2
                ? look
                : l.way.lerp(look, Math.min(1, dt * 11)).normalize();
        double walked = Mth.lerp(partial, who.walkDistO, who.walkDist) * Math.PI;
        double body = Math.toRadians(who.getViewYRot(partial));
        Vec3 right = new Vec3(-Math.cos(body), 0, -Math.sin(body));
        int side = side(who, l);
        double tall = who.getBbHeight() / 1.8;
        Vec3 at = head.add(right.scale(0.34 * side * tall))
                .add(l.way.scale(l.beam ? 0.35 : 0.5))
                .add(0, (-0.3 + Math.sin(walked * 2) * 0.012) * tall, 0);
        if (l.hangs) // at the hip, a little before the body
            at = who.getPosition(partial)
                    .add(0, 0.95 * tall, 0)
                    .add(right.scale(0.4 * tall))
                    .add(new Vec3(-Math.sin(body), 0, Math.cos(body)).scale(0.25));
        Vec3 way = l.way.add(right.scale(Math.sin(walked) * 0.012)).add(0, Math.cos(walked * 2) * 0.01, 0);
        double old = l.beam ? Math.clamp((LOW + 0.1 - l.left) / LOW, 0, 1) * 0.8 : 0;
        int color = mix(l.color, Tint.HANDLIGHT_WEAK.now(), old);
        var from = at.subtract(eye).toVector3f();
        var to = way.normalize().toVector3f();
        var lights = tools.lights();
        double k = l.power * outshines(who);
        if (l.beam) {
            // a bright spot, a wide dim ring round it, and a little light beside
            lights.add(key, from, to, lamp(color, 2.1 * k, l.reach, Optional.of(24.0), 0.6, 0.12, true, 0));
            lights.add(key + "+", from, to, lamp(color, 1.1 * k, l.reach * 0.8, Optional.of(52.0), 0.3, 0.05, true, 0));
            lights.add(key + "~", from, to, lamp(color, 0.35 * k, l.reach * 0.4, Optional.of(110.0), 0.9, 0, false, 0));
        } else {
            lights.add(key, from, to, lamp(color, 2 * k, l.reach, Optional.empty(), 0, 0.16, true, 0.2));
        }
    }

    /** Where it is not quite dark a light has to be stronger to be seen. */
    private static double outshines(Entity who) {
        var level = (ClientLevel) who.level();
        BlockPos at = who.blockPosition().above();
        double sky = level.getBrightness(LightLayer.SKY, at) / 15.0 * level.getSkyDarken(1);
        return Math.min(3, 1 + 6 * Math.max(level.getBrightness(LightLayer.BLOCK, at) / 15.0, sky));
    }

    private static Lamp lamp(
            int color,
            double power,
            double range,
            Optional<Double> cone,
            double edge,
            double haze,
            boolean shadow,
            double flicker) {
        return new Lamp(color, power, Math.max(1, range), cone, edge, haze, shadow, flicker);
    }

    /** 1 when it is in the right hand, -1 in the left. */
    private static int side(Entity who, Light l) {
        if (!(who instanceof LivingEntity b)) return 1;
        boolean main = is(b.getMainHandItem(), l);
        return main == (b.getMainArm() == HumanoidArm.RIGHT) ? 1 : -1;
    }

    private static boolean is(ItemStack s, Light l) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(l.name);
    }

    private static int mix(int a, int b, double k) {
        int out = 0;
        for (int i = 0; i <= 16; i += 8) out |= (int) Mth.lerp(k, a >> i & 255, b >> i & 255) << i;
        return out;
    }

    // --- by hand ---

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        Light l = mine();
        if (l == null || !l.failed || !e.isAttack()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        LocalPlayer p = Minecraft.getInstance().player;
        p.swing(l.hangs || is(p.getMainHandItem(), l) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        JsonObject o = new JsonObject();
        o.addProperty("name", l.name);
        o.addProperty("hit", true);
        send("handlight", o);
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        Light l = mine();
        boolean wants = free && l != null && (l.failed || l.left <= 0 && l.fuel.isPresent());
        hint = Mth.clamp(hint + (wants ? 0.1f : -0.2f), 0, 1);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        Light l = mine();
        Minecraft mc = Minecraft.getInstance();
        if (l == null || hint <= 0.05f || mc.screen != null) return;
        Keys.Does does;
        if (l.failed) does = new Keys.Does(mc.options.keyAttack, I18n.get("mce.play.handlight.hit"));
        else if (l.left <= 0 && l.fuel.isPresent()) {
            var fuel = BuiltInRegistries.ITEM.get(l.fuel.get());
            boolean any =
                    mc.player.hasInfiniteMaterials() || mc.player.getInventory().contains(s -> s.is(fuel));
            String called = fuel.getDescription().getString();
            does = new Keys.Does(mc.options.keyUse, I18n.get("mce.play.handlight." + (any ? "fill" : "need"), called));
        } else return;
        Keys.row(g, mc.font, g.guiWidth() / 2, g.guiHeight() - Keys.LOW, hint, List.of(does));
    }
}
