package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Handing;
import dev.mce.data.model.Together;
import dev.mce.runtime.story.Inventories;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Somebody holds something out to the player (D117). */
final class OfferRun extends HandRun<Handing.Offer> {
    /** When it changes hands, when the hands part, how long it can be looked at. */
    private static final int PASSES = 18, PARTS = 36, LONGEST = 1200;

    OfferRun(Handing.Offer what) {
        super(what);
    }

    @Override
    protected boolean again(Handing.Offer now) {
        return now.equals(what);
    }

    private ItemStack thing() {
        return new ItemStack(BuiltInRegistries.ITEM.get(what.item()), 1);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (!find(p, what.npc())) return true;
        age++;
        switch (phase) {
            case "waits" -> {
                if (lead != null) return true; // they turn to somebody else now
                if (!stands(p)) {
                    free();
                    return true;
                }
                if (!npc.getMainHandItem().is(BuiltInRegistries.ITEM.get(what.item()))) holds(thing());
                plays("offer_hand");
                if (tired(what.seconds())) {
                    outcome = what.refused();
                    return false;
                }
            }
            case "gives" -> {
                if (age == PASSES) Inventories.give(p, what.item(), what.count(), false);
                if (age < PARTS) return true;
                if (what.looks()) phase("shown");
                else return took();
            }
            default -> {
                return age < LONGEST || took();
            }
        }
        return true;
    }

    private boolean took() {
        outcome = what.taken();
        return false;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (o.has("seen") && phase.equals("shown")) age = LONGEST;
        if (!phase.equals("waits") || lead != null || !near(p) || npc.pair().isPresent()) return;
        if (o.has("take") && hands(p, Together.GIVE, thing())) phase("gives");
        if (o.has("refuse") && !what.must()) {
            outcome = what.refused();
            phase("no");
            age = LONGEST;
        }
    }
}
