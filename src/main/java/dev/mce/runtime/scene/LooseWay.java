package dev.mce.runtime.scene;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Loose;
import dev.mce.data.model.SceneDef;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** About how blocks would come loose (D289), for an author who is still making it: no weight is reckoned with here. */
public final class LooseWay {
    private LooseWay() {}

    /**
     * @param places its corners, its hook and where it is pushed to, in the world
     * @param falls blocks of air under it
     */
    public static MoverWay of(Loose what, List<Vec3> places, double falls) {
        BlockPos a = BlockPos.containing(places.get(0)), b = BlockPos.containing(places.get(1));
        AABB room = AABB.encapsulatingFullBlocks(a, b);
        Vec3 hook = what.hook().isPresent() ? places.get(2) : hook(what, room, places.getFirst(), what.push().isPresent() ? places.get(3) : null);
        BlockPos h = BlockPos.containing(hook), low = BlockPos.min(a, b).subtract(h), high = BlockPos.max(a, b).subtract(h);
        JsonObject prop = new JsonObject(), blocks = new JsonObject();
        prop.addProperty("id", "land");
        prop.addProperty("after", "lands");
        blocks.add("from", list(low.getX(), low.getY(), low.getZ()));
        blocks.add("to", list(high.getX(), high.getY(), high.getZ()));
        prop.add("blocks", blocks);
        prop.add("pivot", list(-(low.getX() + high.getX()) / 2.0, 0.5 - low.getY(), -(low.getZ() + high.getZ()) / 2.0));
        JsonArray keys = new JsonArray();
        key(keys, 0, Vec3.ZERO, Vec3.ZERO, what.holds() == Loose.Holds.FALLS ? "easeIn" : "easeInOut");
        boolean wide = room.getXsize() > room.getZsize();
        int lasts = switch (what.holds()) {
            case FALLS -> {
                Vec3 way = what.push().isPresent() ? places.get(3).subtract(room.getCenter()).multiply(1, 0, 1) : Vec3.ZERO;
                int t = (int) Math.clamp(Math.sqrt(2 * Math.max(0.3, falls) / 20) * 20, 6, 60);
                if (way.lengthSqr() > 1e-4) way = way.normalize().scale(what.speed() * t / 20 * 0.7);
                key(keys, t, way.add(0, -falls, 0), Vec3.ZERO, "linear");
                yield t;
            }
            case ROPE -> {
                for (int i = 1; i < 4; i++) key(keys, i * 14, Vec3.ZERO, wide ? new Vec3(i == 1 ? 14 : i == 2 ? -12 : 0, 0, 0) : new Vec3(0, 0, i == 1 ? 14 : i == 2 ? -12 : 0), "easeInOut");
                yield 42;
            }
            case DOOR -> {
                // to the side its hinge is at
                Vec3 to = room.getCenter().subtract(hook);
                boolean turns = wide ? to.x * to.z < 0 : to.x * to.z > 0;
                // out of its frame first, then around the hinge
                Vec3 out = out(room, hook);
                key(keys, 8, out, Vec3.ZERO, "easeInOut");
                for (int i = 1; i < 5; i++) {
                    double by = (turns ? 20 : -20) * i;
                    key(keys, 8 + i * 6, out.yRot((float) Math.toRadians(by)), new Vec3(0, by, 0), "linear");
                }
                yield 32;
            }
            case WHEEL -> {
                key(keys, 50, Vec3.ZERO, wide ? new Vec3(90, 0, 0) : new Vec3(0, 0, 90), "linear");
                yield 50;
            }
            case FLOATS -> {
                key(keys, 30, new Vec3(0, 0.35, 0), Vec3.ZERO, "linear");
                yield 30;
            }
        };
        JsonObject track = new JsonObject(), o = new JsonObject();
        track.addProperty("type", "prop");
        track.addProperty("target", "land");
        track.add("keys", keys);
        o.addProperty("duration", lasts);
        o.addProperty("mode", "live");
        JsonArray props = new JsonArray(), tracks = new JsonArray();
        props.add(prop);
        tracks.add(track);
        o.add("props", props);
        o.add("tracks", tracks);
        SceneDef scene = SceneDef.CODEC.parse(JsonOps.INSTANCE, o).getOrThrow();
        return new MoverWay(scene, new AnchorFrame(h.getX() + 0.5, h.getY(), h.getZ() + 0.5, -90), List.of(room), new AABB(h));
    }

    /**
     * Where it is held when the author has not said it. A door turns around a corner, so that it has room in its frame, and
     * opens to the side of that corner.
     *
     * @param push where it is pushed to, or null
     */
    public static Vec3 hook(Loose what, AABB room, Vec3 from, Vec3 push) {
        Vec3 c = room.getCenter();
        boolean wide = room.getXsize() > room.getZsize(), low = push != null && (wide ? push.z < c.z : push.x < c.x);
        return switch (what.holds()) {
            case ROPE -> new Vec3(c.x, room.maxY + 3, c.z);
            case DOOR -> wide
                    ? new Vec3(from.x < c.x ? room.minX : room.maxX, c.y, low ? room.minZ : room.maxZ)
                    : new Vec3(low ? room.minX : room.maxX, c.y, from.z < c.z ? room.minZ : room.maxZ);
            default -> c;
        };
    }

    /** How far a door has to come out of its frame before it has room to turn: to the side its hinge is at. */
    public static Vec3 out(AABB room, Vec3 hook) {
        Vec3 off = hook.subtract(room.getCenter());
        boolean wide = room.getXsize() > room.getZsize();
        double side = wide ? off.z : off.x, far = (wide ? room.getZsize() : room.getXsize()) + 0.02;
        if (Math.abs(side) < 0.25) return Vec3.ZERO;
        return wide ? new Vec3(0, 0, Math.signum(side) * far) : new Vec3(Math.signum(side) * far, 0, 0);
    }

    private static void key(JsonArray to, int t, Vec3 pos, Vec3 rot, String ease) {
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.add("pos", list(pos.x, pos.y, pos.z));
        k.add("rot", list(rot.x, rot.y, rot.z));
        k.addProperty("ease", ease);
        to.add(k);
    }

    private static JsonArray list(double x, double y, double z) {
        JsonArray a = new JsonArray();
        a.add(x);
        a.add(y);
        a.add(z);
        return a;
    }
}
