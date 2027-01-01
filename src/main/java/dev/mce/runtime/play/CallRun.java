package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Far;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** Somebody far away wants to talk (D105): it rings, the player answers or not. */
final class CallRun extends OwnRun<Far.Call> {
    private enum Stage {
        RINGS,
        /** The player has the device before them and looks for the signal or wipes the glass. */
        TAKEN,
        TALKS
    }

    private Stage stage = Stage.RINGS;
    private int left;
    private boolean missed;

    CallRun(Far.Call what) {
        super(what);
        left = (int) (what.seconds() * 20);
    }

    private String key() {
        return Far.key(what.npc(), what.called());
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (busy(p)) return false; // after the talk or the scene
        DeviceRun.who(p.getUUID(), what.npc(), what.called()).entrySet().forEach(e -> o.add(e.getKey(), e.getValue()));
        o.addProperty("at", what.at().orElseGet(() -> Far.usual(key())));
        stage = Stage.RINGS;
        DeviceRun own = DeviceRun.of(p.getUUID(), what.by());
        if (own == null || own.what.gives())
            DeviceRun.give(p, what.by()); // a call nobody can take would stop the story
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (told == null) return true;
        if (stage == Stage.TALKS) {
            if (busy(p)) return true;
            DeviceRun r = DeviceRun.of(p.getUUID(), what.by());
            if (r != null) r.with(null);
            return false;
        }
        if (stage == Stage.TAKEN || what.seconds() <= 0 || busy(p) || --left > 0) return true;
        miss(p);
        return false;
    }

    private void miss(ServerPlayer p) {
        missed = true;
        DeviceRun r = DeviceRun.of(p.getUUID(), what.by());
        if (r == null) return;
        r.keep(key(), "missed", "");
        r.told = null;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (stage == Stage.TALKS) return;
        if (o.has("take") && DeviceRun.holds(p, what.by())) stage = Stage.TAKEN;
        else if (o.has("drop")) stage = Stage.RINGS;
        else if (o.has("talk") && stage == Stage.TAKEN && !inTalk(p)) {
            DeviceRun r = DeviceRun.of(p.getUUID(), what.by());
            if (r != null) r.with(key());
            stage = Stage.TALKS;
            MceServices.get().dialogues().start(p, what.talk());
            MceServices.get().dialogues().turns.voice(p.getUUID());
        }
    }

    @Override
    protected List<Action> over() {
        return missed ? what.missed() : what.then();
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("left", left);
    }

    @Override
    protected void load(JsonObject o) {
        left = o.get("left").getAsInt();
    }
}
