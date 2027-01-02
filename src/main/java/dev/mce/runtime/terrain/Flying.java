package dev.mce.runtime.terrain;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Blocks on their way, as the clients draw them (D90, D280): to their place, or away from it. */
public final class Flying {
    /** How long a block flies, as in the view of the client. */
    public static final int TICKS = 9;
    /** More of them at once nobody can tell apart. */
    private static final int SHOWN = 90, LEAVE = 45;

    private static final double FAR = 160;

    private final JsonArray list = new JsonArray();
    private final int step;
    private int n;

    /**
     * @param all so many change at this moment; of many only some are shown
     * @param leave they go away, which takes longer
     */
    public Flying(int all, boolean leave) {
        int most = leave ? LEAVE : SHOWN;
        step = Math.max(1, (all + most - 1) / most);
    }

    /** @param leaves it is what was there and goes */
    public void add(BlockPos at, BlockState s, boolean leaves) {
        if (n++ % step != 0 || s.isAir()) return;
        list.add(at.getX());
        list.add(at.getY());
        list.add(at.getZ());
        list.add(Block.getId(s) * (leaves ? -1 : 1));
    }

    /** @param how in which way, see the view */
    public void send(ServerLevel level, Vec3 middle, String how) {
        if (list.isEmpty()) return;
        JsonObject o = new JsonObject();
        o.add("blocks", list);
        o.addProperty("how", how);
        near(level, middle, "build", o);
    }

    public static void near(ServerLevel level, Vec3 middle, String part, JsonObject o) {
        var told = new PlayPayloads.Told(part, true, o.toString());
        for (ServerPlayer p : level.players()) if (p.position().distanceToSqr(middle) < FAR * FAR) MceNetwork.send(p, told);
    }
}
