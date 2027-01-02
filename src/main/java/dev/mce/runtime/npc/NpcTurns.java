package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Expr;
import dev.mce.data.model.Hour;
import dev.mce.data.model.NpcDef;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** What a player finds when they come to a character now: which talk, which look (D179). */
public final class NpcTurns {
    private static final int EVERY = 10;

    private final NpcService npcs;
    /** What each player was told last, as one number. */
    private final Map<UUID, Integer> told = new HashMap<>();

    NpcTurns(NpcService npcs) {
        this.npcs = npcs;
    }

    private static boolean is(ServerPlayer p, Optional<Expr> what) {
        return what.isEmpty()
                || Evaluator.test(what.get(), MceServices.get().npcs().context(p));
    }

    /** The first talk of the list that can begin now. */
    public static Optional<NpcDef.Talk> next(ServerPlayer p, NpcDef d) {
        for (NpcDef.Talk t : d.talks())
            if (MceServices.get().progress().told().open(p, t.dialogue(), t.often()) && is(p, t.require()))
                return Optional.of(t);
        return Optional.empty();
    }

    /** What the player talks about with this one; {@code there}: somebody whose day decides it too. */
    static Optional<ResourceLocation> talk(ServerPlayer p, NpcDef d, Optional<NpcEntity> there) {
        return next(p, d)
                .map(NpcDef.Talk::dialogue)
                .or(() -> there.flatMap(n -> NpcDay.now(n, d)).flatMap(Hour::dialogue))
                .or(d::dialogue);
    }

    /** Whether a click begins a talk now, as far as the story decides it. */
    static boolean speaks(ServerPlayer p, NpcDef d) {
        boolean any = d.dialogue().isPresent()
                || d.day().stream().anyMatch(h -> h.dialogue().isPresent())
                || next(p, d).isPresent();
        return any && is(p, d.interaction().flatMap(NpcDef.Interaction::require));
    }

    private static int look(ServerPlayer p, List<NpcDef.Outfit> looks) {
        for (int i = 0; i < looks.size(); i++) if (is(p, Optional.of(looks.get(i).require()))) return i;
        return -1;
    }

    /** The character as this player sees them, without what an action has put on. */
    public static NpcDef seen(ServerPlayer p, NpcDef d) {
        int i = look(p, d.looks());
        return i < 0 ? d : d.in(d.looks().get(i));
    }

    /** The character as this player sees them; what an action has put on stays on over everything (D268). */
    public static NpcDef seen(ServerPlayer p, ResourceLocation id, NpcDef d) {
        NpcDef n = seen(p, d);
        return MceServices.get().progress().clothes().of(p.getUUID(), id.toString())
                .map(m -> n.in(m, Optional.empty()))
                .orElse(n);
    }

    /** A player whose story has gone on sees it in the characters soon. */
    public void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY != 0) return;
        int worn = Dressed.all(server).hashCode(); // somebody came, went or plays another character
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            int now = worn;
            for (NpcDef d : npcs.all().values()) {
                if (d.talks().isEmpty() && d.looks().isEmpty() && d.interaction().isEmpty()) continue;
                int one = next(p, d).map(d.talks()::indexOf).orElse(-1);
                now = 31 * (31 * now + one * 2 + (speaks(p, d) ? 1 : 0)) + look(p, d.looks());
            }
            Integer was = told.put(p.getUUID(), now);
            if (was == null || was != now) npcs.sendTable(p);
        }
        told.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
    }
}
