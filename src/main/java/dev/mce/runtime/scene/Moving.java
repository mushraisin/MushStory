package dev.mce.runtime.scene;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Mover;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Place;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** One building that goes between its stops (D279), see {@link Mover}. */
final class Moving implements CarriedLand.Keeper {
    /** Ticks it needs to get going and to stop. */
    private static final int RAMP = 12;

    /** Where it is at a stop: how far from its first place, and how it is turned there. */
    private record Pose(BlockPos move, Quaternionf turn, Turned cells) {}

    final Mover what;
    final String where;
    final ResourceKey<Level> level;
    final ResourceLocation scene;
    private final AnchorFrame frame;
    private final BlockPos low, high, hinge;
    private final List<Pose> poses = new ArrayList<>();
    private final Set<BlockPos> calls = new HashSet<>();
    /** What was there before it came, and the height of the water around its first place. */
    private final Map<BlockPos, BlockState> under = new HashMap<>();
    private int water = Integer.MIN_VALUE;

    int at, to = -1, rests;
    boolean back, off;
    /** How far players have brought it with their hands, 0 to 1; less than 0 when it goes by itself. */
    double hands = -1;
    /** They have gone for good: it falls back. */
    boolean falls;
    /** Whoever has called it. */
    UUID caller;
    Movers.Errand errand;

    Moving(Mover what, String where, ResourceKey<Level> level, AnchorFrame frame, String key) {
        this.what = what;
        this.where = where;
        this.level = level;
        this.frame = frame;
        BlockPos a = block(what.from().orElseThrow()), b = block(what.to().orElseThrow());
        low = BlockPos.min(a, b);
        high = BlockPos.max(a, b);
        hinge = what.hinge().map(this::block).orElseGet(() ->
                new BlockPos(Math.floorDiv(low.getX() + high.getX(), 2), low.getY(), Math.floorDiv(low.getZ() + high.getZ(), 2)));
        poses.add(new Pose(BlockPos.ZERO, new Quaternionf(), Turned.of(new Quaternionf(), -1)));
        V3 zero = frame.toWorld(V3.ZERO);
        for (Mover.Stop s : what.stops()) {
            V3 m = frame.toWorld(s.move());
            Quaternionf turn = Place.turn(angles(s));
            poses.add(new Pose(
                    new BlockPos((int) Math.round(m.x() - zero.x()), (int) Math.round(s.move().y()), (int) Math.round(m.z() - zero.z())),
                    turn,
                    Turned.of(turn, -1)));
        }
        what.calls().forEach(c -> calls.add(block(c)));
        rests = (int) (what.rests() * 20);
        scene = ResourceLocation.fromNamespaceAndPath(Movers.SCENES, UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString());
    }

    private BlockPos block(V3 v) {
        V3 w = frame.toWorld(v);
        return BlockPos.containing(w.x(), w.y() + 1e-4, w.z());
    }

    /** It tilts away from the side its hinge is at: the far end goes up. Forward is the east here, right the south. */
    private V3 angles(Mover.Stop s) {
        int east = high.getX() - hinge.getX(), west = hinge.getX() - low.getX(), south = high.getZ() - hinge.getZ(), north = hinge.getZ() - low.getZ();
        int x = Math.abs(east - west), z = Math.abs(south - north);
        boolean along = x != z ? x > z : east + west >= south + north;
        double t = s.tilt() * 90, yaw = s.turn() * 90;
        return along ? new V3(east >= west ? -t : t, yaw, 0) : new V3(0, yaw, south >= north ? -t : t);
    }

    AABB hinge() {
        return new AABB(hinge);
    }

    int stops() {
        return poses.size();
    }

    private BlockPos placed(BlockPos first, int stop) {
        Pose p = poses.get(stop);
        return hinge.offset(p.move).offset(p.cells.cell(first.subtract(hinge)));
    }

    /** The room it takes at a stop. */
    AABB room(int stop) {
        return AABB.encapsulatingFullBlocks(placed(low, stop), placed(high, stop));
    }

    Iterable<BlockPos> cells(int stop) {
        return BlockPos.betweenClosed(placed(low, stop), placed(high, stop));
    }

    /** A block that moves it; one that belongs to the building goes with it. */
    boolean calls(BlockPos pos) {
        for (BlockPos c : calls) {
            if ((inside(c) ? placed(c, at) : c).equals(pos)) return true;
        }
        return false;
    }

