package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryPart;
import dev.mce.runtime.story.StoryWorld;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** All runs of one kind of {@link Own}: begins, ends, saves them and keeps the client told (D84). */
public final class OwnPart<A extends Own> implements StoryPart {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Play");

    /** So much nearer somebody else has to be before the one who leads changes. */
    private static final double KEEPS = 0.7;

    private record Key(UUID who, String name) {}

    private final Function<A, OwnRun<A>> make;
    private final Map<Key, OwnRun<A>> all = new LinkedHashMap<>();
    private boolean dirty;

    OwnPart(Function<A, OwnRun<A>> make) {
        this.make = make;
    }

    @SuppressWarnings("unchecked")
    public void begin(ServerPlayer p, Own what, String where) {
        if (what.endsAll()) {
            for (Key k : List.copyOf(all.keySet())) if (k.who.equals(p.getUUID())) end(k, p);
            return;
        }
        Key key = new Key(p.getUUID(), what.name());
        OwnRun<A> was = all.get(key);
        if (was != null && what.on() && was.again((A) what)) {
            dirty = true;
            return;
        }
        end(key, p);
        if (!what.on() && !what.stays()) return;
        put(key, (A) what, where);
        if (was != null) all.get(key).after(was);
        all.get(key).from = p.position();
        dirty = true;
    }

    private void put(Key key, A what, String where) {
        OwnRun<A> r = make.apply(what);
        r.where = where;
        all.put(key, r);
    }

    private OwnRun<A> end(Key key, ServerPlayer p) {
        OwnRun<A> r = all.remove(key);
        if (r == null) return null;
        dirty = true;
        r.alone = alone(r);
        if (p != null) {
            r.end(p);
            JsonObject o = new JsonObject();
            o.addProperty("name", key.name);
            MceNetwork.send(p, new PlayPayloads.Told(r.what.type(), false, o.toString()));
        }
        return r;
    }

    /** Ends the one with this name without what comes after it. */
    public void stop(ServerPlayer p, String name) {
        end(new Key(p.getUUID(), name), p);
    }

    /** The one with this name, or nothing. */
    public OwnRun<A> of(UUID who, String name) {
        return all.get(new Key(who, name));
    }

    /** One of them that may be the same thing in the world. */
    java.util.Optional<OwnRun<A>> like(java.util.function.Predicate<OwnRun<A>> which) {
        return all.values().stream().filter(which).findFirst();
    }

    /** Something is to be saved. */
    void changed() {
        dirty = true;
    }

    /** The client is told once more. */
    public void again(ServerPlayer p) {
        each(p.getUUID(), r -> r.told = null);
    }

    /** All of a player. */
    public void each(UUID who, java.util.function.Consumer<OwnRun<?>> does) {
        for (Key key : List.copyOf(all.keySet())) if (key.who.equals(who)) does.accept(all.get(key));
    }

    public void onDone(ServerPlayer p, JsonObject o) {
        OwnRun<A> r = of(p.getUUID(), o.has("name") ? o.get("name").getAsString() : "");
        if (r == null || p.isDeadOrDying() || p.isSpectator()) return;
        try {
            r.done(p, o);
            dirty = true;
        } catch (RuntimeException e) { // the client may send anything
            LOGGER.warn("Wrong answer to {}: {}", r.what.type(), o);
        }
    }

    private boolean alone(OwnRun<A> r) {
        return r.shared() == null
                || all.values().stream()
                        .noneMatch(x -> x != r && x.told != null && r.shared().equals(x.shared()));
    }

    /** Several players may have the same body or place before them: one of the runs moves it, the others look on. */
    private void lead(MinecraftServer server) {
        Map<Object, OwnRun<A>> first = new HashMap<>();
        all.forEach((key, r) -> {
            ServerPlayer p = server.getPlayerList().getPlayer(key.who);
            if (r.shared() == null || p == null) return;
            r.claims = r.claim(p) * (r.lead == null ? KEEPS : 1);
            first.merge(r.shared(), r, (a, b) -> b.claims < a.claims ? b : a);
        });
        for (OwnRun<A> r : all.values()) {
            OwnRun<A> l = r.shared() == null ? null : first.get(r.shared());
            r.lead = l == r ? null : l;
        }
    }

    @Override
    public void tick(MinecraftServer server) {
        lead(server);
        for (Key key : List.copyOf(all.keySet())) {
            OwnRun<A> r = all.get(key);
            ServerPlayer p = server.getPlayerList().getPlayer(key.who);
            if (r == null) continue;
            if (p == null) {
                if (r.told != null) {
                    r.alone = alone(r);
                    r.gone();
                }
                r.told = null;
                continue;
            }
            if (r.waits() && (p.isDeadOrDying() || dev.mce.runtime.story.StoryPause.on(p.getUUID()))) continue;
            if (r.lifts()) dev.mce.runtime.scene.Afloat.hold(p);
            if (r.told != p) tell(p, r); // also after a death and a new login
            if (r.tick(p) || all.get(key) != r) continue;
            end(key, p);
            Actions.run(p, r.over(), r.where);
        }
    }

    private void tell(ServerPlayer p, OwnRun<A> r) {
        boolean first = r.told == null;
        JsonElement o =
                Action.CODEC.encodeStart(JsonOps.INSTANCE, r.what).result().orElseThrow();
        if (!r.tell(p, o.getAsJsonObject(), first)) return;
        r.told = p;
        MceNetwork.send(p, new PlayPayloads.Told(r.what.type(), true, o.toString()));
    }

    @Override
    public void forget(ServerPlayer p, String story) {
        for (Key key : List.copyOf(all.keySet()))
            if (key.who.equals(p.getUUID())
                    && StoryWorld.story(all.get(key).where).equals(story)) end(key, p);
    }

    @Override
    public void clear() {
        all.values().forEach(OwnRun::gone);
        all.clear();
        dirty = false;
    }

    /** Goes to another moment (D189): a player hears of what is over, the rest is told anew. */
    public void back(MinecraftServer server, JsonArray to) {
        Map<Key, OwnRun<A>> had = new LinkedHashMap<>(all);
        clear();
        load(to);
        had.forEach((key, r) -> {
            ServerPlayer p = server.getPlayerList().getPlayer(key.who);
            if (p == null || r.told == null || all.containsKey(key)) return;
            JsonObject o = new JsonObject();
            o.addProperty("name", key.name);
            MceNetwork.send(p, new PlayPayloads.Told(r.what.type(), false, o.toString()));
        });
        dirty = true;
    }

    @Override
    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    @Override
    public JsonArray save() {
        JsonArray out = new JsonArray();
        all.forEach((key, r) -> Action.CODEC
                .encodeStart(JsonOps.INSTANCE, r.what)
                .result()
                .ifPresent(what -> {
                    JsonObject o = new JsonObject();
                    o.addProperty("player", key.who.toString());
                    o.addProperty("where", r.where);
                    o.add("what", what);
                    if (r.from != null)
                        o.add("from", OwnRun.json(List.of(r.from)).get(0));
                    r.save(o);
                    out.add(o);
                }));
        return out;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            Action.CODEC.parse(JsonOps.INSTANCE, o.get("what")).result().ifPresent(what -> {
                if (!(what instanceof Own own)) return;
                Key key = new Key(UUID.fromString(o.get("player").getAsString()), own.name());
                put(key, (A) own, o.get("where").getAsString());
                if (o.has("from")) all.get(key).from = OwnRun.vec(o.getAsJsonArray("from"));
                all.get(key).load(o);
            });
        }
    }
}
