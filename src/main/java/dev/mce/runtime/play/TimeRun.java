package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Realm;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** The hours fly by. */
final class TimeRun extends OwnRun<Realm.Time> {
    private long start = -1, end;
    private int gone;

    TimeRun(Realm.Time what) {
        super(what);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        var level = p.serverLevel();
        if (start < 0) {
            start = level.getDayTime();
            end = Sky.next(start, what.to());
        }
        int all = (int) Math.round(what.seconds() * 20);
        gone++;
        double t = all == 0 ? 1 : gone / (double) all;
        Sky.set(level, start + Math.round((end - start) * Sky.smooth(t)));
        if (t < 1) return true;
        what.stay().ifPresent(s -> Sky.stands(level, s));
        Sky.settle(level);
        return false;
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("start", start);
        o.addProperty("end", end);
        o.addProperty("gone", gone);
    }

    @Override
    protected void load(JsonObject o) {
        start = o.get("start").getAsLong();
        end = o.get("end").getAsLong();
        gone = o.get("gone").getAsInt();
    }
}