    /** One of its blocks has got a signal since the last tick: a plate somebody stands on, or redstone beside it. */
    boolean pressed(ServerLevel in) {
        boolean now = false;
        for (BlockPos c : calls) {
            BlockPos at = inside(c) ? placed(c, this.at) : c;
            if (!in.isLoaded(at)) continue;
            BlockState s = in.getBlockState(at);
            now |= in.hasNeighborSignal(at) || s.isSignalSource() && s.getSignal(in, at, net.minecraft.core.Direction.UP) > 0;
        }
        boolean began = now && lit != null && !lit;
        lit = now;
        return began;
    }

    /** Not known when it has just come: what was pressed on the way does not send it back. */
    Boolean lit;

    private boolean inside(BlockPos c) {
        return c.getX() >= low.getX() && c.getX() <= high.getX() && c.getY() >= low.getY() && c.getY() <= high.getY()
                && c.getZ() >= low.getZ() && c.getZ() <= high.getZ();
    }

    /** The stop after this one, there and back or all around. */
    int next() {
        int n = stops();
        if (what.round()) return (at + 1) % n;
        if (at == n - 1) back = true;
        if (at == 0) back = false;
        return at + (back ? -1 : 1);
    }

    /** It comes to whoever is at another stop, and goes on with whoever is at this one. */
    int called(Vec3 from) {
        if (stops() == 2 || room(at).inflate(3).contains(from)) return next();
        int near = at;
        for (int i = 0; i < stops(); i++) if (room(i).getCenter().distanceToSqr(from) < room(near).getCenter().distanceToSqr(from)) near = i;
        return near == at ? next() : near;
    }

    // --- one way of it, as a live scene ---

    SceneStart.Ground ground(ServerLevel in) {
        BlockPos h = hinge.offset(poses.get(at).move);
        return new SceneStart.Ground(in, new AnchorFrame(h.getX() + 0.5, h.getY(), h.getZ() + 0.5, -90), this);
    }

    SceneDef way(int stop) {
        Pose a = poses.get(at), b = poses.get(stop);
        BlockPos h = hinge.offset(a.move), go = b.move.subtract(a.move);
        BlockPos p = placed(low, at).subtract(h), q = placed(high, at).subtract(h), from = BlockPos.min(p, q), end = BlockPos.max(p, q);
        Quaternionf turn = new Quaternionf(b.turn).mul(new Quaternionf(a.turn).conjugate());
        V3 angles = Place.angles(turn, V3.ZERO);
        double far = Math.max(end.distManhattan(BlockPos.ZERO), from.distManhattan(BlockPos.ZERO)) * 0.7 + 1;
        double size = Math.toRadians(Math.abs(angles.x()) + Math.abs(angles.y()) + Math.abs(angles.z())) * far;
        double length = Math.sqrt(go.distSqr(BlockPos.ZERO)) + size, speed = what.speed() / 20;

        JsonObject prop = new JsonObject();
        prop.addProperty("id", "land");
        prop.addProperty("solid", true);
        prop.addProperty("after", "lands");
        JsonObject blocks = new JsonObject();
        blocks.add("from", list(from.getX(), from.getY(), from.getZ()));
        blocks.add("to", list(end.getX(), end.getY(), end.getZ()));
        prop.add("blocks", blocks);
        prop.add("pivot", list(-(from.getX() + end.getX()) / 2.0, 0.5 - from.getY(), -(from.getZ() + end.getZ()) / 2.0));

        JsonArray keys = new JsonArray();
        double ramp = speed * RAMP / 3; // so far it comes until it is as fast as it goes
        int lasts;
        if (length < ramp * 3) {
            lasts = (int) Math.max(10, 2 * length / speed);
            keys.add(key(0, 0, go, angles, "easeInOut"));
        } else {
            lasts = (int) Math.round(length / speed + RAMP * 4 / 3.0);
            keys.add(key(0, 0, go, angles, "easeIn"));
            keys.add(key(RAMP, ramp / length, go, angles, "linear"));
            keys.add(key(lasts - RAMP, 1 - ramp / length, go, angles, "easeOut"));
        }
        keys.add(key(lasts, 1, go, angles, "linear"));
        JsonObject track = new JsonObject();
        track.addProperty("type", "prop");
        track.addProperty("target", "land");
        track.add("keys", keys);

        JsonObject o = new JsonObject();
        o.addProperty("duration", lasts);
        o.addProperty("mode", "live");
        o.addProperty("reach", Math.min(2000, 128 + (int) length));
        JsonArray props = new JsonArray(), tracks = new JsonArray();
        props.add(prop);
        tracks.add(track);
        o.add("props", props);
        o.add("tracks", tracks);
        return SceneDef.CODEC.parse(JsonOps.INSTANCE, o).getOrThrow();
    }

