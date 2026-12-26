package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Riddle;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

/** A riddle in a window (D86): the client says how it went; whoever closes it may be asked again by the story. */
final class RiddleRun<A extends Riddle.Window> extends OwnRun<A> {
    private enum End {
        SOLVED,
        LOST,
        LEFT
    }

    private End end;

    RiddleRun(A what) {
        super(what);
    }

    private Item pick() {
        return what instanceof Riddle.Lock l && l.item().isPresent()
                ? BuiltInRegistries.ITEM.get(l.item().get())
                : null;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        Item pick = pick();
        if (pick == null || p.isCreative()) return true;
        int have = p.getInventory().countItem(pick);
        if (have == 0) end = End.LOST;
        o.addProperty("have", have);
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (o.has("broke")) {
            Item pick = pick();
            if (pick != null && !p.isCreative())
                p.getInventory().clearOrCountMatchingItems(s -> s.is(pick), 1, p.inventoryMenu.getCraftSlots());
        } else if (end == null) end = End.valueOf(o.get("end").getAsString());
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        return end == null;
    }

    @Override
    protected List<Action> over() {
        return end == End.SOLVED ? what.solved() : end == End.LOST ? what.lost() : List.of();
    }
}
