package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Travel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** One {@link Own} that goes on for a player. */
public abstract class OwnRun<A extends Own> {
    protected final A what;
    String where;
    /** Where the player stood when it began: places without an anchor are counted from here. */
    Vec3 from;
    /** The player who knows about it; another object after a death or a new login. */
    ServerPlayer told;
    /** Whoever moves what several players share, or null when it is this one. */
    OwnRun<A> lead;
    /** Nobody else has it when this one ends. */
    boolean alone = true;

    double claims;

    protected OwnRun(A what) {
        this.what = what;
    }

    /** Whether this place of the story has begun it. */
    public boolean from(String place) {
        return place.equals(where);
    }

    /**
     * The story asks for it again while it goes on.
     *
     * @return true when this one goes on, false when it begins anew
     */
    protected boolean again(A now) {
        return false;
    }

    /** Its time does not go on while the player is dead or has a window open (D258). */
    protected boolean waits() {
        return false;
    }

    /** The player may hang over nothing for long while it goes on, and is not thrown out of the server for it. */
    protected boolean lifts() {
        return false;
    }

    /** That of the world stays beside one of a story. */
    protected boolean goesOn() {
        return false;
    }

    /** This one takes the place of another with the same name. */
    protected void after(OwnRun<A> was) {}

    /** @return false when it is over */
    protected boolean tick(ServerPlayer p) {
        return true;
    }

    /**
     * Adds what the client has to know besides the action itself.
     *
     * @return false when it cannot begin yet; asked again in the next tick
     */
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        return true;
    }

    /** What is there only once in the world, whoever plays: a body, a place. */
    protected Object shared() {
        return null;
    }

    /** How near it is to this player; the nearest one leads. */
    protected double claim(ServerPlayer p) {
        return 1;
    }

    /** The player did something in it. */
    protected void done(ServerPlayer p, JsonObject o) {}

    protected void end(ServerPlayer p) {}

    /** Somebody begins to see the player. */
    protected void seen(ServerPlayer p, ServerPlayer by) {}

    /** The player has left the game. */
    protected void gone() {}

    /** What the story does when it is over. */
    protected List<Action> over() {
        return List.of();
    }

    protected void save(JsonObject o) {}

    protected void load(JsonObject o) {}

    // --- what most of them need ---

    protected static void play(ServerPlayer p, String anim, boolean loop, double speed) {
        MceServices.get().animations().play(p, ResourceLocation.fromNamespaceAndPath("mce", anim), loop, speed);
    }

    protected static void still(ServerPlayer p) {
        MceServices.get().animations().stop(p);
    }

    protected static boolean busy(ServerPlayer p) {
        return MceServices.get().npcs().busy(p.getUUID());
    }

    /** In a talk or a scene; a window of their own does not count, so that what they do in it is heard. */
    protected static boolean inTalk(ServerPlayer p) {
        return MceServices.get().npcs().held(p.getUUID());
    }

    /** To the player and to all who see them. */
    protected static void show(ServerPlayer p, String part, boolean on, JsonObject o) {
        o.addProperty("entity", p.getId());
        var told = new PlayPayloads.Told(part, on, o.toString());
        MceNetwork.send(p, told);
        for (ServerPlayer other : p.serverLevel().players())
            if (other != p && other.distanceToSqr(p) < 96 * 96) MceNetwork.send(other, told);
    }

    /** The points of a way in the world; empty while their anchor is not there. */
    protected List<Vec3> points(ServerPlayer p, List<V3> path, Optional<String> anchor) {
        List<Vec3> out = new ArrayList<>();
        for (V3 v : path) {
            var s = Travel.spot(p, v, anchor);
            if (s.isEmpty()) return List.of();
            out.add(
                    anchor.isEmpty() && from != null
                            ? from.add(v.x(), v.y(), v.z())
                            : s.get().pos());
        }
        return out;
    }

    protected static JsonArray json(List<Vec3> points) {
        JsonArray out = new JsonArray();
        for (Vec3 v : points) {
            JsonArray a = new JsonArray();
            a.add(v.x);
            a.add(v.y);
            a.add(v.z);
            out.add(a);
        }
        return out;
    }

    protected static Vec3 vec(JsonArray a) {
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }
}
