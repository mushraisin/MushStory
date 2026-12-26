package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Realm;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Builds;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.slf4j.LoggerFactory;

/** A saved place comes block after block; each flies there first (D90). */
final class BuildRun extends OwnRun<Realm.Build> {
    /** How long a block flies, as in the view of the client. */
    static final int FLY = 9;

    private static final int SHOWN = 90;
    /** Nothing falls off and no neighbour wakes while the place is not whole. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private record Change(BlockPos at, BlockState to, CompoundTag inside) {}

    private record Due(int tick, List<Change> blocks) {}

    private final ArrayDeque<Change> left = new ArrayDeque<>();
    private final ArrayDeque<Due> flying = new ArrayDeque<>();
    private ServerLevel level;
    private AABB room;
    private int all, age;

    BuildRun(Realm.Build what) {
        super(what);
    }

    private boolean plan(ServerPlayer p) {
        var plan = Builds.read(p.server, what.build()).orElse(null);
        AnchorStore.Anchor a =
                what.anchor().flatMap(AnchorStore.get(p.server)::find).orElse(null);
        if (plan == null || what.anchor().isPresent() && a == null) {
            LoggerFactory.getLogger("MCE/Play").warn("The place {} or its anchor is not there", what.build());
            return false;
        }
        level = p.server.getLevel(a == null ? ResourceKey.create(Registries.DIMENSION, plan.level()) : a.dimension());
        if (level == null) return false;
        AnchorFrame f = a == null ? plan.home() : Builds.straight(a.frame());
        var turn = plan.turned(f.yaw());
        List<Change> out = new ArrayList<>();
        for (Builds.Put b : plan.blocks()) {
            if (!what.air() && b.state().isAir()) continue;
            V3 w = f.toWorld(b.at().add(what.pos()));
            BlockPos at = BlockPos.containing(w.x(), w.y(), w.z());
            BlockState to = b.state().rotate(turn);
            if (level.getBlockState(at) != to)
                out.add(new Change(at, to, b.inside().orElse(null)));
        }
        if (out.isEmpty()) return true;
        BlockPos low = out.stream().map(Change::at).reduce(BlockPos::min).orElseThrow();
        BlockPos high = out.stream().map(Change::at).reduce(BlockPos::max).orElseThrow();
        room = AABB.encapsulatingFullBlocks(low, high);
        Collections.shuffle(out, new Random(what.build().hashCode()));
        switch (what.how()) {
            case RISE -> out.sort(Comparator.comparingInt(c -> c.at.getY()));
            case FALL -> out.sort(Comparator.comparingInt(c -> c.at.getY() + (c.to.isAir() ? 1000 : 0)));
            case SPREAD ->
                out.sort(Comparator.comparingDouble(c -> room.getCenter().distanceToSqr(c.at.getCenter())));
            default -> {}
        }
        left.addAll(out);
        all = out.size();
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (age == 0 && !plan(p)) return false;
        age++;
        if (what.how() == Realm.How.UNSEEN) return unseen();
        int ticks = (int) Math.round(what.seconds() * 20);
        boolean once = what.how() == Realm.How.ONCE || ticks == 0;
        int want = once ? all : (int) Math.ceil(all * Sky.smooth(age / (double) ticks));
        List<Change> now = new ArrayList<>();
        while (all - left.size() < want && !left.isEmpty()) now.add(left.poll());
        if (!now.isEmpty()) {
            if (!once) show(now);
            flying.add(new Due(once ? age : age + FLY, now));
        }
        while (!flying.isEmpty() && flying.peek().tick <= age)
            flying.poll().blocks.forEach(this::put);
        if (once && age == 1 && room != null) puff();
        if (!left.isEmpty() || !flying.isEmpty()) return true;
        free();
        return false;
    }

    /** Only behind the backs of all; what is looked at waits. */
    private boolean unseen() {
        for (int i = Math.min(left.size(), 250); i > 0; i--) {
            Change c = left.poll();
            boolean inside = level.players().stream()
                    .anyMatch(x -> x.getBoundingBox().inflate(0.1).intersects(new AABB(c.at)));
            if (inside || Gaze.on(level, new AABB(c.at), x -> true)) left.add(c);
            else put(c);
        }
        return !left.isEmpty();
    }

    private void put(Change c) {
        MceServices.get().progress().world().change(level, c.at, where, () -> {
            level.setBlock(c.at, c.to, QUIET);
            BlockEntity holder = c.inside == null ? null : level.getBlockEntity(c.at);
            if (holder != null) {
                holder.loadWithComponents(c.inside, level.registryAccess());
                holder.setChanged();
                level.sendBlockUpdated(c.at, c.to, c.to, Block.UPDATE_CLIENTS);
            }
        });
    }

    private void show(List<Change> blocks) {
        JsonArray list = new JsonArray();
        int step = Math.max(1, blocks.size() / SHOWN);
        for (int i = 0; i < blocks.size(); i += step) {
            Change c = blocks.get(i);
            list.add(c.at.getX());
            list.add(c.at.getY());
            list.add(c.at.getZ());
            // what goes away crumbles
            list.add(c.to.isAir() ? -Block.getId(level.getBlockState(c.at)) : Block.getId(c.to));
        }
        JsonObject o = new JsonObject();
        o.add("blocks", list);
        o.addProperty("how", what.how().id);
        tellNear(o);
    }

    private void puff() {
        JsonObject o = new JsonObject();
        JsonArray list = new JsonArray();
        for (double v : new double[] {room.minX, room.minY, room.minZ, room.maxX, room.maxY, room.maxZ}) list.add(v);
        o.add("puff", list);
        tellNear(o);
    }

    private void tellNear(JsonObject o) {
        var told = new dev.mce.runtime.net.PlayPayloads.Told("build", true, o.toString());
        for (ServerPlayer p : level.players())
            if (p.position().distanceToSqr(room.getCenter()) < 160 * 160) dev.mce.runtime.net.MceNetwork.send(p, told);
    }

    /** Whoever stands in a wall now is put on top of it. */
    private void free() {
        if (room == null) return;
        for (ServerPlayer p : level.players()) {
            if (!room.inflate(1).intersects(p.getBoundingBox())) continue;
            for (int i = 0; i < 48 && !level.noCollision(p, p.getBoundingBox().move(0, i, 0)); i++)
                if (level.noCollision(p, p.getBoundingBox().move(0, i + 1, 0)))
                    p.teleportTo(p.getX(), p.getY() + i + 1, p.getZ());
        }
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        return true;
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void end(ServerPlayer p) {
        flying.forEach(d -> d.blocks.forEach(this::put));
        left.forEach(this::put);
    }
}
