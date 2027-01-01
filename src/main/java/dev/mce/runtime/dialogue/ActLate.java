package dev.mce.runtime.dialogue;

import dev.mce.data.model.Cue;
import dev.mce.runtime.npc.Reach;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Remarks for somebody who is not there yet. A talk may begin in the same moment the player comes into the world or is put
 * somewhere else, and whoever stands there is found some moments later: then they do what they were told.
 */
final class ActLate {
    /** Whoever does not come up in this time after the land is loaded is not there. */
    private static final int LATEST = 200;

    private record Told(ResourceLocation who, Cue what, int since) {}

    private final List<Told> all = new ArrayList<>();

    void add(ResourceLocation who, Cue what, int now) {
        all.add(new Told(who, what, now));
    }

    /** They may still come up: the land around the player is not loaded yet. */
    boolean waits(Cue c, ServerPlayer p) {
        return p != null && all.stream().anyMatch(t -> t.what == c) && loads(p);
    }

    private static boolean loads(ServerPlayer p) {
        return !Reach.there(p.serverLevel(), p.position());
    }

    /** @param does tells them now; false when they are still not there */
    void tick(int now, ServerPlayer p, BiPredicate<ResourceLocation, Cue> does) {
        if (all.isEmpty()) return;
        boolean loads = loads(p);
        List<Told> was = List.copyOf(all);
        all.clear();
        for (Told t : was)
            if (!does.test(t.who, t.what) && (loads || now - t.since < LATEST)) all.add(loads ? new Told(t.who, t.what, now) : t);
    }
}
