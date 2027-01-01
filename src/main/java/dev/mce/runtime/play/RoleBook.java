package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Hero;
import dev.mce.data.model.RealmDef.State;
import dev.mce.data.model.RoleDef;
import dev.mce.data.model.Roles;
import dev.mce.runtime.story.StoryTold;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** How the characters of a player are just now (D257). */
public final class RoleBook {
    private RoleBook() {}

    /** @param now the document with all that is different now, @param state after what the story said */
    record Seen(ResourceLocation id, RoleDef now, State state) {}

    private static Map<ResourceLocation, RoleDef> all() {
        return MceServices.get().stories().current().roles();
    }

    static Optional<RoleDef> def(ResourceLocation id) {
        return Optional.ofNullable(all().get(id));
    }

    /** What is said about a character when they are played, if a document says it. */
    static Optional<Hero.One> one(String hero) {
        return all().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(Map.Entry::getValue)
                .filter(r -> r.hero().equals(hero))
                .findFirst()
                .map(RoleDef::one);
    }

    static Optional<Seen> of(ServerPlayer p, ResourceLocation id) {
        RoleDef d = all().get(id);
        if (d == null) return Optional.empty();
        for (RoleDef.Change c : d.changes()) if (holds(p, c.require())) d = with(d, c);
        State s = d.state();
        if (s == State.OPEN && d.require().filter(e -> !holds(p, e)).isPresent()) s = State.LOCKED;
        RoleRun run = run(p.getUUID(), id);
        if (run != null && run.state() != null) s = run.state();
        return Optional.of(new Seen(id, d, s));
    }

    /** Those the player knows about. @param only these, or all when empty */
    static List<Seen> all(ServerPlayer p, List<ResourceLocation> only) {
        List<ResourceLocation> ids = only.isEmpty() ? all().keySet().stream().sorted().toList() : only;
        return ids.stream().flatMap(id -> of(p, id).stream()).filter(s -> s.state != State.HIDDEN).toList();
    }

    static RoleRun run(UUID who, ResourceLocation id) {
        return MceServices.get().progress().own("role").of(who, id.toString()) instanceof RoleRun r ? r : null;
    }

    /** The same; it is there from now on. */
    static RoleRun made(ServerPlayer p, ResourceLocation id) {
        if (run(p.getUUID(), id) == null)
            MceServices.get().progress().own(p, new Roles.Role(id, Roles.How.POINTS, 0, Optional.empty(), false), "role " + id);
        return run(p.getUUID(), id);
    }

    /** Whom the player plays. */
    static String who(ServerPlayer p) {
        return MceServices.get().progress().own("heroes").of(p.getUUID(), "") instanceof HeroesRun h ? h.who() : Hero.ME;
    }

    public static boolean open(ServerPlayer p, ResourceLocation id) {
        return of(p, id).filter(s -> s.state == State.OPEN).isPresent();
    }

    static boolean holds(ServerPlayer p, Expr e) {
        return Evaluator.eval(e, MceServices.get().npcs().context(p)) instanceof Value.Bool(boolean b) && b;
    }

    static boolean done(ServerPlayer p, RoleDef.Task t) {
        return MceServices.get().quests().state(p.getUUID(), t.quest()).equals("completed");
    }

    static boolean heard(ServerPlayer p, RoleDef.Talk t) {
        return StoryTold.of().is(p.getUUID(), "heard", t.dialogue().toString());
    }

    /** Without the mod that brings fragments points are paid with. */
    static RoleDef.Price price(RoleDef d) {
        return d.price() == RoleDef.Price.FRAGMENTS && !dev.mce.core.Ready.here() ? RoleDef.Price.POINTS : d.price();
    }

    /** What the player can pay with for this character. */
    static int has(ServerPlayer p, ResourceLocation id, RoleDef d) {
        return switch (price(d)) {
            case FRAGMENTS -> Fragments.in(p);
            case LEVELS -> p.experienceLevel;
            case POINTS -> points(p, id, d);
        };
    }

    private static int points(ServerPlayer p, ResourceLocation id, RoleDef d) {
        int all = 0;
        for (RoleDef.Task t : d.tasks()) if (t.points() > 0 && done(p, t)) all += t.points();
        for (RoleDef.Talk t : d.talks()) if (t.points() > 0 && heard(p, t)) all += t.points();
        RoleRun r = run(p.getUUID(), id);
        return Math.max(0, r == null ? all : all + r.granted - (price(d) == RoleDef.Price.POINTS ? r.spent : 0));
    }

    /** @param of role_points or role_step, whose name comes after the last stroke */
    public static int level(ServerPlayer p, String of, String what) {
        if (of.equals("role_points")) {
            ResourceLocation id = ResourceLocation.parse(what);
            return def(id).map(d -> points(p, id, d)).orElse(0);
        }
        int at = what.lastIndexOf('/');
        RoleRun r = run(p.getUUID(), ResourceLocation.parse(what.substring(0, at)));
        return r == null ? 0 : r.learned(what.substring(at + 1));
    }

    static int cost(RoleDef.Step s, int learned) {
        return s.cost() + s.more() * learned;
    }

    /** Why a step cannot be learned now: {@code done needs shut dear}, or {@code can}. */
    static String may(ServerPlayer p, ResourceLocation id, RoleDef d, RoleDef.Step s) {
        RoleRun r = run(p.getUUID(), id);
        int has = r == null ? 0 : r.learned(s.id());
        if (has >= s.times()) return "done";
        if (s.needs().stream().anyMatch(n -> r == null || r.learned(n) == 0)) return "needs";
        if (s.require().filter(e -> !holds(p, e)).isPresent()) return "shut";
        return has(p, id, d) < cost(s, has) ? "dear" : "can";
    }

    private static RoleDef with(RoleDef d, RoleDef.Change c) {
        return new RoleDef(
                d.hero(),
                c.name().or(d::name),
                c.about().or(d::about),
                d.color(),
                c.state().orElse(d.state()),
                d.require(),
                c.shut().or(d::shut),
                d.changes(),
                d.plays(),
                d.price(),
                d.steps(),
                d.tasks(),
                d.talks(),
                c.room().orElse(d.room()),
                d.body());
    }
}
