package dev.mce.runtime.story;

import dev.mce.MceServices;
import dev.mce.data.model.ProjectDef.Pause;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The story waits while a player looks into a window of their own: the bag, the wounds, the journal (D256). Each player has
 * their own pause; what several are in goes on until all of them look away.
 */
public final class StoryPause {
    /** The client says it again and again; when it says nothing any more, nothing waits for it. */
    private static final int LASTS = 60;

    private static final Map<UUID, Integer> AWAY = new HashMap<>();
    private static int now;
    /** The world stands still because of this, not because somebody has asked the game for it. */
    private static boolean still;

    private StoryPause() {}

    public static void says(ServerPlayer p, boolean away) {
        if (away) AWAY.put(p.getUUID(), now);
        else AWAY.remove(p.getUUID());
    }

    /** The story of this player waits. */
    public static boolean on(UUID who) {
        Integer said = AWAY.get(who);
        return said != null && now - said < LASTS && how(who) != Pause.OFF;
    }

    /** The player cannot take part now: a window of their own is open, they are dead, or they watch a scene (D258). */
    public static boolean away(ServerPlayer p) {
        return p.isDeadOrDying() || on(p.getUUID()) || MceServices.get().scenes().watching(p.getUUID()).isPresent();
    }

    /** All of them look away; nobody is not all. */
    public static boolean on(Collection<UUID> all) {
        return !all.isEmpty() && all.stream().allMatch(StoryPause::on);
    }

    private static Pause how(UUID who) {
        return MceServices.get().progress().plays(who).map(s -> s.pause()).orElse(Pause.STORY);
    }

    public static void tick(MinecraftServer server) {
        now = server.getTickCount();
        var all = server.getPlayerList().getPlayers();
        boolean every = !all.isEmpty() && !AWAY.isEmpty()
                && all.stream().allMatch(p -> on(p.getUUID()) && how(p.getUUID()) == Pause.WORLD);
        if (every == still) return;
        if (every && server.tickRateManager().isFrozen()) return; // somebody else has stopped it
        still = every;
        server.tickRateManager().setFrozen(every);
    }

    public static void left(UUID who) {
        AWAY.remove(who);
    }

    public static void clear() {
        AWAY.clear();
        still = false;
    }
}
