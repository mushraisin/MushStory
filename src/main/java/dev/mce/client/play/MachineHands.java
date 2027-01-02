package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.light.StoryLights;
import dev.mce.client.ui.Cuboids;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.data.model.Effort;
import dev.mce.data.model.Gun;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.power.Guns;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

/** What a player does at a large weapon and at something heavy, and how both look (D283). */
final class MachineHands {
    /** Ticks the keys are named after one has taken hold of a weapon. */
    private static final int NAMED = 160;
    /** From here on one sees that others need help. */
    private static final double SEEN = 20, ASKED = 5;
    /** So far before a handle one stands. */
    private static final double BEFORE = 1.2;

    private static final class Fly {
        Vec3 at, was, way;
        final Gun gun;
        int age;

        Fly(Vec3 at, Vec3 way, Gun gun) {
            this.at = was = at;
            this.way = way;
            this.gun = gun;
        }
    }

    private final UnaryOperator<String> text;
    private final StoryLights lights;
    private final Jolts jolts;
    private final List<Fly> flies = new ArrayList<>();

    private int mine = -1, near = -1, handle = -1, held, asked;
    private SeenPower gun, effort, at, bar;
    private boolean asks;
    private float hint, zoom, zoomWas, shown;

    MachineHands(UnaryOperator<String> text, StoryLights lights, Jolts jolts) {
        this.text = text;
        this.lights = lights;
        this.jolts = jolts;
    }

    void reset() {
        mine = near = handle = -1;
        gun = effort = at = bar = null;
        asks = false;
        held = 0;
        hint = zoom = zoomWas = shown = 0;
        flies.clear();
    }

    /** The player has both hands full. */
    boolean holds() {
        return gun != null || effort != null;
    }

