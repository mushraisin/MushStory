package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.SkyEvent;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Power;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.Zones;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

/** Places without weight, rays and shields as a player sees and feels them (D282); the author looks at one in the picture. */
final class PowerView extends PlayView {
    /** Ticks between two strikes against a shield, and how far an arm reaches. */
    private static final int STRIKES = 6;

    private static final double REACH = 4.5;
    /** Ticks one in the picture stands before it begins anew. */
    private static final int SHOWN = 220;

    private final Map<Integer, SeenPower> all = new LinkedHashMap<>();
    private final Map<Integer, Boolean> outside = new LinkedHashMap<>();
    private final Drift drift = new Drift();
    private final Crumbs crumbs = new Crumbs();
    private final Jolts jolts = new Jolts();
    private final MachineHands hands;
    private final RandomSource random = RandomSource.create();
    private final StoryLights lights;
    private SeenPower look;
    private JsonObject shown;
    private int rests;

    private final PlayTools tools;

    PowerView(PlayTools tools) {
        this.tools = tools;
        lights = tools.lights();
        hands = new MachineHands(tools.text(), lights, jolts);
        tools.anims().borne = this::borne;
    }

    void listen(IEventBus modBus, IEventBus bus) {
        modBus.addListener(RegisterShadersEvent.class, PowerPaint::register);
        modBus.addListener(RegisterShadersEvent.class, TapePicture::register);
        bus.addListener(dev.mce.client.SightEvent.Seen.class, e -> e.hidden |= seen().stream().anyMatch(p -> p.more instanceof SeenHaunt h && h.moves(e.who)));
        bus.addListener(EventPriority.LOWEST, SkyEvent.Done.class, e -> PowerPaint.draw(e.view, seen()));
    }

    private List<SeenPower> seen() {
        List<SeenPower> out = new ArrayList<>(all.values());
        if (look != null) out.add(look);
        return out;
    }

    // --- news ---

    @Override
    void on(JsonObject o) {
        if (o.has("look")) {
            if (o.equals(shown)) return;
            SeenPower was = look;
            look = SeenPower.of(o);
            shown = o;
            takes(look, was, o);
            // while one pulls at a number it goes on
            if (look != null && was != null && was.what.getClass() == look.what.getClass()) look.age = Math.min(was.age, look.comes() + 30);
            return;
        }
        int id = o.get("id").getAsInt();
        SeenPower had = all.get(id);
        if (!o.has("what")) {
            if (had == null) return;
            had.news(o);
            if (had.machine != null && had.machine.news(o)) hands.shot(had);
            if (o.has("hit")) struck(vec(o.getAsJsonArray("hit")), o.get("hard").getAsFloat());
            return;
        }
        SeenPower p = SeenPower.of(o);
        if (p == null) return;
        takes(p, had, o);
        if (had != null && had.machine != null && p.machine != null) p.machine.keeps(had.machine);
        all.put(id, p);
        if (had == null && p.age < 10) begins(p);
        if (had != null && had.gone < 0 && p.gone >= 0) ends(p);
    }

    @Override
    void off(JsonObject o) {
        if (o.has("id")) {
            close(all.remove(o.get("id").getAsInt()));
            outside.remove(o.get("id").getAsInt());
        } else {
            close(look);
            look = null;
            shown = null;
        }
    }

    private void takes(SeenPower p, SeenPower was, JsonObject o) {
        if (p != null) p.more(tools, o);
        if (p != null && was != null && p.more != null && was.more != null) p.more.keeps(was.more);
        close(was);
    }

    private static void close(SeenPower p) {
        if (p != null && p.more != null) p.more.close();
    }

    String describe() {
        StringBuilder out = new StringBuilder();
        for (SeenPower p : all.values()) if (p.more != null) out.append(p.more.describe());
        return out.toString();
    }

    @Override
    void reset() {
        seen().forEach(PowerView::close);
        all.clear();
        outside.clear();
        look = null;
        shown = null;
        drift.reset();
        hands.reset();
        crumbs.forget();
        jolts.reset();
    }

    // --- what is heard ---

    private static void sound(Vec3 at, SoundEvent s, float loud, float pitch) {
        Minecraft.getInstance().level.playLocalSound(at.x, at.y, at.z, s, SoundSource.AMBIENT, loud, pitch, false);
    }

    private void begins(SeenPower p) {
        if (p.machine != null || p.more != null) return;
        sound(p.what instanceof Power.Dome ? near(p) : p.at, SoundEvents.BEACON_ACTIVATE, 3, p.what instanceof Power.Ray ? 0.6f : 1.1f);
    }

