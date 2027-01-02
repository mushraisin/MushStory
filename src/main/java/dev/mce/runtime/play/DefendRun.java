package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Defend;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryPause;
import dev.mce.runtime.story.Travel;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** A player who keeps something whole while enemies come in waves (D270). */
final class DefendRun extends OwnRun<Defend> {
    private DefendWar war;
    /** The waves whose actions were done for this player. */
    private int did;
    private String last = "";

    DefendRun(Defend what) {
        super(what);
        war = new DefendWar(what);
    }

    DefendWar war() {
        return war;
    }

    /** Whoever has it from the same place of the story is in the same one. */
    @Override
    protected Object shared() {
        return where + " " + what.name();
    }

    /** Whoever has begun it keeps it. */
    @Override
    protected double claim(ServerPlayer p) {
        return war.level == null ? 2 : 1;
    }

    private boolean begins(ServerPlayer p) {
        V3 none = new V3(0, 0, 0);
        List<V3> first = List.of(what.at().orElse(none));
        List<Vec3> place = points(p, first, what.anchor()), spots = points(p, what.from(), what.anchor());
        if (place.isEmpty() || spots.size() != what.from().size()) return false;
        war.npc = what.npc().flatMap(n -> MceServices.get().npcs().find(p, n, 128)).orElse(null);
        if (what.npc().isPresent() && war.npc == null) return false;
        war.place = war.npc != null ? war.npc.position() : place.get(0);
        war.spots = spots;
        war.level = what.anchor().flatMap(a -> Travel.spot(p, none, what.anchor())).map(Travel.Spot::level).orElse(p.serverLevel());
        return true;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        share();
        if (war.level == null && !begins(p)) return false;
        about(o);
        return true;
    }

    private void share() {
        if (lead instanceof DefendRun r && r.war != war) {
            war = r.war;
            did = Math.max(did, war.fights ? war.wave : war.wave - 1);
        }
    }

    private void about(JsonObject o) {
        o.addProperty("name", what.name());
        war.tell(o);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (war.level == null) return true;
        share();
        if (StoryPause.on(p.getUUID())) return true;
        if (war.npc != null && war.npc.isRemoved()) war.npc = MceServices.get().npcs().find(p, what.npc().orElseThrow(), 128).orElse(war.npc);
        war.players.put(p.getUUID(), !p.isDeadOrDying() && !p.isSpectator());
        if (lead == null) war.tick();
        if (war.fights && did <= war.wave && war.wave < what.waves().size()) {
            did = war.wave + 1;
            Actions.run(p, what.waves().get(war.wave).actions(), where);
        }
        if (p.tickCount % 4 == 0 || war.over != 0) news(p);
        return war.over == 0;
    }

    private void news(ServerPlayer p) {
        JsonObject o = new JsonObject();
        about(o);
        o.addProperty("over", war.over);
        if (o.toString().equals(last)) return;
        last = o.toString();
        MceNetwork.send(p, new PlayPayloads.Told("defend", true, last));
    }

    @Override
    protected List<Action> over() {
        return war.over > 0 ? what.then() : war.over < 0 ? what.lost() : List.of();
    }

    @Override
    protected void end(ServerPlayer p) {
        war.players.remove(p.getUUID());
        if (alone) war.end();
    }

    @Override
    protected void gone() {
        // nobody is there to see it; its enemies stay in the world and are found again
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("did", did);
        if (war.level != null) war.save(o);
    }

    @Override
    protected void load(JsonObject o) {
        did = o.has("did") ? o.get("did").getAsInt() : 0;
        war.load(o);
    }
}
