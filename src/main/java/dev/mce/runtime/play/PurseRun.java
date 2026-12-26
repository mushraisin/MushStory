package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Money;
import dev.mce.runtime.story.Inventories;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;

/** The purse of a player (D168): it takes in every fragment, and on the way there are some to be found. */
public final class PurseRun extends OwnRun<Money.Purse> {
    private static final String FOUND = "found", LOST = "lost";
    /** Those found by chance are gone after so many ticks. */
    private static final int LEAVES = 20 * 240;

    private Vec3 stood, safe;
    /** Minutes on the way since the last find, and what the next one takes of the usual time. */
    private double way, next = 0.5;

    PurseRun(Money.Purse what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("total", Fragments.in(p));
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (p.tickCount % 10 != 3 || p.isDeadOrDying() || p.isSpectator()) return true;
        if (!p.isCreative()) sweep(p);
        if (p.onGround() && !p.isInLava()) safe = p.position();
        if (p.tickCount % 20 == 3) walk(p);
        return true;
    }

    /** Pieces do not lie in the pockets. */
    private static void sweep(ServerPlayer p) {
        int n = p.getInventory()
                .clearOrCountMatchingItems(Fragments::is, -1, p.inventoryMenu.getCraftSlots());
        if (n > 0) Fragments.gain(p, n, List.of());
    }

    private void walk(ServerPlayer p) {
        Vec3 at = p.position(), went = stood == null ? Vec3.ZERO : at.subtract(stood).multiply(1, 0, 1);
        stood = at;
        if (what.every() == 0 || went.length() < 0.5 || went.length() > 12 || p.isPassenger()) return;
        way += 1 / 60.0;
        if (way < what.every() * next || busy(p)) return;
        way = 0;
        next = 0.7 + p.getRandom().nextDouble() * 0.6;
        Vec3 to = FindRun.ahead(p, at, went.normalize(), 9, 15);
        if (to == null || MceServices.get().progress().own("scatter").of(p.getUUID(), FOUND) != null) return;
        int n = what.least() + p.getRandom().nextInt(Math.max(1, what.most() - what.least() + 1));
        lay(p, FOUND, n, 2, to, LEAVES);
    }

    private static void lay(ServerPlayer p, String id, int n, double radius, Vec3 at, int leaves) {
        var progress = MceServices.get().progress();
        progress.own(p, new Money.Scatter(id, Optional.empty(), n, radius, List.of()), Always.WORLD);
        if (progress.own("scatter").of(p.getUUID(), id) instanceof ScatterRun r) r.at(p.serverLevel(), at, leaves);
    }

    /** Some stay where the player has died, together with those that were not fetched the last time. */
    void onDeath(ServerPlayer p) {
        if (p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        int n = Fragments.in(p) * what.loses() / 100;
        if (n == 0) return;
        Fragments.set(p, Fragments.in(p) - n);
        if (MceServices.get().progress().own("scatter").of(p.getUUID(), LOST) instanceof ScatterRun r) n += r.left();
        lay(p, LOST, n, 1.3, safe != null && safe.distanceTo(p.position()) < 24 ? safe : p.position(), 0);
    }

    /** The player throws some down, for somebody else. */
    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        int n = Fragments.take(p, Math.clamp(o.get("throw").getAsInt(), 1, 64));
        if (n > 0) p.drop(new ItemStack(Fragments.item(), n), false, true);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("way", way);
    }

    @Override
    protected void load(JsonObject o) {
        way = o.has("way") ? o.get("way").getAsDouble() : 0;
    }
}
