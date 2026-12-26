package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.ClearAirEvent;
import dev.mce.client.MceSounds;
import dev.mce.client.dialogue.DialogueScreen;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Camp;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Stars;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** A rest by the fire (D104): stars over everybody say how close they are to the player; it is night only for them. */
final class CampView extends PlayView {
    private static final double FLIES = 1.5;
    /** How far from the fire and how high the constellations are. */
    private static final double OUT = 4.6, HIGH = 4.9;

    final PlayTools tools;
    private final WoundsView wounds;
    private final CampSky sky = new CampSky();
    private final CampEye eye = new CampEye();
    final List<CampGuest> guests = new ArrayList<>();
    final KeyMapping care;
    boolean sleep;
    private String stage = "";
    private Vec3 fire, seat;
    final CampTime time = new CampTime();
    private double clock, weight, flown;
    /** Something is over the camp, so there is no sky to look at. */
    private boolean roof;

    private long last;
    private float veil, turnTo, turn, lift;
    private CameraType saved;
    /** Whom the player looks at, whom they talk to, and who gets a new star now. */
    int near = -1;

    /** The last: for how long nothing else has been open. */
    private int talks = -1, flying = -1, idle;

    /** Opens the skills, or null while the story has none. */
    Supplier<Runnable> skills = () -> null;

    CampView(PlayTools tools, WoundsView wounds, KeyMapping care) {
        this.tools = tools;
        this.wounds = wounds;
        this.care = care;
    }

    void listen(IEventBus bus) {
        bus.addListener(RenderFrameEvent.Pre.class, e -> frame());
        bus.addListener(ClearAirEvent.class, e -> e.setCanceled(on()));
    }

    // --- news ---

    @Override
    void on(JsonObject o) {
        String to = o.get("stage").getAsString();
        if (to.equals("comes")) {
            stage = to;
            MceSounds.play("night_in", 0.9f, 0.4f);
            return;
        }
        if (to.equals("woke")) {
            stop();
            return;
        }
        fire = vec(o.getAsJsonArray("fire"));
        seat = vec(o.getAsJsonArray("seat"));
        time.told(o);
        sleep = !o.has("sleep") || o.get("sleep").getAsBoolean();
        List<CampGuest> was = List.copyOf(guests);
        guests.clear();
        for (var e : o.getAsJsonArray("guests")) {
            JsonObject g = e.getAsJsonObject();
            CampGuest n = new CampGuest();
            n.npc = g.get("npc").getAsString();
            n.called = tools.text().apply(g.get("called").getAsString());
            n.entity = g.get("entity").getAsInt();
            n.talk = g.get("talk").getAsBoolean();
            n.talked = g.get("talked").getAsBoolean();
            n.much = n.shown = g.get("much").getAsDouble();
            n.step = tools.text().apply(g.get("step").getAsString());
            n.sign = new CampSky.Sign(Stars.parse(g.get("sign").getAsString()));
            for (CampGuest old : was)
                if (old.npc.equals(n.npc)) {
                    n.sign = old.sign;
                    n.shown = old.shown;
                }
            guests.add(n);
        }
        if (to.equals("sleeps") && !stage.equals(to)) {
            MceSounds.play("dream_sleep", 0.8f, 0.5f);
            roof = CampEye.roofed(seat, ahead());
        }
        if (to.equals("leaves"))
            MceSounds.play(o.has("woke") ? "fear_air" : "night_out", 0.9f, o.has("woke") ? 0.8f : 0.35f);
        if (!on()) begin();
        stage = to;
    }

    /** Somebody is closer than before; shown when the talk is over. */
    void bond(String npc, double much, String step) {
        for (CampGuest g : guests)
            if (g.npc.equals(npc)) {
                g.much = much;
                g.step = step;
            }
    }

    private void begin() {
        Minecraft mc = Minecraft.getInstance();
        saved = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        time.begin(mc.level);
        clock = weight = 0;
        turn = lift = 0;
        near = talks = flying = -1;
        sky.clear();
        place();
    }

    /** The picture shows the camp. */
    boolean on() {
        return saved != null;
    }

    boolean sits() {
        return stage.equals("sits");
    }

    /** Neither hands nor the belt are to be seen. */
    boolean busy() {
        return on() || !stage.isEmpty();
    }

    @Override
    void off(JsonObject o) {
        stop();
    }

    @Override
    void reset() {
        stop();
        veil = 0;
    }

