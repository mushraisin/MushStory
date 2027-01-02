package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Power;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** One of the {@link Power}s as this client knows it (D282). */
final class SeenPower {
    /** As on the server. */
    private static final int GOES = 30;
    /** So many blows are seen at once. */
    private static final int BLOWS = 8;

    static final class Blow {
        final Vec3 at;
        final float hard;
        int age;

        Blow(Vec3 at, float hard) {
            this.at = at;
            this.hard = hard;
        }
    }

    final Power what;
    final Vec3 at, from;
    /** Whose own it is; empty for a place. */
    final Set<String> who = new HashSet<>();

    /** Of a weapon and of something heavy, else null. */
    final SeenMachine machine;

    /** Of a screen, of figures and of a place that is not at rest, else null. */
    SeenMore more;

    final List<Blow> blows = new ArrayList<>();
    int age, gone;
    boolean broken;
    private double left, leftWas;
    private Vec3 foot, footWas;
    private Vec3 footTo;

    private SeenPower(Power what, Vec3 at, Vec3 from, JsonObject o) {
        this.what = what;
        this.at = at;
        this.from = from;
        machine = what instanceof dev.mce.data.model.Gun || what instanceof dev.mce.data.model.Effort ? new SeenMachine(what, at, o) : null;
        age = o.has("age") ? o.get("age").getAsInt() : 0;
        gone = o.has("gone") ? o.get("gone").getAsInt() : -1;
        broken = o.has("broken") && o.get("broken").getAsBoolean();
        foot = footWas = footTo = o.has("foot") ? PlayView.vec(o.getAsJsonArray("foot")) : at;
        left = leftWas = o.has("left") ? o.get("left").getAsDouble() : strength();
        if (o.has("who")) o.getAsJsonArray("who").forEach(w -> who.add(w.getAsString()));
    }

    static SeenPower of(JsonObject o) {
        return Action.CODEC.parse(JsonOps.INSTANCE, o.get("what")).result().orElse(null) instanceof Power p
                ? new SeenPower(p, PlayView.vec(o.getAsJsonArray("at")), PlayView.vec(o.getAsJsonArray("from")), o)
                : null;
    }

    /** Takes what only its kind has, once it is known that this one is kept. */
    void more(PlayTools tools, JsonObject o) {
        more = switch (what) {
            case dev.mce.data.model.Tape t -> new SeenTape(this, t, tools, o);
            case dev.mce.data.model.Dolls d -> new SeenDolls(this, d, tools, o);
            case dev.mce.data.model.Haunt h -> new SeenHaunt(this, h, o);
            case dev.mce.data.model.Loose l -> new SeenLoose(this, l, o);
            default -> null;
        };
        if (more == null) return;
        more.shown = o.has("look");
        more.id = o.has("id") ? o.get("id").getAsInt() : -1;
    }

    /** What has changed of it. */
    void news(JsonObject o) {
        if (more != null) more.news(o);
        if (machine != null) return;
        if (o.has("to")) footTo = PlayView.vec(o.getAsJsonArray("to"));
        if (o.has("left")) left = o.get("left").getAsDouble();
        if (!o.has("hit")) return;
        if (blows.size() >= BLOWS) blows.removeFirst();
        blows.add(new Blow(PlayView.vec(o.getAsJsonArray("hit")), o.get("hard").getAsFloat()));
    }

    void tick() {
        age++;
        if (gone >= 0) gone++;
        footWas = foot;
        foot = foot.lerp(footTo, 0.4);
        leftWas = left;
        if (machine != null) machine.tick();
        blows.removeIf(b -> ++b.age > 50);
    }

    private double strength() {
        return what instanceof Power.Dome d ? d.strength() : 0;
    }

    int comes() {
        return (int) Math.round(what.seconds() * 20);
    }

    /** How much of it has come, 0 to 1. */
    float come(float partial) {
        return comes() == 0 ? 1 : Mth.clamp((age + partial) / comes(), 0, 1);
    }

    /** How much of it is gone, 0 to 1. */
    float away(float partial) {
        return gone < 0 ? 0 : Mth.clamp((gone + partial) / GOES, 0, 1);
    }

    /** Seconds since it is there as a whole; below zero before. */
    float since(float partial) {
        return (age + partial - comes()) / 20;
    }

    boolean works() {
        return gone < 0 && (what instanceof Power.Ray ? age >= comes() : come(0) > 0.3);
    }

    Vec3 foot(float partial) {
        return footWas.lerp(foot, partial);
    }

    /** What is left of a shield, 0 to 1. */
    float left(float partial) {
        return strength() <= 0 ? 1 : (float) Mth.clamp(Mth.lerp(partial, leftWas, left) / strength(), 0, 1);
    }

    // --- who is in it ---

    boolean in(Vec3 at, String who) {
        if (!works()) return false;
        return switch (what) {
            case Power.Weightless w -> w.self()
                    ? this.who.contains(who)
                    : at.subtract(this.at).horizontalDistance() <= w.radius() && at.y > this.at.y - 1 && at.y < this.at.y + w.high();
            case Power.Ray r -> {
                Vec3 way = foot.subtract(from), me = at.add(0, 0.9, 0);
                double t = Math.clamp(me.subtract(from).dot(way) / Math.max(1e-6, way.lengthSqr()), 0, 1);
                yield from.add(way.scale(t)).distanceTo(me) < r.width() / 2 + 0.7;
            }
            case Power.Dome d -> at.distanceToSqr(this.at) < d.radius() * d.radius();
            default -> false;
        };
    }
}
