package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Grow;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/** The story shows the player their skills (D109); it goes on when they have looked. */
final class GrowOpenRun extends OwnRun<Grow.Open> {
    private boolean shown;

    GrowOpenRun(Grow.Open what) {
        super(what);
    }

    private Optional<GrowRun> skills(ServerPlayer p) {
        return MceServices.get().progress().own("growth").of(p.getUUID(), "") instanceof GrowRun r
                ? Optional.of(r)
                : Optional.empty();
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (shown) return skills(p).map(GrowRun::isOpen).orElse(false);
        if (skills(p).isEmpty()) MceServices.get().progress().own(p, Grow.Skills.usual(Grow.Where.PLACE), where);
        var r = skills(p).orElseThrow();
        if (r.told != p) return true; // the client does not know it yet
        if (r.rests(p)) return false; // nothing to see for the one they play; the story goes on
        r.open(p);
        shown = true;
        return true;
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }
}
