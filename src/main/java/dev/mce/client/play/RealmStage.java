package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.MceSounds;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Lamp;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Worlds to choose from (D233): each is a piece of its own land that hangs in the night. The one in front is lit and
 * turns, the others wait beside it; a locked one stands still in the moonlight, chained round, with the lock to whoever
 * looks. One that has been unlocked since it was seen last opens before their eyes.
 */
final class RealmStage extends BlockScene implements LitPaint.Place {
    private static final double FOV = 38;
    private static final Vec3 EYE = new Vec3(0, 3.1, 10.2), AIM = new Vec3(0, -0.55, 0);
    /** How far the ring of islands reaches, and the angle between two of them. */
    private static final double RING = 7.4, STEP = 0.66;

    private static final float LARGE = 0.33f, SMALL = 0.22f;
    private static final Lamp COLD = far(0x5B80EA, 2.6), FAINT = far(0x9FB2D6, 0.9);
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    static final int BLUE = 0x6FB4FF;
    /** Worlds that were shut when this player looked last. */
    private static final Set<String> SHUT = new HashSet<>();

    /** One world. */
    static final class Isle {
        final JsonObject about;
        private JsonObject blocks;
        private IsleLook look;
        private RealmLock lock;
        /** 0 to 1: it is there; it is the one in front; it is open. */
        private float there, front, open;
        /** How much light it takes; 0 while that is not known. */
        private float needs;
        /** How it is turned while it is shut. */
        private double still;

        Isle(JsonObject about) {
            this.about = about;
        }

        boolean is(String what) {
            return about.has(what) && about.get(what).getAsBoolean();
        }

        String word(String what) {
            return about.has(what) ? about.get(what).getAsString() : "";
        }

        /** The player may go there now. */
        boolean ready() {
            return word("state").equals("open") && !is("nowhere") && !is("here");
        }

        boolean dark() {
            return !word("state").equals("open") || is("nowhere");
        }

        int color() {
            return about.has("color") ? about.get("color").getAsInt() : BLUE;
        }
    }

    final Map<String, Isle> all = new LinkedHashMap<>();
    /** Which one is in front, and where the ring is on its way there. */
    private int at;

    private double turn, spin, push;

    RealmStage(PlayTools tools) {
        super(tools);
    }

    @Override
    protected String name() {
        return "realms";
    }

    @Override
    protected Map<String, Vec3> handles() {
        return Map.of();
    }

    @Override
    protected Vec3 eye() {
        return EYE;
    }

    @Override
    protected Vec3 aim() {
        return AIM;
    }

    @Override
    protected double wide() {
        return FOV;
    }

    @Override
    protected BlockLand make() {
        return BlockLand.of("realms");
    }

    // --- what is there ---

    void open(JsonArray list, JsonArray isles) {
        come();
        all.clear();
        at = 0;
        news(list, isles);
        List<Isle> now = list();
        for (int i = now.size() - 1; i >= 0; i--) if (now.get(i).ready()) at = i; // the first one the player can go to
        for (int i = now.size() - 1; i >= 0; i--) if (now.get(i).ready() && now.get(i).open < 1) at = i; // or a new one
        turn = at;
        spin = push = 0;
        MceSounds.play("night_in", 0.9f, 0.45f);
    }

    /** Something is different, or more of the pictures have come. */
    void news(JsonArray list, JsonArray isles) {
        Map<String, Isle> was = new LinkedHashMap<>(all);
        all.clear();
        list.forEach(e -> {
            Isle x = new Isle(e.getAsJsonObject()), old = was.remove(x.word("id"));
            if (old != null) {
                x.blocks = old.blocks;
                x.look = old.look;
                x.lock = old.lock;
                x.there = old.there;
                x.front = old.front;
                x.open = old.open;
                x.still = old.still;
            } else x.open = x.dark() || SHUT.contains(x.word("id")) ? 0 : 1;
            if (x.dark()) SHUT.add(x.word("id"));
            all.put(x.word("id"), x);
        });
        was.values().forEach(RealmStage::close);
        isles.forEach(e -> {
            Isle x = all.get(e.getAsJsonObject().get("id").getAsString());
            if (x != null) x.blocks = e.getAsJsonObject().getAsJsonObject("isle");
        });
        at = Mth.clamp(at, 0, Math.max(0, all.size() - 1));
    }

