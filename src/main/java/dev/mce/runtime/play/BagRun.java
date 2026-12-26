package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Bag;
import dev.mce.runtime.bag.BagMoves;
import dev.mce.runtime.bag.BagRules;
import net.minecraft.server.level.ServerPlayer;

/** The bag with cells (D102); what lies where is in {@link dev.mce.runtime.bag.Carried}. */
final class BagRun extends OwnRun<Bag> {
    BagRun(Bag what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (what.on()) BagRules.begin(p, large(p));
        return true;
    }

    /** Skills make the pockets taller and give slots at hand, as far as the game has them (D129, D154). */
    private Bag large(ServerPlayer p) {
        int more = (int) Math.min(GrowRun.many(p, "bag"), Bag.MOST / what.width() - what.height());
        int slots = (int) Math.min(what.slots() + GrowRun.many(p, "slot"), Bag.HAND);
        return new Bag(
                what.on(),
                what.width(),
                what.height() + Math.max(0, more),
                what.sizes(),
                what.packs(),
                slots,
                what.belts(),
                what.lamp());
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (what.on()) BagRules.tick(p);
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        BagMoves.on(p, o);
    }

    /** New rules begin right after it: only when there are none the backpack comes off. */
    @Override
    protected void end(ServerPlayer p) {
        if (what.on())
            p.server.tell(new net.minecraft.server.TickTask(p.server.getTickCount(), () -> {
                var now = dev.mce.MceServices.get().progress().own("bag").of(p.getUUID(), "");
                if (!(now instanceof BagRun r) || !r.what.on()) BagRules.end(p);
            }));
    }
}