    private void ends(SeenPower p) {
        if (p.machine != null || p.more != null) return;
        Vec3 at = near(p);
        sound(at, SoundEvents.BEACON_DEACTIVATE, 3, p.what instanceof Power.Ray ? 0.7f : 1);
        if (!p.broken || !(p.what instanceof Power.Dome d)) return;
        for (int i = 0; i < 3; i++) sound(at, SoundEvents.GLASS_BREAK, 3, 0.5f + 0.15f * i);
        sound(at, SoundEvents.AMETHYST_BLOCK_BREAK, 3, 0.5f);
        jolts.hit(at, 1.6f);
        var dust = new DustParticleOptions(tone(d.color()), 1.6f);
        for (int i = 0; i < 220; i++) { // what is left of its cells falls down
            double up = random.nextDouble(), turn = random.nextDouble() * Math.PI * 2, wide = Math.sqrt(1 - up * up) * d.radius();
            Minecraft.getInstance().level.addParticle(dust, true, p.at.x + Math.cos(turn) * wide, p.at.y + up * d.radius(), p.at.z + Math.sin(turn) * wide, 0, -0.4, 0);
        }
    }

    private void struck(Vec3 at, float hard) {
        sound(at, SoundEvents.AMETHYST_BLOCK_HIT, 0.8f + 1.6f * hard, 0.9f + random.nextFloat() * 0.2f);
        sound(at, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5f + 1.2f * hard, 1.2f - 0.5f * hard);
    }

