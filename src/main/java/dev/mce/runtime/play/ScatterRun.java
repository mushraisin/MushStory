package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Money;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Fragments that lie about (D168): only this player sees and takes them. */
public final class ScatterRun extends OwnRun<Money.Scatter> {
    /** So many pieces lie there at most; each may be worth more than one. */
    static final int MOST = 9;

    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));

    private final List<Vec3> at = new ArrayList<>();
    private final List<Integer> worth = new ArrayList<>();
    private String level = "";
    private int leaves, age;

    ScatterRun(Money.Scatter what) {
        super(what);
    }

    static boolean near(ServerPlayer p, Vec3 piece) {
        Vec3 d = piece.subtract(p.position());
        return d.horizontalDistanceSqr() < 1.5 * 1.5 && d.y > -1.5 && d.y < 2.4;
    }

    /** They lie here, not where the story says; {@code leaves}: after so many ticks they are gone, 0: never. */
    void at(ServerLevel in, Vec3 middle, int leaves) {
        this.leaves = leaves;
        lay(in, middle);
    }

    int left() {
        return worth.stream().mapToInt(n -> n).sum();
    }

    private void lay(ServerLevel in, Vec3 middle) {
        at.clear();
        worth.clear();
        level = in.dimension().location().toString();
        int n = Math.min(MOST, what.count());
        double turn = in.getRandom().nextDouble() * Mth.TWO_PI;
        for (int i = 0; i < n; i++) {
            double far = n == 1 ? 0 : what.radius() * Math.sqrt((i + 0.5) / n), a = turn + i * GOLDEN;
            Vec3 to = Fragments.ground(in, middle.add(Math.cos(a) * far, 0, Math.sin(a) * far), 3);
            at.add(to != null ? to : middle);
            worth.add(what.count() / n + (i < what.count() % n ? 1 : 0));
        }
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (at.isEmpty()) {
            var spot = Travel.spot(p, V3.ZERO, what.anchor());
            if (spot.isEmpty()) return false;
            Vec3 middle = what.anchor().isEmpty() && from != null ? from : spot.get().pos();
            if (!spot.get().level().isLoaded(net.minecraft.core.BlockPos.containing(middle))) return false;
            lay(spot.get().level(), middle);
        }
        o.addProperty("level", level);
        o.add("at", json(at));
        JsonArray w = new JsonArray();
        worth.forEach(w::add);
        o.add("worth", w);
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (at.isEmpty()) return true; // its place is not there yet
        if (leaves > 0 && ++age > leaves) return false;
        if (p.isSpectator() || p.isDeadOrDying() || busy(p)) return true;
        if (!p.level().dimension().location().toString().equals(level)) return true;
        int got = 0;
        List<Vec3> from = new ArrayList<>();
        for (int i = at.size() - 1; i >= 0; i--)
            if (near(p, at.get(i))) {
                from.add(at.remove(i));
                got += worth.remove(i);
            }
        if (got == 0) return true;
        Fragments.gain(p, got, from);
        told = null; // the rest of them
        return !at.isEmpty();
    }

    @Override
    protected List<Action> over() {
        return at.isEmpty() ? what.then() : List.of();
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("level", level);
        o.addProperty("leaves", leaves);
        o.addProperty("age", age);
        o.add("at", json(at));
        JsonArray w = new JsonArray();
        worth.forEach(w::add);
        o.add("worth", w);
    }

    @Override
    protected void load(JsonObject o) {
        level = o.get("level").getAsString();
        leaves = o.get("leaves").getAsInt();
        age = o.get("age").getAsInt();
        o.getAsJsonArray("at").forEach(v -> at.add(vec(v.getAsJsonArray())));
        o.getAsJsonArray("worth").forEach(v -> worth.add(v.getAsInt()));
    }
}