    private static JsonObject key(int t, double part, BlockPos go, V3 turn, String ease) {
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.add("pos", list(go.getX() * part, go.getY() * part, go.getZ() * part));
        k.add("rot", list(turn.x() * part, turn.y() * part, turn.z() * part));
        k.addProperty("ease", ease);
        return k;
    }

    private static JsonArray list(double x, double y, double z) {
        JsonArray a = new JsonArray();
        a.add(x);
        a.add(y);
        a.add(z);
        return a;
    }

    // --- what is where it stands ---

    /** A raft lies in the water: what it leaves behind is water again. */
    void look(ServerLevel in) {
        for (BlockPos p : BlockPos.betweenClosed(low.offset(-1, 0, -1), high.offset(1, 0, 1))) {
            boolean beside = p.getX() < low.getX() || p.getX() > high.getX() || p.getZ() < low.getZ() || p.getZ() > high.getZ();
            if (beside && p.getY() > water && in.getBlockState(p).is(Blocks.WATER) && in.getFluidState(p).isSource()) water = p.getY();
        }
    }

    @Override
    public String where(String flight) {
        return where;
    }

    @Override
    public boolean takes(BlockState state) {
        return !(state.getBlock() instanceof LiquidBlock);
    }

    @Override
    public BlockState under(BlockPos pos) {
        BlockState was = under.get(pos);
        if (was != null) return was;
        return (at == 0 && pos.getY() <= water ? Blocks.WATER : Blocks.AIR).defaultBlockState();
    }

    @Override
    public void covers(BlockPos pos, BlockState was) {
        if (was.isAir()) under.remove(pos);
        else under.put(pos.immutable(), was);
    }

    // --- on the disk ---

    CompoundTag save() {
        CompoundTag o = new CompoundTag();
        o.putString("what", Action.CODEC.encodeStart(JsonOps.INSTANCE, what).getOrThrow().toString());
        o.putString("where", where);
        o.putString("level", level.location().toString());
        o.putDouble("x", frame.x());
        o.putDouble("y", frame.y());
        o.putDouble("z", frame.z());
        o.putFloat("yaw", frame.yaw());
        o.putInt("at", at);
        o.putInt("rests", rests);
        o.putInt("water", water);
        o.putBoolean("back", back);
        o.putBoolean("off", off);
        ListTag u = new ListTag();
        under.forEach((p, s) -> {
            CompoundTag c = NbtUtils.writeBlockState(s);
            c.putLong("at", p.asLong());
            u.add(c);
        });
        o.put("under", u);
        return o;
    }

    static Moving load(CompoundTag o, String key, HolderLookup.Provider registries) {
        Mover what = (Mover) Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(o.getString("what"))).getOrThrow();
        Moving m = new Moving(
                what,
                o.getString("where"),
                ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(o.getString("level"))),
                new AnchorFrame(o.getDouble("x"), o.getDouble("y"), o.getDouble("z"), o.getFloat("yaw")),
                key);
        m.at = Math.clamp(o.getInt("at"), 0, m.stops() - 1);
        m.rests = o.getInt("rests");
        m.water = o.getInt("water");
        m.back = o.getBoolean("back");
        m.off = o.getBoolean("off");
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        for (Tag t : o.getList("under", Tag.TAG_COMPOUND))
            m.under.put(BlockPos.of(((CompoundTag) t).getLong("at")), NbtUtils.readBlockState(blocks, (CompoundTag) t));
        return m;
    }

    /** Somebody has written it anew. */
    boolean same(Mover now, String from, ResourceKey<Level> in, AnchorFrame there) {
        return now.equals(what) && from.equals(where) && in == level && (there.equals(frame) || now.anchor().isEmpty());
    }
}