    private static Vector3f tone(int c) {
        return new Vector3f((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
    }

    /** The place of it nearest to the player. */
    private static Vec3 near(SeenPower p) {
        Vec3 me = Minecraft.getInstance().player.getEyePosition();
        return switch (p.what) {
            case Power.Dome d -> p.at.add(me.subtract(p.at).normalize().scale(d.radius()));
            case Power.Ray r -> {
                Vec3 way = p.foot(1).subtract(p.from);
                yield p.from.add(way.scale(Math.clamp(me.subtract(p.from).dot(way) / Math.max(1e-6, way.lengthSqr()), 0, 1)));
            }
            default -> p.at;
        };
    }

    // --- all the time ---

    @Override
    void tick(LocalPlayer p, boolean free) {
        jolts.tick();
        if (quiet > 0) quiet--;
        SeenPower bears = null;
        String who = p.getStringUUID();
        for (var e : all.entrySet()) {
            SeenPower s = e.getValue();
            s.tick();
            if (s.more != null) s.more.tick(p);
            if (s.what instanceof Power.Ray r) strikes(p, s, r);
            if (s.age % 78 == 20 && s.gone < 0 && (s.what instanceof Power.Ray || s.what instanceof Power.Dome)) {
                Vec3 at = near(s);
                if (at.distanceToSqr(p.position()) < 24 * 24) sound(at, SoundEvents.BEACON_AMBIENT, 0.9f, s.what instanceof Power.Ray ? 0.55f : 1.3f);
            }
            if (s.what instanceof Power.Dome d && d.players()) keeps(p, e.getKey(), s, d);
            boolean lifts = s.what instanceof Power.Weightless || s.what instanceof Power.Ray r && r.lifts();
            if (lifts && s.in(p.position(), who)) bears = s;
        }
        drift.tick(p, bears);
        hands.tick(p, free, all);
        if (look != null) shows();
    }

    private void strikes(LocalPlayer p, SeenPower s, Power.Ray r) {
        Vec3 foot = s.foot(1);
        if (s.age == s.comes() + 1) {
            jolts.hit(foot, (float) Math.min(2.4, 0.6 + r.width() * 0.3));
            sound(foot, SoundEvents.WARDEN_SONIC_BOOM, 3, 0.7f);
        }
    }

    /** One of the picture goes on and on. */
    private void shows() {
        look.tick();
        if (look.more != null) {
            look.more.tick(Minecraft.getInstance().player);
            return;
        }
        if (look.machine != null) {
            hands.shows(look);
            return;
        }
        if (look.what instanceof Power.Dome d) {
            if (look.age > look.comes() && look.age % 24 == 0) {
                double a = random.nextDouble() * 6.28, up = 0.15 + 0.6 * random.nextDouble(), wide = Math.sqrt(1 - up * up);
                JsonObject hit = new JsonObject();
                hit.add("hit", json(look.at.add(Math.cos(a) * wide * d.radius(), up * d.radius(), Math.sin(a) * wide * d.radius())));
                hit.addProperty("hard", 0.8);
                if (d.strength() > 0) hit.addProperty("left", d.strength() * Math.max(0.15, 1 - (look.age - look.comes()) / (double) SHOWN));
                look.news(hit);
            }
        }
        if (look.what instanceof Power.Ray r && r.goes() && look.age > look.comes()) {
            double turn = (look.age - look.comes()) * r.pace() / 20 / r.wander();
            JsonObject to = new JsonObject();
            to.add("to", json(look.at.add(Math.cos(turn) * r.wander(), 0, Math.sin(turn) * r.wander())));
            look.news(to);
        }
        if (look.age < look.comes() + SHOWN || look.what instanceof Power.Weightless || ++rests < 20) return;
        rests = 0;
        look = SeenPower.of(shown);
    }

    // --- a shield keeps the player out ---

    private int quiet;

    private void keeps(LocalPlayer p, int id, SeenPower s, Power.Dome d) {
        boolean belongs = s.in(p.position(), "") == d.inward();
        boolean was = Boolean.TRUE.equals(outside.put(id, belongs || !s.works()));
        if (!s.works() || belongs || !was || Zones.free(p, p.isCreative())) return;
        double r = d.radius() + (d.inward() ? -0.35 : 0.35), y = Math.clamp(p.getY() - s.at.y, -r, r), wide = Math.sqrt(Math.max(0, r * r - y * y));
        double x = p.getX() - s.at.x, z = p.getZ() - s.at.z, far = Math.hypot(x, z);
        if (far < 1e-3) return;
        outside.put(id, true);
        Vec3 out = new Vec3(x / far, 0, z / far).scale(d.inward() ? -1 : 1), v = p.getDeltaMovement();
        p.setPos(s.at.x + x / far * wide, p.getY(), s.at.z + z / far * wide);
        p.setDeltaMovement(v.subtract(out.scale(Math.min(0, v.dot(out)))));
        if (quiet > 0) return;
        quiet = 8;
        Vec3 at = s.at.add(p.position().add(0, 1.1, 0).subtract(s.at).normalize().scale(d.radius()));
        s.blows.add(new SeenPower.Blow(at, 0.3f));
        if (s.blows.size() > 8) s.blows.removeFirst();
        sound(at, SoundEvents.AMETHYST_BLOCK_HIT, 0.5f, 1.4f);
    }

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        if (hands.use(e)) return;
        for (SeenPower s : List.copyOf(all.values())) if (s.more != null && s.more.use(e)) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!e.isAttack() || p == null || p.isSpectator()) return;
        Vec3 eye = p.getEyePosition(), way = p.getLookAngle();
        for (var one : all.entrySet()) {
            SeenPower s = one.getValue();
            if (!(s.what instanceof Power.Dome d) || !d.players() || !s.works()) continue;
            boolean within = s.in(eye, "");
            if (within != d.inward()) continue;
            Vec3 to = s.at.subtract(eye);
            double b = to.dot(way), c = b * b - to.lengthSqr() + d.radius() * d.radius();
            double far = c < 0 ? 99 : within ? b + Math.sqrt(c) : b - Math.sqrt(c);
            boolean before = mc.hitResult != null && mc.hitResult.getType() != net.minecraft.world.phys.HitResult.Type.MISS && mc.hitResult.getLocation().distanceTo(eye) < far;
            if (far < 0 || far > REACH || before) continue;
            e.setCanceled(true);
            e.setSwingHand(quiet <= 0);
            if (quiet > 0) return;
            quiet = STRIKES;
            JsonObject o = new JsonObject();
            o.addProperty("strike", one.getKey());
            send("power", o);
            return;
        }
    }

    @Override
    void input(MovementInputUpdateEvent e) {
        drift.input(e);
        hands.input(e);
    }

    @Override
    void placed(dev.mce.client.CameraPlacedEvent e) {
        hands.placed(e);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        hands.fov(e);
    }

