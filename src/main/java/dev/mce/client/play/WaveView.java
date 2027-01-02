package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.scene.Swell;
import dev.mce.data.model.Terrain;
import dev.mce.runtime.terrain.Surface;
import dev.mce.runtime.terrain.WaveLand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Waves in the ground (D280), for everybody who is near; the author sees one again and again in the picture. */
final class WaveView extends PlayView {
    /** Ticks between two shows in the picture. */
    private static final int RESTS = 30;

    private static final class Going {
        final Terrain.Wave what;
        final Vec3 middle;
        final List<Swell> swells = new ArrayList<>();
        /** What lies behind it in the picture; in the game the server puts it there. */
        WaveLand land;
        int age;

        Going(Terrain.Wave what, Vec3 middle) {
            this.what = what;
            this.middle = middle;
            for (int i = 0; i < what.times(); i++) swells.add(new Swell(what, middle, i));
        }

        void close() {
            swells.forEach(Swell::close);
        }
    }

    private final List<Going> all = new ArrayList<>();
    private final Jolts jolts = new Jolts();
    private final RandomSource random = RandomSource.create();
    private final SeenGround ground = new SeenGround();
    private Going look;
    private JsonObject shown;

    @Override
    void on(JsonObject o) {
        if (!o.has("middle")) return;
        boolean author = o.has("look");
        if (author && o.equals(shown)) return;
        if (author) ends();
        if (!(action(o, "middle", "look") instanceof Terrain.Wave w)) return;
        Going g = new Going(w, vec(o.getAsJsonArray("middle")));
        if (author) {
            shown = o;
            look = g;
        } else all.add(g);
    }

    private void ends() {
        if (look != null) look.close();
        look = null;
        shown = null;
        ground.back();
    }

    @Override
    void off(JsonObject o) {
        if (o != null && o.has("look")) ends(); // one that runs runs on to its end
    }

    @Override
    void reset() {
        ends();
        all.forEach(Going::close);
        all.clear();
        jolts.reset();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        jolts.tick();
        all.removeIf(g -> {
            step(p, g, true);
            if (g.age <= g.what.lasts()) return false;
            g.close();
            return true;
        });
        if (look == null) return;
        if (look.age == 0) look.land = new WaveLand(p.clientLevel, look.what, look.middle, ground::put);
        step(p, look, false);
        look.land.until(look.what.front(0, look.age));
        if (look.age < look.what.lasts() + RESTS) return;
        ground.back();
        look.age = 0;
    }

    private void step(LocalPlayer p, Going g, boolean felt) {
        g.age++;
        double far = Math.hypot(p.getX() - g.middle.x, p.getZ() - g.middle.z);
        for (int i = 0; i < g.swells.size(); i++) {
            double front = g.what.front(i, g.age);
            if (g.what.height() > 0) g.swells.get(i).tick(p.clientLevel, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), g.age);
            if (front < 0 || front > g.what.radius() + Terrain.Wave.WIDE) continue;
            dust(p, g, front);
            if (!felt) continue;
            float power = (float) Math.min(2, 0.3 + g.what.height());
            jolts.hit((float) g.what.lift(front, far) * power * (p.onGround() ? 1 : 0.3f));
            jolts.roar(power / 2 * (float) Math.clamp(1 - Math.abs(front - far) / 50, 0, 1));
        }
    }

    /** Crumbs of the ground fly up where it breaks. */
    private void dust(LocalPlayer p, Going g, double front) {
        if (front <= 0 || front > g.what.radius() || g.what.height() <= 0) return;
        int n = (int) Math.min(40, 4 + front);
        for (int i = 0; i < n; i++) {
            double a = random.nextDouble() * Math.PI * 2, x = g.middle.x + Math.cos(a) * front, z = g.middle.z + Math.sin(a) * front;
            if (p.distanceToSqr(x, p.getY(), z) > 60 * 60) continue;
            var top = Surface.top(p.clientLevel, (int) Math.floor(x), (int) Math.floor(z), (int) Math.floor(g.middle.y + 0.01) - 1);
            if (top.isEmpty()) continue;
            var s = p.clientLevel.getBlockState(BlockPos.containing(x, top.getAsInt(), z));
            p.clientLevel.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, s), x, top.getAsInt() + 1.1, z, Math.cos(a) * 0.1, 0.25 + 0.1 * g.what.height(), Math.sin(a) * 0.1);
        }
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (all.isEmpty() && look == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition();
        for (Going g : all) for (Swell s : g.swells) s.draw(g.age + partial, eye, e.getPoseStack());
        if (look != null) for (Swell s : look.swells) s.draw(look.age + partial, eye, e.getPoseStack());
    }

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        jolts.angles(e);
    }
}
