package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Realm;
import dev.mce.runtime.story.Builds;
import dev.mce.runtime.terrain.Flying;
import dev.mce.runtime.terrain.Order;
import dev.mce.runtime.terrain.Unstick;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.slf4j.LoggerFactory;

/** A saved place comes block after block; each flies there first (D90). */
final class BuildRun extends OwnRun<Realm.Build> {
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
        Builds.Placed place = Builds.placed(p.server, what.build(), what.anchor(), what.pos()).orElse(null);
        if (place == null) {
            LoggerFactory.getLogger("MCE/Play").warn("The place {} or its anchor is not there", what.build());
            return false;
        }
        level = place.level();
        List<Change> out = new ArrayList<>();
        for (Builds.At b : place.all()) {
            BlockState to = b.state(), now = level.getBlockState(b.pos());
            if ((what.gone() || !what.air()) && to.isAir()) continue;
            if (what.gone()) { // only what belongs to it; somebody may have built there
                if (now.is(to.getBlock())) out.add(new Change(b.pos(), Blocks.AIR.defaultBlockState(), null));
            } else if (now != to) out.add(new Change(b.pos(), to, b.inside().orElse(null)));
        }
        if (out.isEmpty()) return true;
        BlockPos low = out.stream().map(Change::at).reduce(BlockPos::min).orElseThrow();
        BlockPos high = out.stream().map(Change::at).reduce(BlockPos::max).orElseThrow();
        room = AABB.encapsulatingFullBlocks(low, high);
        Order.sort(out, Change::at, c -> c.to.isAir(), what.how(), what.gone(), what.build().hashCode(), p.position());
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
            now.stream().filter(c -> c.to.isAir()).forEach(this::put); // it flies away from there
            flying.add(new Due(once ? age : age + Flying.TICKS, now.stream().filter(c -> !c.to.isAir()).toList()));
        }
        while (!flying.isEmpty() && flying.peek().tick <= age)
            flying.poll().blocks.forEach(this::put);
        if (once && age == 1 && room != null) puff();
        if (!left.isEmpty() || !flying.isEmpty()) return true;
        Unstick.from(level, room);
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
            if (c.to.isAir()) Clearable.tryClear(level.getBlockEntity(c.at)); // else a chest throws everything out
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
        Flying f = new Flying(blocks.size(), what.gone());
        for (Change c : blocks) { // what goes away leaves from where it is
            boolean leaves = c.to.isAir();
            f.add(c.at, leaves ? level.getBlockState(c.at) : c.to, leaves);
        }
        f.send(level, room.getCenter(), what.how().id);
    }

    private void puff() {
        JsonObject o = new JsonObject();
        JsonArray list = new JsonArray();
        for (double v : new double[] {room.minX, room.minY, room.minZ, room.maxX, room.maxY, room.maxZ}) list.add(v);
        o.add("puff", list);
        Flying.near(level, room.getCenter(), "build", o);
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
