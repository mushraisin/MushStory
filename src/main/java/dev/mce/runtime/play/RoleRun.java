package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Hero;
import dev.mce.data.model.RealmDef.State;
import dev.mce.data.model.RoleDef;
import dev.mce.data.model.Roles;
import dev.mce.runtime.story.Actions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/** What the story has said about one character of the player, and what that one has learned (D257). It stays for good. */
public final class RoleRun extends OwnRun<Roles.Role> {
    /** Null: as the document says. */
    private State state;

    /** Points the story has given, and what has been paid for steps. */
    int granted, spent;

    /** How often each step is learned. */
    final Map<String, Integer> learned = new HashMap<>();

    private Roles.Role latest;

    RoleRun(Roles.Role what) {
        super(what);
        latest = what;
        take(what);
    }

    private void take(Roles.Role now) {
        switch (now.how()) {
            case OPEN -> state = State.OPEN;
            case LOCK -> state = State.LOCKED;
            case HIDE -> state = State.HIDDEN;
            case USUAL -> state = null;
            case POINTS -> granted += now.much();
            default -> {}
        }
        latest = now;
    }

    State state() {
        return state;
    }

    int learned(String step) {
        return learned.getOrDefault(step, 0);
    }

    @Override
    protected boolean again(Roles.Role now) {
        if (latest != null) return queue(now);
        take(now);
        return true;
    }

    /** Two in one tick: what waits is done first. */
    private boolean queue(Roles.Role now) {
        if (told != null) does(told);
        else latest = null;
        take(now);
        return true;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (latest != null) does(p);
        return true;
    }

    private void does(ServerPlayer p) {
        Roles.Role now = latest;
        latest = null;
        if (now.all())
            for (ServerPlayer x : List.copyOf(p.server.getPlayerList().getPlayers()))
                if (x != p)
                    MceServices.get().progress().own(x, new Roles.Role(what.role(), now.how(), now.much(), now.step(), false), where);
        RoleBook.def(what.role()).ifPresent(d -> {
            switch (now.how()) {
                case PLAY -> play(p, d, List.of());
                case LEARN -> d.steps().stream().filter(s -> now.step().filter(s.id()::equals).isPresent()).findFirst()
                        .filter(s -> learned(s.id()) < s.times())
                        .ifPresent(s -> learn(p, s, 0));
                case FORGET -> forget(p, d);
                default -> {}
            }
        });
        MceServices.get().progress().own("role").changed();
    }

    /** They have learned it. @param paid what it has cost */
    void learn(ServerPlayer p, RoleDef.Step s, int paid) {
        learned.merge(s.id(), 1, Integer::sum);
        spent += paid;
        MceServices.get().progress().own("role").changed();
        RoleGifts.count(p);
        Actions.run(p, s.then(), where);
    }

    private void forget(ServerPlayer p, RoleDef d) {
        if (RoleBook.price(d) == RoleDef.Price.FRAGMENTS) Fragments.set(p, Fragments.in(p) + spent);
        if (RoleBook.price(d) == RoleDef.Price.LEVELS) p.giveExperienceLevels(spent);
        spent = 0;
        learned.clear();
        RoleGifts.count(p);
    }

    /** The player goes on as this character, then this happens. */
    static void play(ServerPlayer p, RoleDef d, List<dev.mce.data.model.Action> then) {
        var heroes = MceServices.get().progress().own("heroes").of(p.getUUID(), "");
        boolean already = RoleBook.who(p).equals(d.hero());
        if (already) {
            Actions.run(p, then, "role " + d.hero());
            return;
        }
        // those of a story are as the story says; else this one comes as the document says
        var cast = heroes == null ? List.of(d.one()) : List.<Hero.One>of();
        MceServices.get()
                .progress()
                .own(p, new Hero.Heroes(true, cast, Optional.of(d.hero()), Optional.empty(), Hero.Open.ONCE, false, 0, true, then),
                        "role " + d.hero());
    }

    @Override
    protected void save(JsonObject o) {
        if (state != null) o.addProperty("state", state.id);
        o.addProperty("granted", granted);
        o.addProperty("spent", spent);
        JsonObject all = new JsonObject();
        learned.forEach(all::addProperty);
        o.add("learned", all);
    }

    @Override
    protected void load(JsonObject o) {
        latest = null;
        state = null;
        if (o.has("state")) for (State s : State.values()) if (s.id.equals(o.get("state").getAsString())) state = s;
        granted = o.get("granted").getAsInt();
        spent = o.get("spent").getAsInt();
        learned.clear();
        o.getAsJsonObject("learned").entrySet().forEach(e -> learned.put(e.getKey(), e.getValue().getAsInt()));
    }
}
