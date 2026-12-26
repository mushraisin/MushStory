package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.TriggerDef;
import dev.mce.runtime.play.ZoneArea;
import dev.mce.runtime.play.Zones;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Vector3f;

/** The rules of a place as the player feels them: nothing breaks for a moment and comes back (D181). */
final class ZoneView extends PlayView {
    /** Whoever is so far past the edge was brought there by the story. */
    private static final double BROUGHT = 3;
    /** The server is told no more often than so, in ticks. */
    private static final int WORDS = 20;

    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(0.42f, 0.74f, 0.95f), 0.35f);

    private static final class Place {
        private JsonObject what;
        private ZoneArea area;
        private boolean in;
    }

    private final Map<String, Place> all = new LinkedHashMap<>();
    private int quiet;

    void listen(IEventBus bus) {
        bus.addListener(PlayerInteractEvent.LeftClickBlock.class, e -> {
            if (e.getEntity() instanceof LocalPlayer p && stops(p, e.getPos(), "break")) e.setCanceled(true);
        });
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> {
            if (!(e.getEntity() instanceof LocalPlayer p) || e.getFace() == null) return;
            if (Zones.works(p.level().getBlockState(e.getPos()), p.level(), e.getPos()) && stops(p, e.getPos(), "use"))
                e.setUseBlock(TriState.FALSE);
            if (Zones.puts(e.getItemStack()) && stops(p, e.getPos().relative(e.getFace()), "build"))
                e.setUseItem(TriState.FALSE);
        });
    }

    private static boolean free(LocalPlayer p) {
        return Zones.free(p, p.isCreative());
    }

    private static boolean may(Place z, String rule) {
        return !z.what.has(rule) || z.what.get(rule).getAsBoolean();
    }

    private static boolean holds(Place z, LocalPlayer p) {
        return z.what.get("holds").getAsBoolean()
                && p.level().dimension().location().toString().equals(z.what.get("level").getAsString());
    }

    private boolean stops(LocalPlayer p, BlockPos at, String rule) {
        if (free(p)) return false;
        for (Place z : all.values())
            if (!may(z, rule) && holds(z, p) && z.area.has(at.getCenter())) {
                told(z, rule);
                return true;
            }
        return false;
    }

    private void told(Place z, String rule) {
        if (quiet > 0) return;
        quiet = WORDS;
        JsonObject o = new JsonObject();
        o.addProperty("name", z.what.get("name").getAsString());
        o.addProperty("rule", rule);
        send("zone", o);
    }

    @Override
    void on(JsonObject o) {
        TriggerDef.SHAPE_CODEC.parse(JsonOps.INSTANCE, o.get("shape")).result().ifPresent(shape -> {
            Place z = all.computeIfAbsent(o.get("name").getAsString(), k -> new Place());
            JsonArray f = o.getAsJsonArray("frame");
            z.what = o;
            z.in |= o.get("in").getAsBoolean();
            z.area = new ZoneArea(
                    shape,
                    new AnchorFrame(
                            f.get(0).getAsDouble(), f.get(1).getAsDouble(), f.get(2).getAsDouble(), f.get(3).getAsFloat()));
        });
    }

    @Override
    void off(JsonObject o) {
        all.remove(o.get("name").getAsString());
    }

    @Override
    void reset() {
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (quiet > 0) quiet--;
        for (Place z : all.values()) {
            if (!holds(z, p)) {
                z.in = false;
                continue;
            }
            boolean there = z.area.has(p.position()), enter = may(z, "enter"), leave = may(z, "leave");
            if (there && enter) z.in = true;
            if (free(p) || p.isPassenger()) continue;
            if (!enter && there) edge(p, z, z.area.outside(p.position()), "enter");
            else if (!leave && z.in) edge(p, z, z.area.inside(p.position()), "leave");
        }
    }

    /** The player slides along the edge like along a wall; fine dust shows where it is. */
    private void edge(LocalPlayer p, Place z, Vec3 to, String rule) {
        Vec3 back = to.subtract(p.position());
        double far = back.horizontalDistance();
        if (far < 1e-4) return;
        if (far > BROUGHT) {
            if (rule.equals("leave")) z.in = false;
            return;
        }
        Vec3 way = back.scale(1 / far), v = p.getDeltaMovement();
        p.setPos(to.x, p.getY(), to.z);
        double out = Math.min(0, v.dot(way));
        p.setDeltaMovement(v.subtract(way.scale(out)));
        told(z, rule);
        var r = p.getRandom();
        for (int i = 0; i < 2 && !Minecraft.getInstance().isPaused(); i++) {
            double side = (r.nextDouble() - 0.5) * 3, high = r.nextDouble() * 2.2, on = 0.7 + r.nextDouble() * 0.3;
            p.level().addParticle(
                            DUST, to.x - way.x * on - way.z * side, p.getY() + high, to.z - way.z * on + way.x * side, 0, 0.02, 0);
        }
    }
}
