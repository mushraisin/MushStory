package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Atlas;
import net.minecraft.server.level.ServerPlayer;

/** Somebody tells the player about a place of their map (D106); done at once. */
public final class MarkRun extends OwnRun<Atlas.Mark> {
    MarkRun(Atlas.Mark what) {
        super(what);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (MceServices.get().progress().own("map").of(p.getUUID(), what.map()) instanceof ChartRun r)
            r.mark(what.place(), what.known(), what.show());
        return false;
    }
}
