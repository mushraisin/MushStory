package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Sleuth;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** A camera: what is in the picture is seen by the client, how near it was is looked at here. */
final class PhotoRun extends OwnRun<Sleuth.Photo> {
    private final Set<String> taken = new TreeSet<>();
    private final List<Vec3> places = new ArrayList<>();

    PhotoRun(Sleuth.Photo what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (places.isEmpty())
            for (var s : what.subjects())
                places.add(s.pos()
                        .flatMap(v -> points(p, List.of(v), s.anchor()).stream().findFirst())
                        .orElse(null));
        o.add("places", at());
        JsonArray t = new JsonArray();
        taken.forEach(t::add);
        o.add("taken", t);
        return true;
    }

    private JsonArray at() {
        JsonArray at = new JsonArray();
        for (Vec3 v : places)
            at.add(v == null ? new JsonArray() : json(List.of(v)).get(0));
        return at;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        p.level().playSound(p, p.blockPosition(), SoundEvents.SPYGLASS_STOP_USING, SoundSource.PLAYERS, 1, 1.4f);
        if (!o.has("ids")) return;
        for (var id : o.getAsJsonArray("ids")) {
            for (int i = 0; i < what.subjects().size(); i++) {
                var s = what.subjects().get(i);
                if (!s.id().equals(id.getAsString()) || taken.contains(s.id()) || !near(p, s, places.get(i))) continue;
                taken.add(s.id());
                told = null;
                MceServices.get().progress().own(p, new Sleuth.Clue(true, s.id(), s.text(), Optional.empty()), where);
                Actions.run(p, s.actions(), where);
            }
        }
    }

    private static boolean near(ServerPlayer p, Sleuth.Photo.Subject s, Vec3 place) {
        double far = s.far() + 3;
        if (s.npc().isPresent())
            return MceServices.get().npcs().find(p, s.npc().get(), far).isPresent();
        return place != null && place.distanceTo(p.position()) < far;
    }

    @Override
    protected void save(JsonObject o) {
        o.add("places", at());
        JsonArray t = new JsonArray();
        taken.forEach(t::add);
        o.add("taken", t);
    }

    @Override
    protected void load(JsonObject o) {
        o.getAsJsonArray("places").forEach(v -> {
            JsonArray a = v.getAsJsonArray();
            places.add(a.isEmpty() ? null : vec(a));
        });
        o.getAsJsonArray("taken").forEach(x -> taken.add(x.getAsString()));
    }
}
