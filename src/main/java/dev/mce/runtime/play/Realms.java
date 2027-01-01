package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.Value;
import dev.mce.data.model.RealmDef;
import dev.mce.data.model.RealmDef.State;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** How the worlds of the stories are for a player just now (D233). */
public final class Realms {
    private Realms() {}

    /** @param now the document with all that is different now, @param state after what the story said */
    record Seen(ResourceLocation id, RealmDef now, State state) {}

    static Optional<Seen> of(ServerPlayer p, ResourceLocation id) {
        RealmDef d = all().get(id);
        if (d == null) return Optional.empty();
        for (RealmDef.Change c : d.changes()) if (holds(p, c.require())) d = with(d, c);
        State s = d.state();
        if (s == State.OPEN && d.require().filter(e -> !holds(p, e)).isPresent()) s = State.LOCKED;
        RealmRun run = run(p.getUUID(), id);
        if (run != null && run.state() != null) s = run.state();
        return Optional.of(new Seen(id, d, s));
    }

    /** Those the player knows about. @param only these, or all when empty */
    static List<Seen> all(ServerPlayer p, List<ResourceLocation> only) {
        List<ResourceLocation> ids = only.isEmpty() ? all().keySet().stream().sorted().toList() : only;
        return ids.stream().flatMap(id -> of(p, id).stream()).filter(s -> s.state != State.HIDDEN).toList();
    }

    private static Map<ResourceLocation, RealmDef> all() {
        return MceServices.get().stories().current().realms();
    }

    static RealmRun run(UUID who, ResourceLocation id) {
        return MceServices.get().progress().own("realm").of(who, id.toString()) instanceof RealmRun r ? r : null;
    }

    public static boolean open(ServerPlayer p, ResourceLocation id) {
        return of(p, id).filter(s -> s.state == State.OPEN).isPresent();
    }

    /** Whether the player was there. */
    public static boolean seen(UUID who, ResourceLocation id) {
        RealmRun r = run(who, id);
        return r != null && r.seen();
    }

    private static boolean holds(ServerPlayer p, Expr e) {
        return Evaluator.eval(e, MceServices.get().npcs().context(p)) instanceof Value.Bool(boolean b) && b;
    }

    private static RealmDef with(RealmDef d, RealmDef.Change c) {
        return new RealmDef(
                c.name().orElse(d.name()),
                c.about().or(d::about),
                c.anchor().or(d::anchor),
                c.item().or(d::item),
                c.color().or(d::color),
                c.state().orElse(d.state()),
                d.require(),
                c.shut().or(d::shut),
                d.changes(),
                d.first(),
                d.enter(),
                d.rules());
    }
}
