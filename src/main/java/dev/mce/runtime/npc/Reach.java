package dev.mce.runtime.npc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Places far from every player are not loaded: here they are for a moment, and then something is done there (D170). */
public final class Reach {
    /** It lets go by itself. */
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("mce_reach", Comparator.comparingLong(ChunkPos::toLong), 100);
    /** Whoever lives there may have gone some steps. One chunk more would mean twice as much land to load or to make. */
    private static final int AROUND = 2;

    private static final double FAR = 48;
    private static final int AGAIN = 40, LATEST = 400;
    /** The same in milliseconds: land is made at its own speed, also while ticks run faster than usual. */
    private static final long PATIENCE = 20000;

    public record Spot(ServerLevel level, Vec3 at) {}

    private static final class Task {
        final List<Spot> where;
        final Runnable then;
        final long since = Util.getMillis();
        int age;

        Task(List<Spot> where, Runnable then) {
            this.where = where;
            this.then = then;
        }
    }

    private final List<Task> tasks = new ArrayList<>();

    Reach() {}

    /** Loads the land around it for some seconds. */
    public static void hold(ServerLevel level, Vec3 at) {
        hold(level, at, AROUND);
    }

    public static void hold(ServerLevel level, Vec3 at, int chunks) {
        ChunkPos c = new ChunkPos(BlockPos.containing(at));
        level.getChunkSource().addRegionTicket(TICKET, c, chunks, c);
    }

    /** The blocks and everybody who stands there are loaded. */
    public static boolean there(ServerLevel level, Vec3 at) {
        ChunkPos c = new ChunkPos(BlockPos.containing(at));
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                if (level.getChunkSource().getChunkNow(c.x + x, c.z + z) == null
                        || !level.areEntitiesLoaded(ChunkPos.asLong(c.x + x, c.z + z))) return false;
        return true;
    }

    /**
     * Somebody has just been put somewhere else in the same world. A client that hears of them there is told where they
     * were before, in land it does not have, and leaves them there: they are told of anew.
     *
     * @param was where they stood
     */
    public static void moved(Entity who, Vec3 was) {
        if (!(who.level() instanceof ServerLevel level) || was.distanceTo(who.position()) < FAR) return;
        if (level.getEntity(who.getUUID()) != who) return; // nobody is told of them now
        level.getChunkSource().removeEntity(who);
        level.getChunkSource().addEntity(who);
    }

    /** At once when all of it is loaded, else as soon as it is; after a while also without it. */
    public void then(List<Spot> where, Runnable then) {
        if (where.stream().allMatch(s -> there(s.level, s.at))) then.run();
        else tasks.add(new Task(List.copyOf(where), then));
    }

    public void tick() {
        for (Task t : List.copyOf(tasks)) {
            if (t.age++ % AGAIN == 0) t.where.forEach(s -> hold(s.level, s.at));
            boolean late = t.age >= LATEST && Util.getMillis() - t.since >= PATIENCE;
            if (!late && !t.where.stream().allMatch(s -> there(s.level, s.at))) continue;
            tasks.remove(t);
            t.then.run();
        }
    }

    public void clear() {
        tasks.clear();
    }
}