    private static void send(int id, String field, Object what) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        if (what instanceof Integer i) o.addProperty(field, i);
        else o.addProperty(field, what.toString());
        PlayView.send("power", o);
    }

    // --- news ---

    void shot(SeenPower p) {
        SeenMachine m = p.machine;
        Gun g = (Gun) p.what;
        Vec3 end = Guns.pivot(m.at).add(m.way.scale(Gun.MUZZLE));
        m.look().sound("shot", end, 3);
        boolean own = p == gun;
        jolts.hit(own ? 0.9f : 0);
        if (g.burst() > 0 && !own) jolts.hit(end, 0.5f);
        var level = Minecraft.getInstance().level;
        if (m.look().smokes("shot"))
            for (int i = 0; i < 26; i++) {
                double k = 0.05 + 0.35 * level.random.nextDouble();
                Vec3 v = m.way.scale(k).add(new Vec3(level.random.nextGaussian(), level.random.nextGaussian(), level.random.nextGaussian()).scale(0.035));
                level.addParticle(i % 5 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, true, end.x, end.y, end.z, v.x, v.y, v.z);
            }
        if (m.struck != null)
            for (int i = 0; i < 24; i++)
                level.addParticle(ParticleTypes.END_ROD, true, m.struck.x, m.struck.y, m.struck.z, level.random.nextGaussian() * 0.12, level.random.nextGaussian() * 0.12, level.random.nextGaussian() * 0.12);
    }

    // --- all the time ---

    void tick(LocalPlayer p, boolean free, Map<Integer, SeenPower> all) {
        zoomWas = zoom;
        if (asked > 0) asked--;
        String who = p.getStringUUID();
        SeenPower gunNow = null, effortNow = null;
        near = handle = -1;
        at = bar = null;
        double best = Guns.TAKES, close = SEEN;
        for (var e : all.entrySet()) {
            SeenPower s = e.getValue();
            SeenMachine m = s.machine;
            if (m == null) continue;
            if (s.gone < 0 && m.user.equals(who)) {
                gunNow = s;
                mine = e.getKey();
            }
            if (s.gone < 0 && m.holds.containsKey(who) && !m.finished) {
                effortNow = s;
                mine = e.getKey();
            }
            if (!free || s.gone >= 0 || s.come(0) < 1 || p.isSpectator()) continue;
            if (s.what instanceof Gun && m.user.isEmpty()) {
                double far = looks(p, s.at.add(0, 1.2, 0), Guns.TAKES);
                if (far < best) {
                    best = far;
                    near = e.getKey();
                    handle = -1;
                    at = s;
                }
            }
            if (!(s.what instanceof Effort) || m.finished) continue;
            for (int i = 0; i < m.places.size(); i++) {
                double off = m.places.get(i).distanceTo(p.position());
                if (off < (m.done > 0 || !m.holds.isEmpty() ? close : Math.min(close, ASKED))) {
                    close = off;
                    bar = s;
                }
                if (m.holds.containsValue(i)) continue;
                double far = looks(p, m.places.get(i).add(0, 1.1, 0), Effort.NEAR + 0.6);
                if (far >= best) continue;
                best = far;
                near = e.getKey();
                handle = i;
                at = s;
            }
        }
        if (gunNow != gun) held = 0;
        gun = gunNow;
        effort = effortNow;
        if (effort != null) bar = effort;
        boolean quiet = Minecraft.getInstance().screen != null;
        if (gun != null) aims(p, quiet);
        pushes(p, quiet);
        for (SeenPower s : all.values()) if (s.machine != null && s.gone < 0 && s != gun && s != effort) solid(p, s);
        boolean names = gun != null ? held < NAMED : effort == null && at != null;
        hint = Mth.clamp(hint + (names && !quiet ? 0.2f : -0.15f), 0, 1);
        shown = Mth.clamp(shown + (bar != null ? 0.15f : -0.15f), 0, 1);
        flies.removeIf(f -> {
            f.was = f.at;
            f.at = f.at.add(f.way);
            f.way = f.way.add(0, -0.012, 0);
            return ++f.age > 60;
        });
    }

    /** How far it is when the player looks there, else a lot. */
    private static double looks(LocalPlayer p, Vec3 to, double most) {
        Vec3 way = to.subtract(p.getEyePosition());
        double far = Math.hypot(way.x, way.z);
        return far < most && Math.abs(way.y) < 2.5 && p.getLookAngle().dot(way.normalize()) > 0.55 ? far : 99;
    }

    private void aims(LocalPlayer p, boolean quiet) {
        Minecraft mc = Minecraft.getInstance();
        Gun g = (Gun) gun.what;
        held++;
        turns(p, g);
        Vec3 to = Guns.stand(gun.at, p.getYRot()), way = to.subtract(p.position());
        double far = way.length();
        p.setPos(far > 0.9 ? p.position().add(way.scale(0.9 / far)) : to);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        boolean close = !quiet && mc.options.keyUse.isDown() && held > 6;
        zoom = Mth.lerp(0.3f, zoom, close ? 1 : 0);
        if (quiet) return;
        if (mc.options.keyShift.isDown() && held > 4) {
            if (asked == 0) send(mine, "does", "leave");
            asked = 6;
        } else if (mc.options.keyAttack.isDown() && gun.machine.loads <= 0 && asked == 0 && held > 4) {
            send(mine, "does", "fire");
            asked = 3;
        }
    }

    private void turns(LocalPlayer p, Gun g) {
        float y = Guns.yaw(g, gun.machine.turn, p.getYRot()), off = Mth.wrapDegrees(y - p.getYRot());
        if (Math.abs(off) > 1e-3) {
            p.setYRot(p.getYRot() + off);
            p.yRotO = p.getYRot();
        }
        p.setXRot(Guns.pitch(p.getXRot()));
    }

    /** One holds on as long as the key is held. */
    private void pushes(LocalPlayer p, boolean quiet) {
        boolean down = !quiet && Minecraft.getInstance().options.keyUse.isDown();
        if (asks && !down) {
            asks = false;
            send(mine, "hold", -1);
            return;
        }
        if (effort == null) {
            if (gun == null) zoom = Mth.lerp(0.3f, zoom, 0);
            return;
        }
        asks = true;
        p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
        if (!effort.machine.drawn()) return;
        int h = effort.machine.holds.get(p.getStringUUID());
        Vec3 to = effort.machine.places.get(h).add(Vec3.directionFromRotation(0, effort.machine.turn).scale(BEFORE));
        Vec3 way = to.subtract(p.position());
        p.setPos(p.getX() + way.x * 0.35, p.getY(), p.getZ() + way.z * 0.35);
        float off = Mth.wrapDegrees(effort.machine.turn + 180 - p.getYRot());
        if (Math.abs(off) > 50) p.setYRot(p.getYRot() + off * 0.25f);
    }

    /** One does not walk through it. */
    private static void solid(LocalPlayer p, SeenPower s) {
        if (!s.machine.drawn() || s.come(0) < 1 || p.isSpectator() || p.getAbilities().flying) return;
        double wide = s.what instanceof Gun ? 1.0 : 0.6;
        for (Vec3 c : s.machine.places) {
            Vec3 off = p.position().subtract(c);
            double far = Math.hypot(off.x, off.z);
            if (far >= wide || far < 1e-3 || off.y < -1.6 || off.y > 1.6) continue;
            double k = Math.min(0.2, wide - far) / far;
            p.setPos(p.getX() + off.x * k, p.getY(), p.getZ() + off.z * k);
        }
    }

    // --- hands ---

    void input(MovementInputUpdateEvent e) {
        if (!holds()) return;
        var i = e.getInput();
        i.forwardImpulse = i.leftImpulse = 0;
        i.up = i.down = i.left = i.right = i.jumping = i.shiftKeyDown = false;
    }

    /** @return whether it is for a machine */
    boolean use(InputEvent.InteractionKeyMappingTriggered e) {
        if (!holds()) {
            if (!e.isUseItem() || near < 0) return false;
            if (asked == 0) {
                if (handle < 0) send(near, "does", "take");
                else {
                    send(near, "hold", handle);
                    mine = near;
                    asks = true;
                }
                asked = 8;
            }
        }
        e.setSwingHand(false);
        e.setCanceled(true);
        return true;
    }

    /** The eyes go round with the barrel, not only twenty times a second. */
    void placed(CameraPlacedEvent e) {
        var p = Minecraft.getInstance().player;
        if (gun == null || p == null || e.camera().isDetached() || held < 4) return;
        turns(p, (Gun) gun.what);
        e.put(Guns.eye(gun.at, p.getYRot(), p.getXRot()), p.getYRot(), p.getXRot());
    }

    void fov(ViewportEvent.ComputeFov e) {
        float k = Mth.lerp((float) e.getPartialTick(), zoomWas, zoom);
        if (k > 0.01f) e.setFOV(e.getFOV() * (1 - 0.55 * k));
    }

    // --- the picture ---

    void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null) return;
        int cx = g.guiWidth() / 2, low = g.guiHeight() - Keys.LOW;
        if (hint > 0.05f) {
            List<Keys.Does> does = gun != null
                    ? List.of(
                            new Keys.Does(mc.options.keyAttack, I18n.get("mce.play.gun.fire")),
                            new Keys.Does(mc.options.keyUse, I18n.get("mce.play.gun.near")),
                            new Keys.Does(mc.options.keyShift, I18n.get("mce.play.gun.leave")))
                    : at == null ? List.of() : List.of(new Keys.Does(mc.options.keyUse, I18n.get(at.what instanceof Gun ? "mce.play.gun.take" : "mce.play.effort.hold")));
            if (!does.isEmpty()) Keys.row(g, mc.font, cx, low, hint, does);
        }
        if (gun != null) ammo(g, mc, cx, g.guiHeight() / 2);
        if (bar != null && shown > 0.05f) bar(g, mc, cx, low - 44);
    }

    private void ammo(GuiGraphics g, Minecraft mc, int cx, int cy) {
        SeenMachine m = gun.machine;
        if (m.loads > 0 && m.total() > 8) Game.bar(g, cx - 20, cx + 20, cy + 14, 1 - (float) m.loads / m.total(), Game.gold(), 0.9f);
        var item = ((Gun) gun.what).item();
        if (item.isEmpty() || mc.player.isCreative()) return;
        int n = 0;
        ItemStack one = item.get().tag() ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(item.get().id()));
        for (ItemStack s : mc.player.getInventory().items) {
            boolean fits = item.get().tag()
                    ? s.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, item.get().id()))
                    : !s.isEmpty() && s.is(one.getItem());
            if (!fits) continue;
            n += s.getCount();
            if (one.isEmpty()) one = s;
        }
        String s = Integer.toString(n);
        int w = 20 + mc.font.width(s), x = cx - w / 2, y = cy + 22;
        Game.slip(g, x - 6, y - 3, x + w + 6, y + 19, 0.9f);
        g.renderItem(one, x, y);
        Game.words(g, mc.font, s, x + 20, y + 4, n > 0 ? Game.text() : Game.red());
    }

    /** What is done, how much of it, and how many are still needed. */
    private void bar(GuiGraphics g, Minecraft mc, int cx, int y) {
        Effort e = (Effort) bar.what;
        SeenMachine m = bar.machine;
        String s = e.text().map(t -> text.apply(t)).orElse("");
        int half = Math.max(70, mc.font.width(s) / 2 + 10);
        Game.slip(g, cx - half - 6, y - (s.isEmpty() ? 2 : 14), cx + half + 6, y + (m.need > 1 ? 24 : 12), shown);
        if (!s.isEmpty()) Game.centered(g, mc.font, s, cx, y - 9, Game.text());
        Game.bar(g, cx - 64, cx + 64, y + 4, m.done, Game.gold(), shown);
        if (m.need <= 1) return;
        for (int i = 0; i < m.need; i++) person(g, cx - m.need * 7 + i * 14 + 3, y + 11, i < m.holds.size());
    }

    /** A head and shoulders, bright for everybody who holds on. */
    private static void person(GuiGraphics g, int x, int y, boolean here) {
        int c = (here ? Game.gold() : Game.off()) | 0xFF000000, d = here ? 0xFF8A5A1E : 0xFF2A2E3A;
        g.fill(x + 2, y, x + 6, y + 4, c);
        g.fill(x + 2, y + 3, x + 6, y + 4, d);
        g.fill(x, y + 5, x + 8, y + 9, c);
        g.fill(x, y + 8, x + 8, y + 9, d);
    }

    void world(RenderLevelStageEvent e, Collection<SeenPower> all, float partial) {
        Minecraft mc = Minecraft.getInstance();
        PoseStack pose = e.getPoseStack();
        Vec3 eye = e.getCamera().getPosition();
        var to = mc.renderBuffers().bufferSource();
        boolean any = false;
        for (SeenPower p : all) {
            if (p.machine == null) continue;
            any = true;
            float come = p.come(partial) * (1 - p.away(partial));
            float[] own = p == gun && mc.player != null ? new float[] {Guns.yaw((Gun) p.what, p.machine.turn, mc.player.getViewYRot(partial)), Guns.pitch(mc.player.getViewXRot(partial))} : null;
            p.machine.draw(pose, to.getBuffer(Cuboids.world()), eye, partial, come, (p.age + partial) / 20, own);
        }
        for (Fly f : flies) {
            Vec3 at = f.was.lerp(f.at, partial).subtract(eye);
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(Axis.YP.rotation((float) Math.atan2(f.way.x, f.way.z)));
            pose.mulPose(Axis.XP.rotation((float) -Math.atan2(f.way.y, Math.hypot(f.way.x, f.way.z))));
            Machine.of(f.gun.look()).shot(pose, to.getBuffer(Cuboids.world()), LightTexture.FULL_SKY);
            pose.popPose();
        }
        if (any) to.endBatch(Cuboids.world());
    }

    /** Rays of weapons stay in the air for a moment. */
    void rays(RenderLevelStageEvent e, Collection<SeenPower> all, float partial) {
        Vec3 eye = e.getCamera().getPosition();
        var to = Minecraft.getInstance().renderBuffers().bufferSource();
        for (SeenPower p : all) {
            SeenMachine m = p.machine;
            if (m == null || m.struck == null) continue;
            float left = 1 - (m.rayAge + partial) / 9;
            if (left <= 0) continue;
            BeamLight b = new BeamLight(e.getPoseStack(), to.getBuffer(BeamLight.ray()), eye, p.age + partial);
            Vec3 from = Guns.pivot(m.at).add(m.way.scale(Gun.MUZZLE - 0.7));
            for (int i = 0; i < 2; i++) b.rays(List.of(from, m.struck), m.look().color, left * left);
            to.endBatch(BeamLight.ray());
        }
    }

    void shine(RenderLevelStageEvent e, Collection<SeenPower> all, float partial) {
        Vec3 eye = e.getCamera().getPosition();
        for (SeenPower p : all) {
            SeenMachine m = p.machine;
            if (m == null || !(p.what instanceof Gun g) || p.at.distanceToSqr(eye) > 64 * 64) continue;
            float flash = Math.max(0, 1 - (m.rayAge + partial) / (g.ray() ? 9 : 4));
            double power = (g.ray() ? 0.5 * m.load(partial) * p.come(partial) * (1 - p.away(partial)) : 0) + 2 * flash * (g.ray() || m.look().smokes("shot") ? 1 : 0);
            if (power > 0.02) lights.add(p, m.muzzle(partial).subtract(eye).toVector3f(), new Vector3f(0, 1, 0), lamp(m.look().color, power, 9 + 8 * flash));
            if (m.struck != null && flash > 0) lights.add(m, m.struck.subtract(eye).toVector3f(), new Vector3f(0, 1, 0), lamp(m.look().color, 2.2 * flash, 12));
        }
    }

    private static Lamp lamp(int color, double power, double range) {
        return new Lamp(color, power, range, Optional.empty(), 0.35, 0.1, false, 0);
    }

    // --- in the picture of the editor ---

    /** It does by itself what a player would do with it. */
    void shows(SeenPower p) {
        SeenMachine m = p.machine;
        float t = p.age / 20f;
        if (p.what instanceof Gun g) {
            m.aims(m.turn + (float) Math.min(g.sweep(), 60) * 0.7f * Mth.sin(t * 0.6f), -8 + 7 * Mth.sin(t * 0.9f));
            if (m.loads > 0 || p.age < p.comes() + 16) return;
            Vec3 way = Vec3.directionFromRotation(m.pitch(1), m.yaw(1)), from = Guns.pivot(p.at);
            JsonObject o = new JsonObject();
            o.addProperty("loads", m.total());
            o.add("way", PlayView.json(way));
            if (g.ray()) o.add("to", PlayView.json(from.add(way.scale(30))));
            else flies.add(new Fly(from.add(way), way.scale(g.speed() / 20), g));
            m.news(o);
            shot(p);
        } else if (p.what instanceof Effort e) {
            int all = (int) Math.clamp(e.holds() * 20, 30, 140), now = p.age % (all + 30);
            JsonObject o = new JsonObject();
            o.addProperty("done", Math.min(1, now / (double) all));
            m.news(o);
        }
    }
}
