package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Riddle;
import dev.mce.runtime.story.Actions;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;

/** A find under a brush (D273): what is noticed happens at once, the rest when it is clean. */
final class UnearthRun extends OwnRun<Riddle.Unearth> {
    private final Set<Integer> found = new HashSet<>();
    private String end;

    UnearthRun(Riddle.Unearth what) {
        super(what);
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (end != null) return;
        if (!o.has("found")) {
            end = o.get("end").getAsString();
            return;
        }
        int i = o.get("found").getAsInt();
        if (i >= 0 && i < what.tags().size() && found.add(i)) Actions.run(p, what.tags().get(i).actions(), where);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        return end == null;
    }

    @Override
    protected List<Action> over() {
        return "SOLVED".equals(end) ? what.solved() : List.of();
    }
}
