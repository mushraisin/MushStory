package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Hour;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;

/** Turns the clock of the world and tells everybody at once: the game itself does it once a second. */
final class Sky {
    private Sky() {}

    static void set(ServerLevel level, long time) {
        for (ServerLevel l : level.getServer().getAllLevels()) l.setDayTime(time);
        boolean goes = level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        var told = new ClientboundSetTimePacket(level.getGameTime(), time, goes);
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) p.connection.send(told);
    }

    /** The next time it is that hour; now when it is. */
    static long next(long now, double hour) {
        return now + Math.floorMod(Hour.ticks(hour) - now, 24000L);
    }

    static void stands(ServerLevel level, boolean still) {
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(!still, level.getServer());
    }

    /** Characters go to the places of the hour without the way. */
    static void settle(ServerLevel level) {
        MceServices.get().npcs().settle(level);
    }

    static double smooth(double t) {
        double x = Math.clamp(t, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