    @Override
    void render(net.minecraft.client.gui.GuiGraphics g, float partial) {
        hands.render(g);
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui) return;
        for (SeenPower s : all.values()) {
            var does = s.more == null ? List.<dev.mce.client.ui.Keys.Does>of() : s.more.keys();
            if (does.isEmpty()) continue;
            dev.mce.client.ui.Keys.row(g, mc.font, g.guiWidth() / 2, g.guiHeight() - dev.mce.client.ui.Keys.LOW, s.more.keysShown(), does);
            return;
        }
    }

    /** Both hands of the player are at a machine. */
    boolean full() {
        return hands.holds();
    }

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        jolts.angles(e);
        drift.angles(e);
    }

    // --- the picture ---

    @Override
    void world(RenderLevelStageEvent e) {
        if (all.isEmpty() && look == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) shine(e, partial);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) motes(e, partial);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) hands.rays(e, seen(), partial);
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        hands.world(e, seen(), partial);
        var to = Minecraft.getInstance().renderBuffers().bufferSource();
        for (SeenPower p : seen()) {
            if (p.more == null) continue;
            p.more.draw(e, e.getCamera().getPosition(), partial, to);
            to.endBatch();
        }
        for (SeenPower p : seen()) if (p.what instanceof Power.Weightless w && !w.self() && w.crumbs()) crumbs.draw(e, p, w, partial);
    }

    /** A ray lights the place it strikes, a shield all that is under it a little. */
    private void shine(RenderLevelStageEvent e, float partial) {
        hands.shine(e, seen(), partial);
        Vec3 eye = e.getCamera().getPosition();
        for (SeenPower p : seen()) {
            float there = p.come(partial) * (1 - p.away(partial));
            if (p.what instanceof Power.Ray r && p.since(partial) >= 0) {
                Vec3 at = p.foot(partial).add(0, 1.4, 0).subtract(eye);
                lights.add(p, at.toVector3f(), new Vector3f(0, 1, 0), lamp(r.color(), 2.4 * there, Math.min(40, 9 + r.width() * 4), 0.25));
            } else if (p.what instanceof Power.Dome d) {
                Vec3 at = p.at.add(0, d.radius() * 0.6, 0).subtract(eye);
                lights.add(p, at.toVector3f(), new Vector3f(0, 1, 0), lamp(d.color(), 0.7 * there, Math.min(48, d.radius() * 1.5), 0));
            } else if (p.more != null && p.more.glows() != null) {
                Vec3 at = p.more.glows().subtract(eye);
                lights.add(p, at.toVector3f(), new Vector3f(0, 1, 0), p.more.lamp());
            }
        }
    }

    /** Bright dots go up around a ray, each on a way of its own. */
    private void motes(RenderLevelStageEvent e, float partial) {
        Vec3 eye = e.getCamera().getPosition();
        var to = Minecraft.getInstance().renderBuffers().bufferSource();
        BeamLight dots = null;
        for (SeenPower p : seen()) {
            if (!(p.what instanceof Power.Ray r) || p.since(partial) < 0) continue;
            Vec3 foot = p.foot(partial), on = p.from.subtract(foot);
            if (foot.distanceToSqr(eye) > 64 * 64) continue;
            double high = Math.min(18, on.length()), t = p.age + partial;
            on = on.normalize();
            if (dots == null) dots = new BeamLight(e.getPoseStack(), to.getBuffer(dev.mce.client.ui.Cuboids.shine()), eye, (float) t);
            int n = (int) Math.min(90, 26 + r.width() * 12);
            for (int i = 0; i < n; i++) {
                double own = i * 0.618 % 1, other = i * 0.7548 % 1, at = (t * (0.006 + 0.012 * other) + own) % 1, turn = own * 40 + t * 0.03 * (other - 0.3);
                double wide = r.width() * (0.42 + 0.75 * other) * (1 - 0.35 * at);
                Vec3 dot = foot.add(on.scale(at * high)).add(Math.cos(turn) * wide, 0, Math.sin(turn) * wide);
                float much = (float) (Math.sin(Math.PI * at) * (1 - p.away(partial)));
                dots.mote(dot, 0.7f + 1.3f * (float) (i * 0.5698 % 1), BeamThings.mix(r.color(), 0xFFFFFF, 0.35f), much);
            }
        }
        if (dots != null) to.endBatch(dev.mce.client.ui.Cuboids.shine());
    }

    private static Lamp lamp(int color, double power, double range, double haze) {
        return new Lamp(color, Math.max(0, power), range, Optional.empty(), 0.35, haze, true, 0);
    }

    /** Characters hang over their place and sway. */
    private Vec3 borne(NpcEntity npc, float partial) {
        for (SeenPower p : all.values()) {
            if (!(p.what instanceof Power.Weightless w) || w.self() || p.at.subtract(npc.position()).horizontalDistance() > w.radius() || Math.abs(npc.getY() - p.at.y) > w.high()) continue;
            double much = PowerPaint.soft(p.come(partial) * (1 - p.away(partial))), t = p.age + partial, own = npc.getId() * 0.618 % 1 * 6.28;
            return new Vec3(0.12 * Math.sin(t * 0.023 + own), 0.55 + 0.35 * Math.sin(own * 3) * 0.5 + 0.14 * Math.sin(t * 0.045 + own), 0.12 * Math.cos(t * 0.019 + own)).scale(much);
        }
        return Vec3.ZERO;
    }
}
