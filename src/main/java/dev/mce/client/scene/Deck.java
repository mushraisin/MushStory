package dev.mce.client.scene;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One piece of the world one can stand on, and how a body moves against its blocks (D276). */
final class Deck {
    /** So much a body may be inside of a block and still be stopped by it: turning to and fro is never exact. */
    private static final double SKIN = 0.004;

    final int scene;
    final String prop;
    private final Long2ObjectOpenHashMap<BlockState> blocks = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<VoxelShape> shapes = new Long2ObjectOpenHashMap<>();
    private AABB room;
    /** Where it was when this tick began and where it is when it ends. */
    DeckWay from, to;

    Deck(int scene, String prop, List<TakenBlocks.Cell> cells) {
        this.scene = scene;
        this.prop = prop;
        for (TakenBlocks.Cell c : cells) {
            blocks.put(c.pos().asLong(), c.state());
            AABB one = new AABB(c.pos());
            room = room == null ? one : room.minmax(one);
        }
    }

    AABB room() {
        return room;
    }

    BlockState state(BlockPos at) {
        return blocks.get(at.asLong());
    }

    private VoxelShape shape(BlockPos at) {
        long key = at.asLong();
        VoxelShape s = shapes.get(key);
        if (s != null) return s;
        BlockState b = blocks.get(key);
        s = b == null
                ? Shapes.empty()
                : b.getCollisionShape(EmptyBlockGetter.INSTANCE, at).move(at.getX(), at.getY(), at.getZ());
        shapes.put(key, s);
        return s;
    }

    private List<VoxelShape> near(AABB box) {
        List<VoxelShape> out = new ArrayList<>();
        if (!box.inflate(1).intersects(room)) return out;
        int y0 = Mth.floor(box.minY) - 1; // a fence is higher than its block
        for (BlockPos at : BlockPos.betweenClosed(
                Mth.floor(box.minX), y0, Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            VoxelShape s = shape(at);
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    /** A body in the space of the piece: its box, and which way is up there. */
    record Body(AABB box, Direction up) {
        Body move(Vec3 d) {
            return new Body(box.move(d), up);
        }
    }

    Body body(Vec3 feet, double wide, double high) {
        Vec3 f = to.toLocal(feet), u = to.back(new Vec3(0, 1, 0));
        Direction up = Direction.getNearest(u.x, u.y, u.z);
        double w = wide / 2 / to.wide(), h = high / to.size().y;
        AABB box = new AABB(f.x - w, f.y - w, f.z - w, f.x + w, f.y + w, f.z + w);
        Direction.Axis a = up.getAxis();
        double low = f.get(a) - (up.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : h);
        return new Body(
                new AABB(
                        a == Direction.Axis.X ? low : box.minX,
                        a == Direction.Axis.Y ? low : box.minY,
                        a == Direction.Axis.Z ? low : box.minZ,
                        a == Direction.Axis.X ? low + h : box.maxX,
                        a == Direction.Axis.Y ? low + h : box.maxY,
                        a == Direction.Axis.Z ? low + h : box.maxZ),
                up);
    }

    /** How far a box gets along an axis; a little back when it was inside of something already. */
    double slide(AABB box, Direction.Axis axis, double want) {
        if (Math.abs(want) < 1e-9) return 0;
        double s = Math.signum(want) * SKIN;
        AABB small = box.inflate(
                axis == Direction.Axis.X ? 0 : -SKIN,
                axis == Direction.Axis.Y ? 0 : -SKIN,
                axis == Direction.Axis.Z ? 0 : -SKIN);
        small = along(small, axis, -s); // its front face goes back, the other one with it
        List<VoxelShape> all = near(along(box, axis, want).minmax(box));
        if (all.isEmpty()) return want;
        return Shapes.collide(axis, small, all, want + s) - s;
    }

    static AABB along(AABB box, Direction.Axis a, double d) {
        return box.move(a == Direction.Axis.X ? d : 0, a == Direction.Axis.Y ? d : 0, a == Direction.Axis.Z ? d : 0);
    }

    static Vec3 along(Direction.Axis a, double d) {
        return new Vec3(a == Direction.Axis.X ? d : 0, a == Direction.Axis.Y ? d : 0, a == Direction.Axis.Z ? d : 0);
    }

    boolean hits(AABB box) {
        AABB small = box.deflate(SKIN * 1.5);
        for (VoxelShape s : near(small)) for (AABB b : s.toAabbs()) if (b.intersects(small)) return true;
        return false;
    }

    /** The shortest way out for a body a block has come into; up is the first choice, null when there is none. */
    Vec3 out(Body body) {
        AABB small = body.box.deflate(SKIN * 1.5);
        Vec3 best = null;
        double least = 1.3;
        for (Direction d : Direction.values()) {
            if (d == body.up.getOpposite()) continue;
            Direction.Axis a = d.getAxis();
            boolean more = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            double way = 0;
            for (VoxelShape s : near(small))
                for (AABB b : s.toAabbs())
                    if (b.intersects(small))
                        way = Math.max(way, more ? b.max(a) - body.box.min(a) : body.box.max(a) - b.min(a));
            double costs = d == body.up ? way * 0.6 : way;
            if (way <= 0 || costs >= least) continue;
            Vec3 go = along(a, more ? way : -way);
            if (hits(body.box.move(go))) continue;
            least = costs;
            best = go;
        }
        return best;
    }
}