    private void stop() {
        Minecraft mc = Minecraft.getInstance();
        stage = "";
        if (!on()) return;
        mc.options.setCameraType(saved);
        saved = null;
        time.end(mc.level);
        guests.clear();
        sky.clear();
        if (mc.screen instanceof CampScreen) mc.setScreen(null);
    }

    void ask(String what, int which) {
        JsonObject o = new JsonObject();
        o.addProperty(what, which);
        send("camp", o);
        if (what.equals("talk")) talks = which;
    }

    boolean hurt() {
        var s = wounds.mine();
        if (s == null) return false;
        for (var p : s.parts()) if (p.open()) return true;
        return false;
    }

    void treat() {
        wounds.open(null);
    }

    // --- places ---

    private Vec3 ahead() {
        return fire.subtract(seat).multiply(1, 0, 1).normalize();
    }

    private void place() {
        for (int i = 0; i < guests.size(); i++) {
            Vec3 out = side(i);
            CampSky.Sign s = guests.get(i).sign;
            s.middle = fire.add(out.scale(OUT)).add(0, HIGH + (i % 2) * 0.35, 0);
            s.step = (float) Math.min(
                    0.18,
                    guests.size() < 2 ? 0.18 : OUT * Math.toRadians(Math.min(44, 150.0 / (guests.size() - 1))) / 19);
        }
    }

    /** From the fire to a guest. */
    private Vec3 side(int i) {
        Entity e = guests.get(i).body();
        if (e != null && e.position().distanceTo(fire) < 4)
            return e.position().subtract(fire).multiply(1, 0, 1).normalize();
        int n = guests.size();
        double each = n < 2 ? 0 : Math.min(44, 150.0 / (n - 1));
        return ahead().yRot((float) Math.toRadians((i - (n - 1) / 2.0) * each));
    }

    /** The place of a name: over the head, under the constellation. */
    Vec3 name(int i) {
        Entity e = guests.get(i).body();
        return e == null
                ? fire.add(side(i).scale(2.3)).add(0, 1.75, 0)
                : e.position().add(0, 1.72, 0);
    }

    Vec3 body(int i) {
        return name(i).add(0, -1.1, 0);
    }

    // --- time ---

    private void frame() {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        boolean dark = stage.equals("comes") || stage.equals("leaves");
        veil = Mth.clamp(veil + (dark ? dt * 2.2f : -dt * 1.5f), 0, 1);
        if (!on() || mc.level == null) return;
        clock += dt;
        time.step(dt, stage.equals("sleeps") && !talking(mc), stage.equals("waits"), mc.level);
        place();
        boolean talking = talking(mc);
        if (!talking && talks >= 0 && clock > 0.5 && !(mc.screen instanceof CampScreen)) talks = -1;
        weight = Mth.clamp(weight + (talks >= 0 ? dt : -dt) * 1.1, 0, 1);
        int look = talks >= 0 ? talks : flying >= 0 ? flying : near;
        for (int i = 0; i < guests.size(); i++) {
            CampSky.Sign s = guests.get(i).sign;
            boolean up = (sits() || stage.equals("waits")) && starry(mc) && clock > 0.8 + i * 0.35;
            s.there += ((up ? look < 0 || look == i ? 1 : 0.45f : 0) - s.there) * Math.min(1, dt * 3);
            s.near += ((look == i ? 1 : 0) - s.near) * Math.min(1, dt * 6);
            s.fresh = Math.max(0, s.fresh - dt * 0.5f);
            s.lit = s.stars.lit(guests.get(i).shown);
        }
        turnTo = near < 0 || guests.size() < 2 ? 0 : (float) angle(near) * 0.16f;
        turn += (turnTo - turn) * Math.min(1, dt * 3);
        boolean dawn = !roof && time.dawn(); // the morning is seen over the camp, not in an empty sky
        lift += ((time.dreams() && !dawn ? 1 : 0) - lift) * Math.min(1, dt * (dawn ? 1.6f : 1.1f));
        sky.step(dt, fire, near >= 0 ? 16 : 9);
        rises(dt, talking);
    }

    /** It is dark enough for the constellations. */
    private static boolean starry(Minecraft mc) {
        return mc.level.getStarBrightness(0) > 0.3f;
    }

    private double angle(int i) {
        Vec3 a = ahead(), b = side(i);
        return Math.toDegrees(Math.atan2(a.x * b.z - a.z * b.x, a.x * b.x + a.z * b.z));
    }

