package dev.mce.runtime.power;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Dolls;
import dev.mce.data.model.Effort;
import dev.mce.data.model.Gun;
import dev.mce.data.model.Haunt;
import dev.mce.data.model.Loose;
import dev.mce.data.model.Power;
import dev.mce.data.model.Tape;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** One of the {@link Power}s as it is in the world now (D282). */
final class OpenPower {
    /** Ticks it takes to go. */
    static final int GOES = 30;

    final int id;
    final Power what;
    final String where;
    final ResourceKey<Level> level;
    final Vec3 at, from;
    /** All its places, and where it looks. */
    final List<Vec3> places;

    final float turn;
    /** Whoever has begun it: what comes when it breaks is for them. */
    final Set<UUID> who = new LinkedHashSet<>();

    /** Ticks since it began. */
    int age;
    /** Ticks since it began to go, -1 while it stays. */
    int gone = -1;

    boolean broken;
    /** What is left of the strength of a shield. */
    double left;
    /** Ticks since something has last hit it. */
    int quiet = 10_000;
    /** Where the foot of a ray is now. */
    Vec3 foot;

    /** Who stands at a weapon, and ticks until it can shoot again. */
    UUID user;

    int loads;
    /** Which handle of something heavy each of them holds, how much is done, and how many it takes now. */
    final Map<UUID, Integer> holds = new HashMap<>();

    /** The character who holds one, too. */
    Helper helper;

    double done;
    boolean finished;
    int needs = 1;

    /** What only its own kind knows of it, and what of that lay on the disk. */
    Object state;

    String kept = "";
    /** Players for whom {@link Power#then} has come, when it comes for each by themselves. */
    final Set<UUID> served = new HashSet<>();

    /** Who is in it now, and who has been told of it. */
    final Set<UUID> in = new HashSet<>();

    final Map<UUID, ServerPlayer> told = new HashMap<>();

    OpenPower(int id, Power what, String where, ResourceKey<Level> level, List<Vec3> places, float turn) {
        this.id = id;
        this.what = what;
        this.where = where;
        this.level = level;
        this.places = List.copyOf(places);
        this.turn = turn;
        at = places.getFirst();
        from = places.getLast();
        foot = at;
        left = what instanceof Power.Dome d ? d.strength() : 0;
    }

    int comes() {
        return (int) Math.round(what.seconds() * 20);
    }

    boolean whole() {
        return gone < 0 && age >= comes();
    }

    /** How much of it is there, 0 to 1. */
    double much() {
        if (gone >= 0) return Math.max(0, 1 - gone / (double) GOES);
        return comes() == 0 ? 1 : Math.min(1, age / (double) comes());
    }

    /** Something of it can be felt already. */
    boolean works() {
        return gone < 0 && (what instanceof Power.Ray ? whole() : much() > 0.3);
    }

    void goes() {
        if (gone < 0) gone = 0;
    }

    /** What the clients have to know. */
    JsonObject seen() {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        JsonObject w = Action.CODEC.encodeStart(JsonOps.INSTANCE, what).getOrThrow().getAsJsonObject();
        for (String s : new String[] {"then", "hit", "broken", "entered", "used", "lost"}) w.remove(s);
        o.add("what", w);
        o.add("at", vec(at));
        o.add("from", vec(from));
        o.add("foot", vec(foot));
        o.addProperty("age", age);
        o.addProperty("gone", gone);
        o.addProperty("broken", broken);
        o.addProperty("left", left);
        if (what instanceof Gun) {
            o.addProperty("turn", turn);
            o.addProperty("loads", loads);
            o.addProperty("user", user == null ? "" : user.toString());
        }
        if (what instanceof Effort) {
            o.addProperty("turn", turn);
            o.add("places", Efforts.places(places));
            Efforts.state(this, o, needs);
        }
        if (what instanceof Haunt) Haunts.state(this, o);
        if (what instanceof Tape || what instanceof Dolls) {
            o.addProperty("turn", turn);
            o.add("places", Efforts.places(places));
        }
        if (what instanceof Tape) Tapes.state(this, o);
        if (what instanceof Loose) Loosen.state(this, o);
        if (what instanceof Power.Weightless w0 && w0.self()) {
            JsonArray a = new JsonArray();
            who.forEach(u -> a.add(u.toString()));
            o.add("who", a);
        }
        return o;
    }

    /** The beginning of something new about it. */
    JsonObject news() {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        return o;
    }

    static JsonArray vec(Vec3 v) {
        JsonArray a = new JsonArray();
        a.add(v.x);
        a.add(v.y);
        a.add(v.z);
        return a;
    }

    CompoundTag save() {
        CompoundTag o = new CompoundTag();
        o.putString("what", Action.CODEC.encodeStart(JsonOps.INSTANCE, what).getOrThrow().toString());
        o.putString("where", where);
        o.putString("level", level.location().toString());
        ListTag all = new ListTag();
        for (Vec3 v : places) {
            CompoundTag p = new CompoundTag();
            put(p, "at", v);
            all.add(p);
        }
        o.put("places", all);
        o.putFloat("turn", turn);
        o.putDouble("done", done);
        o.putBoolean("finished", finished);
        o.putInt("age", age);
        o.putInt("gone", gone);
        o.putDouble("left", left);
        ListTag w = new ListTag();
        who.forEach(u -> w.add(StringTag.valueOf(u.toString())));
        o.put("who", w);
        // as bytes: a text of more than 64 KiB cannot be written
        if (what instanceof Tape) o.putByteArray("keeps", Tapes.kept(this).getBytes(StandardCharsets.UTF_8));
        if (what instanceof Loose) o.putByteArray("keeps", Loosen.kept(this).getBytes(StandardCharsets.UTF_8));
        ListTag s = new ListTag();
        served.forEach(u -> s.add(StringTag.valueOf(u.toString())));
        o.put("served", s);
        return o;
    }

    private static void put(CompoundTag o, String name, Vec3 v) {
        o.putDouble(name + "X", v.x);
        o.putDouble(name + "Y", v.y);
        o.putDouble(name + "Z", v.z);
    }

    private static Vec3 get(CompoundTag o, String name) {
        return new Vec3(o.getDouble(name + "X"), o.getDouble(name + "Y"), o.getDouble(name + "Z"));
    }

    static OpenPower load(int id, CompoundTag o) {
        var what = (Power) Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(o.getString("what"))).getOrThrow();
        var level = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(o.getString("level")));
        List<Vec3> places = new ArrayList<>();
        for (Tag t : o.getList("places", Tag.TAG_COMPOUND)) places.add(get((CompoundTag) t, "at"));
        if (places.isEmpty()) places = List.of(get(o, "at"), get(o, "from"));
        OpenPower p = new OpenPower(id, what, o.getString("where"), level, places, o.getFloat("turn"));
        p.done = o.getDouble("done");
        p.finished = o.getBoolean("finished");
        p.age = o.getInt("age");
        p.gone = o.getInt("gone");
        p.left = o.getDouble("left");
        for (Tag t : o.getList("who", Tag.TAG_STRING)) p.who.add(UUID.fromString(t.getAsString()));
        p.kept = o.contains("keeps") ? new String(o.getByteArray("keeps"), StandardCharsets.UTF_8) : o.getString("kept");
        for (Tag t : o.getList("served", Tag.TAG_STRING)) p.served.add(UUID.fromString(t.getAsString()));
        return p;
    }
}
