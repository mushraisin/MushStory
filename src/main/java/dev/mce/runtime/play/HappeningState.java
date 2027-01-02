package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Happening;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** One large event in the world (D277); all players who are in it share this one. */
final class HappeningState {
    /** So far outside one is still in it, so that nobody goes in and out at its edge. */
    static final int OUT = 16;

    final Happening what;
    ServerLevel level;
    Vec3 place;

    /** Who is there now. */
    final Map<UUID, ServerPlayer> here = new LinkedHashMap<>();

    /** From 0; -1 while it has not begun. */
    int stage = -1;
    /** Until it begins, or until the time of the stage is over; in ticks. */
    int left;
    double done;
    /** The most players there were in this stage: what is asked does not become less when somebody goes. */
    int most = 1;
    /** How often the stage has begun: again after it was late. */
    int round;
    /** 1 all of it is over, -1 lost. */
    int over;

    /** The scene of this stage was seen to play, and is over. */
    private boolean plays, played;
    /** What the players have already struck in it, for when it begins once more. */
    private java.util.Map<String, Integer> struck = java.util.Map.of();
    private boolean begun;
    /** A stage has begun, and its actions for all were not done yet. */
    boolean moved;

    HappeningState(Happening what) {
        this.what = what;
        left = what.start() * 20;
    }

    Happening.Stage now() {
        return stage < 0 || stage >= what.stages().size() ? null : what.stages().get(stage);
    }

    boolean near(ServerPlayer p, int more) {
        if (level == null || p.serverLevel() != level || p.isSpectator()) return false;
        double r = what.reach() + more, x = p.getX() - place.x, z = p.getZ() - place.z;
        return x * x + z * z < r * r; // however high it goes
    }

    int needs() {
        Happening.Goal g = now() == null ? null : now().goal().orElse(null);
        return g == null ? 0 : g.grows() ? Mth.ceil(g.count() * (1 + 0.6 * (most - 1))) : g.count();
    }

    /** A player has done something; {@code named}: it counts only for those who ask for just this. */
    boolean did(Deed.Does does, Holder<?> of, String name, double much, boolean named) {
        Happening.Goal g = over != 0 || now() == null ? null : now().goal().orElse(null);
        if (g == null || g.does() != does || named && g.of().isEmpty()) return false;
        if (does.named() ? !does.fits(name, g.of()) : g.of().isPresent() && (of == null || !Deed.fits(of, g.of().get()))) return false;
        done = Math.min(needs(), done + much);
        return true;
    }

    /** @return something has changed that has to be kept */
    boolean tick() {
        if (over != 0 || level == null) return false;
        if (stage < 0) {
            if (left > 0) left--;
            if (left > 0 || here.isEmpty()) return false;
            go(0);
            return true;
        }
        if (here.isEmpty()) return false; // it waits for them
        most = Math.max(most, here.size());
        Happening.Stage s = now();
        if (!begun) scene(s);
        else if (plays && s.scene().isPresent() && !runs(s.scene().get())) {
            plays = false;
            played = true;
        }
        if (s.seconds() > 0 && left > 0) left--;
        boolean timed = s.seconds() > 0, all = s.goal().isPresent() && done >= needs(), late = timed && left <= 0;
        if (all || late && (s.goal().isEmpty() || s.late() == Happening.Late.ON)) go(stage + 1);
        else if (late && s.late() == Happening.Late.LOST) {
            quiet();
            over = -1;
        } else if (late) go(stage);
        else if (!timed && s.goal().isEmpty()) {
            if (s.scene().isPresent() && !played) return false;
            go(stage + 1);
        } else {
            if (played && s.loops()) again(s);
            return false;
        }
        return true;
    }

    private boolean runs(ResourceLocation scene) {
        return MceServices.get().scenes().runs(scene);
    }

    private void scene(Happening.Stage s) {
        begun = true;
        played = false;
        if (s.scene().isEmpty()) return;
        List<ServerPlayer> all = List.copyOf(here.values());
        if (!runs(s.scene().get())) MceServices.get().scenes().start(s.scene().get(), all.getFirst(), all);
        plays = runs(s.scene().get());
        var id = s.scene().get();
        if (plays) MceServices.get().scenes().then(id, left -> ended(id, left));
        played = !plays; // it cannot play: the stage does not hang on it
    }

    private void again(Happening.Stage s) {
        scene(s);
        if (plays && !struck.isEmpty()) MceServices.get().scenes().struck(s.scene().get(), struck);
    }

    /** The scene is over, and what follows begins at once: nothing of it may be gone for a moment. */
    private void ended(ResourceLocation of, java.util.Map<String, Integer> bears) {
        Happening.Stage s = now();
        if (over != 0 || s == null || !plays || !s.scene().equals(java.util.Optional.of(of))) return;
        plays = false;
        played = true;
        struck = bears;
        if (here.isEmpty()) return; // it goes on when somebody is there
        if (s.seconds() == 0 && s.goal().isEmpty()) go(stage + 1);
        else if (s.loops()) again(s);
    }

    /** What the stage has begun stops with it. */
    void quiet() {
        if (plays && now() != null) now().scene().ifPresent(MceServices.get().scenes()::over);
        plays = false;
    }

    void go(int to) {
        // the same scene goes on through two stages without a cut
        var next = to < what.stages().size() ? what.stages().get(to).scene() : java.util.Optional.<ResourceLocation>empty();
        if (now() == null || to == stage || !now().scene().equals(next)) quiet();
        if (to >= what.stages().size()) {
            over = 1;
            return;
        }
        round = to == stage ? round + 1 : 0;
        stage = to;
        struck = java.util.Map.of();
        left = now().seconds() * 20;
        done = 0;
        most = Math.max(1, here.size());
        begun = played = false;
        moved = true;
        if (!here.isEmpty()) scene(now()); // at once: a thing that is in both scenes must not vanish between them
    }

    // --- what is kept and told ---

    void save(JsonObject o) {
        o.addProperty("stage", stage);
        o.addProperty("left", left);
        o.addProperty("done", done);
        o.addProperty("most", most);
        o.addProperty("round", round);
    }

    void load(JsonObject o) {
        if (!o.has("stage")) return;
        stage = o.get("stage").getAsInt();
        left = o.get("left").getAsInt();
        done = o.get("done").getAsDouble();
        most = o.get("most").getAsInt();
        round = o.get("round").getAsInt();
    }

    void tell(JsonObject o) {
        o.add("place", OwnRun.json(List.of(place)).get(0));
        o.addProperty("world", level.dimension().location().toString());
        o.addProperty("stage", stage);
        o.addProperty("seconds", Mth.ceil(left / 20.0));
        o.addProperty("done", (int) Math.floor(done));
        o.addProperty("needs", needs());
        o.addProperty("here", here.size());
        o.addProperty("over", over);
    }
}