    /** A spark leaves the fire and becomes the next star. */
    private void rises(float dt, boolean talking) {
        if (flying < 0) {
            if (talking || !sits() || weight > 0.2 || !starry(Minecraft.getInstance())) return;
            for (int i = 0; i < guests.size() && flying < 0; i++) {
                CampGuest g = guests.get(i);
                if (g.much < g.shown) g.shown = g.much;
                if (g.sign.stars.lit(g.much) > g.sign.stars.lit(g.shown)) flying = i;
                else g.shown = g.much;
            }
            flown = 0;
            if (flying >= 0) MceSounds.play(SoundEvents.FIRECHARGE_USE, 1.6f, 0.12f);
            return;
        }
        flown += dt / FLIES;
        sky.trail(flight());
        if (flown < 1) return;
        CampGuest g = guests.get(flying);
        int next = g.sign.stars.lit(g.shown) + 1;
        double step = g.shown;
        while (g.sign.stars.lit(step) < next && step < Camp.CLOSE) step += 0.5;
        g.shown = Math.min(g.much, step);
        g.sign.fresh = 1;
        MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f + next * 0.06f, 0.9f);
        MceSounds.play(SoundEvents.NOTE_BLOCK_BELL.value(), 0.6f + next * 0.07f, 0.35f);
        flying = -1;
    }

    private Vec3 flight() {
        CampGuest g = guests.get(flying);
        var c = Minecraft.getInstance().gameRenderer.getMainCamera();
        int star = Math.min(g.sign.stars.stars().size() - 1, g.sign.stars.lit(g.shown));
        double k = flown * flown * (3 - 2 * flown);
        Vec3 from = fire.add(0, 0.6, 0), to = g.sign.place(star, c);
        double bend = Math.sin(k * Math.PI);
        return from.lerp(to, k).add(Math.sin(flown * 9) * 0.22 * bend, 0.4 * bend, Math.cos(flown * 9) * 0.22 * bend);
    }

    private static boolean talking(Minecraft mc) {
        return mc.screen instanceof DialogueScreen;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        Minecraft mc = Minecraft.getInstance();
        if (on() && sits() && mc.screen == null && free) {
            if (++idle > 4) mc.setScreen(new CampScreen(this));
        } else idle = 0;
        if (on() && !sits() && mc.screen instanceof CampScreen) mc.setScreen(null);
    }

    @Override
    void input(MovementInputUpdateEvent e) {
        if (!busy()) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    // --- the picture ---

    @Override
    void placed(CameraPlacedEvent e) {
        if (!on() || Minecraft.getInstance().screen instanceof CareScreen) return;
        int i = Math.max(0, talks >= 0 ? talks : lastTalk);
        boolean somebody = i < guests.size();
        lastTalk = i;
        Vec3 face = somebody ? name(i).add(0, -0.62, 0) : fire;
        eye.put(e, seat, fire, clock, turn, lift, roof, somebody ? weight : 0, face, somebody ? side(i) : ahead());
    }

    private int lastTalk;

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        if (on() && !(Minecraft.getInstance().screen instanceof CareScreen)) e.setFOV(56);
    }

    @Override
    void sky(RenderLevelStageEvent e) {
        if (!on() || Minecraft.getInstance().screen instanceof CareScreen) return;
        float dark = Math.min(1, Minecraft.getInstance().level.getStarBrightness(0) * 2);
        sky.night(e.getCamera(), e.getModelViewMatrix(), dark, (float) (clock * 0.004 + time.slept() * 1.9 + time.gone() * 0.5));
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (!on() || Minecraft.getInstance().screen instanceof CareScreen) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            double flick = 0.9 + 0.07 * Math.sin(clock * 11) + 0.05 * Math.sin(clock * 23.7);
            light(
                    e,
                    "camp",
                    fire.add(0, 0.75, 0),
                    new Lamp(0xFF8A3C, 1.25 * flick, 8, Optional.empty(), 0.35, 0.12, false, 0));
            if (weight > 0)
                light(
                        e,
                        "camp_face",
                        eye.close.add(0, -0.35, 0),
                        new Lamp(0xFFB070, 0.75 * weight * flick, 5, Optional.empty(), 0.35, 0, false, 0));
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            var signs = guests.stream().map(g -> g.sign).toList();
            sky.draw(e.getCamera(), signs, flying >= 0 && flown < 1 ? flight() : null, clock);
        }
    }

    private void light(RenderLevelStageEvent e, String who, Vec3 at, Lamp lamp) {
        Vec3 from = at.subtract(e.getCamera().getPosition());
        tools.lights().add(who, from.toVector3f(), new Vec3(0, 1, 0).toVector3f(), lamp);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (veil > 0.004) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF03060F, veil));
    }
}