    private static void close(Isle x) {
        if (x.look != null) x.look.close();
        x.look = null;
    }

    @Override
    protected void gone() {
        all.values().forEach(RealmStage::close);
    }

    Isle front() {
        int i = 0;
        for (Isle x : all.values()) if (i++ == at) return x;
        return null;
    }

    int at() {
        return at;
    }

    void go(int to) {
        int now = Mth.clamp(to, 0, Math.max(0, all.size() - 1));
        if (now == at) return;
        at = now;
        MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f + 0.08f * at, 0.5f);
    }

    /** The one in front is turned by hand. */
    void turn(double by) {
        push = by * 1.2;
        spin += by;
    }

    void look(float x, float y) {
        mouse(x, y);
    }

    // --- where they are ---

    private Vec3 place(int i) {
        double a = (i - turn) * STEP;
        return new Vec3(Math.sin(a) * RING, 0.35 * (Math.cos(a) - 1) + 0.1 * Math.sin(clock * 0.7 + i * 1.9), (Math.cos(a) - 1) * RING * 0.75);
    }

    private float size(Isle x) {
        float in = 1 - (float) Math.pow(1 - x.there, 3);
        return Mth.lerp(x.front, SMALL, LARGE) * (0.6f + 0.4f * in);
    }

    private double yaw(Isle x, int i) {
        double own = x.look == null ? 0 : x.look.yaw, free = Math.toRadians(own + 180 + 28) + (spin + clock * 0.09) * (0.35 + 0.65 * x.front) + i * 0.8;
        if (x.open >= 1) return free;
        double shut = x.still + 0.07 * Math.sin(clock * 0.35 + i) + 0.75 * x.front * Math.tanh(spin * 0.9);
        double k = Mth.clamp((x.open - 0.7) / 0.3, 0, 1);
        k = k * k * (3 - 2 * k);
        return shut + k * (Math.IEEEremainder(free - shut, 2 * Math.PI)); // the shorter way round
    }

    /** Left, top, right, bottom of an island on the screen. */
    float[] box(int i) {
        Vec3 c = place(i);
        double r = 0.5, low = 0.4, near = 0; // the lock hangs before the land, so it is seen lower
        int k = 0;
        for (Isle x : all.values())
            if (k++ == i) {
                r = size(x) * 6;
                low = r * 0.8;
                if (x.lock != null && x.open < 1 && -x.lock.low() * size(x) > low) {
                    low = -x.lock.low() * size(x);
                    near = Math.hypot(x.lock.hangs.x, x.lock.hangs.z) * size(x);
                }
            }
        float[] a = spot(c.add(-r, r * 0.9, 0)), b = spot(c.add(r, 0, 0)), under = spot(c.add(0, -low, near));
        return new float[] {a[0], a[1], b[0], under[1]};
    }

    private interface Each {
        void see(Isle x, Vec3 at, double yaw, float size);
    }

    private void each(Each does) {
        int i = 0;
        for (Isle x : all.values()) {
            if (Math.abs(i - turn) < 2.6 && x.there > 0) does.see(x, place(i), yaw(x, i), size(x));
            i++;
        }
    }

    // --- time ---

    @Override
    protected void step(float dt) {
        turn += (at - turn) * Math.min(1, dt * 6);
        spin += push * dt;
        push *= Math.max(0, 1 - dt * 3);
        int i = 0;
        boolean built = false;
        for (Isle x : all.values()) {
            if (x.look == null && x.blocks != null && !built && seen() > 0.2) { // one in a frame
                x.look = new IsleLook(x.blocks);
                x.still = Math.toRadians(x.look.yaw + 180 + 28);
                if (x.open < 1) x.lock = new RealmLock(x.look, -x.still);
                built = true;
            }
            if (x.look != null) x.there = Math.min(1, x.there + dt * 1.6f);
            x.front = Mth.clamp(x.front + (i == at ? dt * 3.2f : -dt * 3.2f), 0, 1);
            opens(x, dt);
            i++;
        }
    }

    /** It opens only while it is looked at, a little after it has come. */
    private void opens(Isle x, float dt) {
        if (x.dark()) {
            if (x.open > 0 && x.lock == null && x.look != null) x.lock = new RealmLock(x.look, -x.still);
            x.open = Math.max(0, x.open - dt * 2);
            return;
        }
        if (x.open >= 1 || x.lock == null || x.open == 0 && (x.front < 1 || x.there < 1 || seen() < 1)) return;
        float was = x.open;
        x.open = Math.min(1, x.open + dt * 0.42f);
        if (was == 0) {
            SHUT.remove(x.word("id"));
            MceSounds.play(SoundEvents.IRON_TRAPDOOR_OPEN, 0.7f, 0.8f);
        }
        if (was < 0.22 && x.open >= 0.22) MceSounds.play(SoundEvents.CHAIN_BREAK, 0.6f, 1);
        if (was < 0.5 && x.open >= 0.5) MceSounds.play(SoundEvents.CHAIN_FALL, 0.7f, 0.8f);
        if (was < 0.7 && x.open >= 0.7) MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 0.8f);
    }

    /** From 0 to 1: how much of its own light it has, which comes when the chain is off. */
    private static double alive(Isle x) {
        return Mth.clamp((x.open - 0.45) / 0.55, 0, 1);
    }

    // --- the picture ---

    @Override
    void render(RenderLevelStageEvent e) {
        if (on() && e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) isles(e, false);
        super.render(e);
        if (on() && e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) isles(e, true);
    }

    private void isles(RenderLevelStageEvent e, boolean clear) {
        Matrix4f see = see(e);
        each((x, at, yaw, size) -> {
            if (x.look != null) x.look.draw(put(new Matrix4f(see), at, yaw, size), e.getProjectionMatrix(), clear);
        });
    }

    private static Matrix4f put(Matrix4f m, Vec3 at, double yaw, float size) {
        return m.translate((float) at.x, (float) at.y, (float) at.z).rotateY((float) yaw).scale(size);
    }

    @Override
    protected void things(PoseStack pose, MultiBufferSource to) {
        each((x, at, yaw, size) -> {
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            if (x.look != null) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotation((float) yaw));
                pose.scale(size, size, size);
                x.look.bodies(pose, to);
                if (x.open < 1 && x.lock != null) x.lock.draw(pose, to, x.open, clock);
                pose.popPose();
            }
            pose.popPose();
        });
    }

    /** Sparks of its colour rise around the one in front. */
    @Override
    protected void shine(PoseStack pose, MultiBufferSource to) {
        var v = to.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        each((x, at, yaw, size) -> {
            if (x.front < 0.05 || x.open < 0.7) return;
            var m = pose.last();
            for (int i = 0; i < 26; i++) {
                double life = (clock * (0.05 + (i * 7 % 5) * 0.012) + i * 0.618) % 1, a = i * 2.39996 + clock * 0.12, r = size * (6.4 + (i * 13 % 7) * 0.35);
                float px = (float) (at.x + Math.cos(a) * r), py = (float) (at.y - 1.7 + life * 4.2), pz = (float) (at.z + Math.sin(a) * r);
                float s = 0.011f + (i % 3) * 0.004f, seen = (float) Math.sin(Math.PI * life) * x.front * x.open;
                int c = (int) (seen * 200) << 24 | x.color();
                for (int k = 0; k < 4; k++)
                    v.addVertex(m, px + (k == 1 || k == 2 ? s : -s), py + (k > 1 ? s : -s), pz).setColor(c).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(m, 0, 0, 1);
            }
        });
    }

    // --- the light ---

    @Override
    protected void lamps(StoryLights lights, Vec3 o) {
        lights.faint("cold", o.add(-6, 7, 5).toVector3f(), COLD);
        lights.faint("faint", o.add(2, 4, 10).toVector3f(), FAINT);
        each((x, at, yaw, size) -> {
            if (x.look == null) return;
            if (x.needs == 0) x.needs = x.look.needs();
            double much = x.there * alive(x) * x.needs, shut = x.there * (1 - alive(x)) * x.needs;
            StoryLights.Room room = x.look.room(put(new Matrix4f().translation(o.toVector3f()), at, yaw, size));
            double alive = 0.97 + 0.03 * Math.sin(clock * 1.7);
            if (much > 0.02) {
                Vec3 key = at.add(-1.9, 3.1, 2.7);
                lights.add(x.word("id"), o.add(key).toVector3f(), lamp(0xFFDDB0, (1.6 + 2.6 * x.front) * much * alive, 10), room);
                lights.add(x.word("id") + " own", o.add(at.add(2.3, 0.2, -1.7)).toVector3f(), lamp(x.color(), (0.8 + 1.5 * x.front) * much, 7), room);
            }
            if (shut > 0.02) moon(x, lights, o, at, yaw, size, shut, room);
            for (IsleLook.Glow g : x.look.glows) {
                double c = Math.cos(yaw), s = Math.sin(yaw);
                Vec3 in = new Vec3(g.at().x * c + g.at().z * s, g.at().y, g.at().z * c - g.at().x * s).scale(size);
                Lamp l = g.lamp();
                lights.add(g, o.add(at).add(in).toVector3f(), new Lamp(l.color(), l.power() * 0.8 * much, l.range() * size, Optional.empty(), 0.35, 0.1, false, l.flicker()), room);
            }
        });
    }

    /** A shut world: the moon from above, a cold edge from behind, and a small warm lamp before the lock. */
    private void moon(Isle x, StoryLights lights, Vec3 o, Vec3 at, double yaw, float size, double much, StoryLights.Room room) {
        lights.add(x.word("id") + " moon", o.add(at.add(-2.0, 3.2, 1.9)).toVector3f(), lamp(0x86A4E8, (1.7 + 1.5 * x.front) * much, 10), room);
        lights.add(x.word("id") + " edge", o.add(at.add(1.8, 2.3, -3.0)).toVector3f(), lamp(0x6F8CF0, (1.2 + 1.6 * x.front) * much, 9), room);
        if (x.lock == null) return;
        Vec3 h = x.lock.hangs.scale(size);
        double c = Math.cos(yaw), s = Math.sin(yaw);
        Vec3 by = at.add(h.x * c + h.z * s - 0.75, h.y + 0.35, h.z * c - h.x * s + 1.35);
        lights.faint(x.word("id") + " lock", o.add(by).toVector3f(), far(0xFFDDB4, (0.25 + 0.45 * x.front) * much / x.needs));
    }

    private static Lamp lamp(int color, double power, double range) {
        return new Lamp(color, power, range, Optional.empty(), 0.35, 0, true, 0);
    }

    /** What falls on a plate there: the light of the one in front. */
    @Override
    public void light(float x, float y, float power, float[] out) {
        out[0] = 0.62f;
        out[1] = 0.62f;
        out[2] = 0.70f;
        Isle f = front();
        if (!on() || f == null) return;
        var w = Minecraft.getInstance().getWindow();
        float k = Math.max(0, 1 - (float) Math.hypot(x - w.getGuiScaledWidth() / 2f, y - w.getGuiScaledHeight() * 0.5f) / (w.getGuiScaledHeight() * 0.75f)) * 0.55f * power * (0.3f + 0.7f * (float) alive(f));
        int c = f.color();
        for (int i = 0; i < 3; i++) out[i] = Math.min(1, out[i] + k * (0.65f + 0.35f * (c >> (16 - 8 * i) & 255) / 255f));
    }

    List<Isle> list() {
        return new ArrayList<>(all.values());
    }
}
