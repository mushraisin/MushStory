package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Endless;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Builds;
import dev.mce.runtime.story.Travel;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A corridor that is longer than it is (D114). The piece stands three times in the world, one behind the other: the one the
 * player has left, theirs and the next one. At the end of theirs everything moves back by one piece, the player too.
 */
final class CorridorRun extends OwnRun<Endless> {
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final ResourceLocation STONE = ResourceLocation.withDefaultNamespace("stone_bricks");
    private static final int AGAIN = 40, LEFT = 200;

    private Hall hall;
    private BlockState[] base;
    private final Map<Integer, BlockState[]> rounds = new HashMap<>();
    /** What is not as it was before the story. */
    private final Set<BlockPos> other = new HashSet<>();

    private ServerLevel level;
    private String world = "";
    private int room, age, gone;
    private boolean out;

    CorridorRun(Endless what) {
        super(what);
    }

    private int last() {
        return what.endless() ? Integer.MAX_VALUE : what.all().size();
    }

    private boolean find(ServerPlayer p) {
        if (hall != null) {
            level = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(world)));
            return level != null;
        }
        var spot = Travel.spot(p, what.pos(), what.anchor());
        if (spot.isEmpty()) return false;
        level = spot.get().level();
        float yaw = what.anchor()
                .flatMap(AnchorStore.get(p.server)::find)
                .map(AnchorStore.Anchor::yaw)
                .orElse(p.getYRot());
        Direction way = Direction.fromYRot(yaw + what.turn());
        BlockPos start = BlockPos.containing(spot.get().pos().add(0, 0.01, 0));
        world = level.dimension().location().toString();
        if (joins(start)) return true;
        boolean build = what.walls().isPresent() || !Hall.there(level, start, way);
        if (build && what.anchor().isEmpty()) start = start.relative(way, 2); // the player sees where it begins
        if (build) {
            hall = new Hall(
                    start,
                    way,
                    what.size().length().orElse(Hall.LONG),
                    what.size().wide().orElse(3),
                    what.size().tall().orElse(3));
            base = hall.built(what.walls().orElse(STONE));
        } else {
            hall = Hall.measure(level, start, way, what.size());
            base = hall.read(level);
        }
        return true;
    }

    /** Somebody else is in it already: then it is the same one. */
    private boolean joins(BlockPos start) {
        var there = MceServices.get().progress().own("corridor").like(r -> {
            CorridorRun o = (CorridorRun) r;
            return o != this && o.hall != null && o.world.equals(world) && o.hall.has(Vec3.atBottomCenterOf(start), 3);
        });
        there.ifPresent(r -> {
            hall = ((CorridorRun) r).hall;
            base = ((CorridorRun) r).base;
            lead = (CorridorRun) r;
        });
        return there.isPresent();
    }

    @Override
    protected Object shared() {
        return hall == null ? null : world + hall.start();
    }

    @Override
    protected double claim(ServerPlayer p) {
        return p.level() == level && hall.has(p.position(), 2) ? 1 : 1000;
    }

    /** What the others have done with it is so for this player too. */
    private boolean aside(ServerPlayer p) {
        CorridorRun l = (CorridorRun) lead;
        boolean on = l.room > room;
        room = l.room;
        gone = 0;
        other.clear();
        other.addAll(l.other);
        if (out && l.gone > 0) return false;
        if (p.level() != level || !hall.has(p.position(), 1)) return true;
        if (on) Actions.run(p, round(room).actions(), where);
        through(p);
        return true;
    }

    private void through(ServerPlayer p) {
        if (out || room != last() || hall.local(p.position()).x <= hall.length() - 1) return;
        out = true;
        Actions.run(p, what.then(), where);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (hall == null || level == null) {
            if (!find(p)) return true;
            if (lead == null) lay(null);
        }
        if (lead != null) {
            return aside(p);
        }
        if (age++ % AGAIN == 0) tell();
        // whoever is not in it any more finds it as it is
        var in = level.players().stream()
                .filter(x -> !x.isSpectator() && hall.has(x.position(), 2))
                .toList();
        gone = in.isEmpty() ? gone + 1 : 0;
        if (gone > LEFT && room > 0) {
            room = 0;
            lay(null);
            tell();
        }
        if (out) return !in.isEmpty();
        // the first of them counts; the others are in the piece behind
        double first = in.stream()
                .filter(x -> hall.has(x.position(), 1))
                .mapToDouble(x -> hall.local(x.position()).x)
                .max()
                .orElse(1);
        if (first >= hall.length() && room < last()) step(p, 1);
        else if (first < 0 && room > 0) step(p, -1);
        else if (p.level() == level && hall.has(p.position(), 1)) through(p);
        return true;
    }

    private void step(ServerPlayer p, int by) {
        room += by;
        Vec3 move = Vec3.atLowerCornerOf(hall.way().getNormal()).scale(-by * hall.length());
        List<ClientboundBlockUpdatePacket> news = new ArrayList<>();
        lay(news);
        List<ServerPlayer> near = level.players().stream()
                .filter(x -> x.position().distanceToSqr(hall.origin()) < 128 * 128)
                .toList();
        // the usual news of blocks come a tick later: too late for those who are moved now
        for (ServerPlayer x : near) news.forEach(x.connection::send);
        for (ServerPlayer x : near) {
            if (!hall.has(x.position(), 1)) continue;
            Vec3 to = x.position().add(move);
            double along = hall.local(to).x;
            // whoever is too far behind comes to the end of what there is
            double miss = Math.clamp(along, 0.5 - hall.length(), 2 * hall.length() - 0.5) - along;
            to = to.add(Vec3.atLowerCornerOf(hall.way().getNormal()).scale(miss));
            x.connection.teleport(to.x, to.y, to.z, x.getYRot(), x.getXRot(), EnumSet.allOf(RelativeMovement.class));
        }
        AABB all = new AABB(hall.start()).inflate(hall.length() * 2, hall.tall() + 2, hall.length() * 2);
        for (NpcEntity npc : level.getEntitiesOfClass(NpcEntity.class, all, n -> hall.has(n.position(), 1))) {
            if (!hall.has(npc.position().add(move), 1)) continue;
            MceServices.get().progress().world().leaves(npc);
            npc.teleportTo(npc.getX() + move.x, npc.getY(), npc.getZ() + move.z);
        }
        tell();
        if (by > 0) Actions.run(p, round(room).actions(), where);
    }

    private Endless.Round round(int n) {
        var all = what.all();
        return all.get((n - 1) % all.size());
    }

    // --- the blocks ---

    private BlockState[] room(int n) {
        if (n == 0) return base;
        return rounds.computeIfAbsent((n - 1) % what.all().size(), x -> {
            Endless.Round r = round(n);
            BlockState[] out = Hall.changed(base, r);
            r.build().ifPresent(b -> saved(b, out));
            return out;
        });
    }

    /** The place as it was saved lies over the corridor. */
    private void saved(ResourceLocation id, BlockState[] over) {
        Builds.read(level.getServer(), id).ifPresent(plan -> {
            AnchorFrame f = plan.home();
            for (Builds.Put b : plan.blocks()) {
                var w = f.toWorld(b.at());
                int n = hall.find(BlockPos.containing(w.x(), w.y(), w.z()));
                if (n >= 0) over[n] = b.state().rotate(plan.turned(f.yaw()));
            }
        });
    }

    /** The three pieces as they are now. */
    private void lay(List<ClientboundBlockUpdatePacket> news) {
        Set<BlockPos> as = new HashSet<>();
        for (int seg = -1; seg <= 1; seg++) {
            int n = room + seg;
            if (n < 0 || n > last()) continue; // here the world begins again
            BlockState[] like = room(n);
            for (int i = 0; i < like.length; i++) {
                BlockPos at = hall.at(i, seg);
                as.add(at);
                put(at, like[i], news);
            }
        }
        for (boolean ahead : new boolean[] {true, false}) {
            if (ahead ? room + 1 > last() : room < 1) continue;
            for (int i = 0; i < hall.lids(); i++) {
                BlockPos at = hall.lid(i, ahead);
                as.add(at);
                put(at, base[hall.index(0, 1, 0)], news);
            }
        }
        List<BlockPos> back = other.stream().filter(b -> !as.contains(b)).toList();
        undo(back, news);
        other.clear();
        other.addAll(as);
    }

    private void put(BlockPos at, BlockState to, List<ClientboundBlockUpdatePacket> news) {
        if (level.getBlockState(at) == to) return;
        MceServices.get().progress().world().change(level, at, where, () -> level.setBlock(at, to, QUIET));
        if (news != null) news.add(new ClientboundBlockUpdatePacket(at, to));
    }

    private void undo(List<BlockPos> which, List<ClientboundBlockUpdatePacket> news) {
        MceServices.get().progress().world().undo(level, which);
        if (news != null) which.forEach(b -> news.add(new ClientboundBlockUpdatePacket(b, level.getBlockState(b))));
    }

    // --- telling ---

    private void tell() {
        JsonObject o = new JsonObject();
        o.addProperty("name", what.name());
        o.add("origin", json(List.of(hall.origin())).get(0));
        o.addProperty("way", hall.way().get2DDataValue());
        o.addProperty("long", hall.length());
        o.addProperty("wide", hall.wide());
        o.addProperty("tall", hall.tall());
        o.addProperty("room", room);
        o.addProperty("last", room == last());
        o.addProperty("dark", what.dark() && !out);
        var told = new dev.mce.runtime.net.PlayPayloads.Told("corridor", true, o.toString());
        for (ServerPlayer x : level.players())
            if (x.position().distanceToSqr(hall.origin()) < 128 * 128) dev.mce.runtime.net.MceNetwork.send(x, told);
    }

    @Override
    protected void after(OwnRun<Endless> was) {
        CorridorRun w = (CorridorRun) was;
        if (w.hall == null
                || !w.what.anchor().equals(what.anchor())
                || !w.what.pos().equals(what.pos())) return;
        hall = w.hall;
        base = w.base;
    }

    @Override
    protected void end(ServerPlayer p) {
        if (hall == null || level == null || !alone) return;
        undo(List.copyOf(other), null);
        other.clear();
        JsonObject o = new JsonObject();
        o.addProperty("name", what.name());
        o.addProperty("origin", 0);
        for (ServerPlayer x : level.players())
            dev.mce.runtime.net.MceNetwork.send(
                    x, new dev.mce.runtime.net.PlayPayloads.Told("corridor", false, o.toString()));
    }

    @Override
    protected void gone() {
        age = 0;
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("room", room);
        o.addProperty("out", out);
        o.addProperty("world", world);
        if (hall != null) o.add("hall", hall.save(base));
    }

    @Override
    protected void load(JsonObject o) {
        room = o.get("room").getAsInt();
        out = o.get("out").getAsBoolean();
        world = o.get("world").getAsString();
        if (!o.has("hall")) return;
        hall = Hall.load(o.getAsJsonObject("hall"));
        base = Hall.base(o.getAsJsonObject("hall"));
    }
}
