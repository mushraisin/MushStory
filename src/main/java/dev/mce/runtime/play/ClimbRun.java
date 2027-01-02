package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Own;
import net.minecraft.server.level.ServerPlayer;

/** Climbing is done by the client, as all walking is; here is what others see and what falling must not do. */
final class ClimbRun extends OwnRun<Own.Climb> {
    private boolean hangs;

    ClimbRun(Own.Climb what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("seconds", what.seconds() * (1 + GrowRun.more(p, "climb")));
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        String how = o.get("how").getAsString();
        hangs = !how.equals("off");
        p.resetFallDistance();
        switch (how) {
            case "climb" -> play(p, "climb", true, 1.3);
            case "hang" -> play(p, "hang", true, 1);
            case "up" -> play(p, "mantle", false, 1);
            default -> still(p);
        }
    }

    @Override
    protected boolean lifts() {
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (hangs) p.resetFallDistance();
        return true;
    }

    @Override
    protected void end(ServerPlayer p) {
        if (hangs) still(p);
    }
}
