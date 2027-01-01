package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Horror;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Puts lamps out one after another and lights them again in the end; for all who are there (D95). */
final class LightsRun extends OwnRun<Horror.Lights> {
    private static final double SEEN = 160;

    private final List<BlockPos> lamps = new ArrayList<>();
    private final Random random = new Random();
    private ServerLevel level;
    private int age, out;
    private boolean dark, done;

    LightsRun(Horror.Lights what) {
        super(what);
    }

    private boolean plan(ServerPlayer p) {
        Vec3 middle = p.position();
        if (what.pos().isPresent() || what.anchor().isPresent()) {
            List<Vec3> at = points(p, List.of(what.pos().orElse(V3.ZERO)), what.anchor());
            if (at.isEmpty()) return false;
            middle = at.get(0);
        }
        level = p.serverLevel();
        Vec3 from = middle;
        int r = (int) Math.ceil(what.radius());
        BlockPos b = BlockPos.containing(middle);
        for (int x = SectionPos.blockToSectionCoord(b.getX() - r);
                x <= SectionPos.blockToSectionCoord(b.getX() + r);
                x++)
            for (int z = SectionPos.blockToSectionCoord(b.getZ() - r);
                    z <= SectionPos.blockToSectionCoord(b.getZ() + r);
                    z++) {
                if (!level.hasChunk(x, z)) continue;
                level.getChunk(x, z).findBlockLightSources((at, s) -> {
                    boolean near = at.getCenter().distanceTo(from) <= what.radius();
                    if (near && s.getFluidState().isEmpty()) lamps.add(at.immutable());
                });
            }
        Collections.shuffle(lamps, random);
        if (what.how() == Horror.Way.TOWARDS)
            lamps.sort(Comparator.comparingDouble(at -> -at.getCenter().distanceToSqr(p.position())));
        return true;
    }

    @Override
    protected boolean waits() {
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (level == null && !plan(p)) return false;
        age++;
        int ticks = (int) Math.round(what.seconds() * 20);
        if (!dark) {
            if (what.how() == Horror.Way.FLICKER && age < ticks) {
                if (age % 3 == 0) flicker(age / (double) ticks);
            } else if (what.how() == Horror.Way.ONCE ? age >= ticks : true) {
                boolean all = age >= ticks || what.how() == Horror.Way.FLICKER;
                int want = all ? lamps.size() : lamps.size() * age / Math.max(1, ticks);
                if (want > out) put(lamps.subList(what.how() == Horror.Way.FLICKER ? 0 : out, want), true, true);
                out = Math.max(out, want);
                dark = all;
            }
        }
        if (dark && !done) {
            done = true;
            Actions.run(p, what.then(), where);
        }
        return what.stay() == 0 || age < ticks + what.stay() * 20;
    }

    /** Each blinks on its own, the nearer the end the longer it is out. */
    private void flicker(double part) {
        List<BlockPos> off = new ArrayList<>(), on = new ArrayList<>();
        for (BlockPos at : lamps) (random.nextDouble() < 0.2 + 0.5 * part ? off : on).add(at);
        put(off, true, false);
        put(on, false, false);
    }

    private void put(List<BlockPos> some, boolean off, boolean last) {
        var dark = MceServices.lamps();
        List<BlockPos> now =
                some.stream().filter(at -> last || dark.dark(level, at) != off).toList();
        if (now.isEmpty()) return;
        now.forEach(at -> dark.put(level, at, off));
        for (ServerPlayer p : level.players())
            if (p.position().distanceTo(now.get(0).getCenter()) < SEEN) send(p, now, off, last);
    }

    private static void send(ServerPlayer p, List<BlockPos> some, boolean off, boolean last) {
        JsonObject o = new JsonObject();
        JsonArray list = new JsonArray();
        for (BlockPos at : some) {
            list.add(at.getX());
            list.add(at.getY());
            list.add(at.getZ());
        }
        o.add("lamps", list);
        o.addProperty("off", off);
        o.addProperty("last", last);
        MceNetwork.send(p, new PlayPayloads.Told("lights", true, o.toString()));
    }

    /** A player who comes back finds it as dark as it was. */
    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (level != null && out > 0) send(p, lamps.subList(0, out), true, false);
        return true;
    }

    @Override
    protected void end(ServerPlayer p) {
        if (level != null) put(List.copyOf(lamps), false, false);
    }

    @Override
    protected void gone() {
        end(null);
        level = null;
        lamps.clear();
        age = out = 0;
        dark = false;
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("done", done);
    }

    @Override
    protected void load(JsonObject o) {
        done = o.has("done") && o.get("done").getAsBoolean();
    }
}
