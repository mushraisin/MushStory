package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Crossing;
import dev.mce.data.model.Journey;
import dev.mce.data.model.RealmDef.State;
import dev.mce.runtime.stage.GateEntity;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/** What the story has said about one world to a player, and whether they were there (D233). It stays for good. */
public final class RealmRun extends OwnRun<Crossing.Realm> {
    /** Null: as the document says. */
    private State state;

    private boolean seen, all;
    /** On the way there: 0 not at all, 1 it has to begin, 2 it goes on. */
    private int goes;
    /** The gate the player went through, or null. */
    private GateEntity.Sign gate;

    private String to = "";

    RealmRun(Crossing.Realm what) {
        super(what);
        take(what);
    }

    private void take(Crossing.Realm now) {
        all = now.all();
        switch (now.how()) {
            case OPEN -> state = State.OPEN;
            case LOCK -> state = State.LOCKED;
            case HIDE -> state = State.HIDDEN;
            case USUAL -> state = null;
            case GO -> goes = 1;
        }
        latest = now;
    }

    private Crossing.Realm latest;

    State state() {
        return state;
    }

    boolean seen() {
        return seen;
    }

    @Override
    protected boolean again(Crossing.Realm now) {
        take(now);
        return true;
    }

    /** The player goes there now. @param gate where from, or null */
    static void go(ServerPlayer p, Realms.Seen where, GateEntity.Sign gate) {
        var own = MceServices.get().progress();
        own.own(p, new Crossing.Realm(where.id(), Crossing.How.GO, false), "realm " + where.id());
        RealmRun r = Realms.run(p.getUUID(), where.id());
        if (r != null) r.gate = gate;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (all) {
            all = false;
            for (ServerPlayer x : List.copyOf(p.server.getPlayerList().getPlayers()))
                if (x != p) MceServices.get().progress().own(x, new Crossing.Realm(what.realm(), latest.how(), false), where);
        }
        if (goes == 1) begin(p);
        else if (goes == 2 && !SkipRun.on(p.getUUID())) there(p);
        return true;
    }

    private void begin(ServerPlayer p) {
        to = Realms.of(p, what.realm()).flatMap(s -> s.now().anchor()).orElse("");
        goes = to.isEmpty() ? 0 : 2;
        if (goes == 2) MceServices.get().progress().own(p, way(to), where);
    }

    /** Through the dark to a place. */
    public static Journey.Skip way(String to) {
        return new Journey.Skip(
                Optional.empty(),
                Optional.empty(),
                Optional.of(to),
                Optional.empty(),
                Optional.empty(),
                List.of(),
                Optional.empty(),
                Optional.empty(),
                false,
                Journey.Look.DARK,
                Optional.of(0.5),
                0.5,
                List.of(),
                List.of());
    }

    private void there(ServerPlayer p) {
        goes = 0;
        if (gate != null && gate.both()) GateEntity.across(p.server, to, gate);
        gate = null;
        p.setPortalCooldown(40); // one may arrive in a gate
        boolean first = !seen;
        seen = true;
        MceServices.get().progress().own("realm").changed();
        Realms.of(p, what.realm()).ifPresent(s -> {
            List<Action> does = new ArrayList<>(first ? s.now().first() : List.of());
            does.addAll(s.now().enter());
            Actions.run(p, does, where);
        });
    }

    @Override
    protected void save(JsonObject o) {
        if (state != null) o.addProperty("state", state.id);
        o.addProperty("seen", seen);
    }

    @Override
    protected void load(JsonObject o) {
        goes = 0;
        all = false;
        state = null;
        if (o.has("state")) for (State s : State.values()) if (s.id.equals(o.get("state").getAsString())) state = s;
        seen = o.has("seen") && o.get("seen").getAsBoolean();
    }
}
