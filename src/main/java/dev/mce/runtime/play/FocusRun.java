package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Sleuth;
import net.minecraft.server.level.ServerPlayer;

/** The player may concentrate; the world is slowed only while nobody else is in it. */
final class FocusRun extends OwnRun<Sleuth.Focus> {
    private final SlowTime time = new SlowTime(7);
    private boolean on;

    FocusRun(Sleuth.Focus what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("seconds", what.seconds() * (1 + GrowRun.more(p, "focus")));
        if (Always.known(p, where)) o.addProperty("quiet", true);
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        on = o.get("on").getAsBoolean();
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        time.tick(p, on && what.on() && what.slow());
        return true;
    }

    @Override
    protected void end(ServerPlayer p) {
        time.usual();
    }

    @Override
    protected void gone() {
        time.usual();
    }
}
