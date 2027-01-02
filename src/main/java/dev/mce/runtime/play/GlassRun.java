package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Glass;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** A mirror or a window hangs somewhere (D113); what is seen in it is up to the clients. */
final class GlassRun extends OwnRun<Glass> {
    private static final int AGAIN = 40;
    private static final double NEAR = 96;

    private final Set<UUID> know = new HashSet<>();
    private GlassPlace here, there;
    private JsonObject room;
    private int age;
    private boolean looked;
    /** Ticks until what comes after its deed. */
    private int after = -1;
    /** Where it has hung the last time: it does not follow the player. */
    private Vec3 hangs;

    private int looks;

    GlassRun(Glass what) {
        super(what);
    }

    private boolean find(ServerPlayer p) {
        if (here != null) return true;
        if (hangs != null) here = new GlassPlace(p.serverLevel(), hangs, Direction.from2DDataValue(looks));
        else
            GlassPlace.find(p, what.pos().orElse(V3.ZERO), what.anchor(), what.turn(), what.wide(), true, 3)
                    .ifPresent(g -> here = g);
        if (here == null) return false;
        hangs = here.at();
        looks = here.look().get2DDataValue();
        if (what.room().isEmpty()) return true;
        boolean mirror = what.kind() == Glass.Kind.MIRROR;
        there = GlassPlace.find(p, V3.ZERO, what.room(), 0, what.wide(), mirror, 1.5)
                .orElse(null);
        if (there != null) room = there.cut(there.box(what.wide(), what.tall(), mirror));
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (after >= 0 && after-- == 0) Actions.run(p, what.then(), where);
        if (age++ % AGAIN != 0) return true;
        if (here == null && !find(p)) return true;
        know.removeIf(id -> {
            ServerPlayer o = p.server.getPlayerList().getPlayer(id);
            return o == null || !near(o);
        });
        for (ServerPlayer o : here.level().players())
            if (near(o)) {
                boolean first = know.add(o.getUUID());
                MceNetwork.send(
                        o, new PlayPayloads.Told("glass", true, about(p, first).toString()));
            }
        return true;
    }

    /** Also after a death and a new login. */
    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        know.remove(p.getUUID());
        age = 0;
        return true;
    }

    private boolean near(ServerPlayer o) {
        return o.level() == here.level() && o.position().distanceTo(here.at()) < NEAR;
    }

    private JsonObject about(ServerPlayer p, boolean first) {
        JsonObject o = new JsonObject();
        o.addProperty("name", what.name());
        o.addProperty("of", p.getUUID().toString());
        o.addProperty("first", first);
        if (!first) return o;
        o.add("at", vec(here.at()));
        o.addProperty("look", here.look().get2DDataValue());
        o.addProperty("mirror", what.kind() == Glass.Kind.MIRROR);
        o.addProperty("wide", what.wide());
        o.addProperty("tall", what.tall());
        o.addProperty(
                "frame", what.look().frame().map(ResourceLocation::toString).orElse(""));
        boolean broken = looked && what.look().does() == Glass.Does.BREAKS;
        o.addProperty("glass", broken ? Glass.Pane.CRACKED.ordinal() : what.look().glass().ordinal());
        o.addProperty("does", what.look().does().id);
        o.addProperty("did", looked);
        what.look().words().ifPresent(w -> o.addProperty("words", w));
        o.addProperty("border", what.look().border().id);
        o.addProperty("shows", what.shows().id);
        o.addProperty("late", what.late());
        o.addProperty("looks", looked || what.then().isEmpty() && what.look().does() == Glass.Does.NOTHING ? 0 : Math.max(0.05, what.looks()));
        what.npc().ifPresent(n -> o.addProperty("npc", n.toString()));
        what.guest().ifPresent(n -> o.addProperty("guest", n.toString()));
        if (there == null) return o;
        o.add("from", vec(there.at()));
        o.addProperty("way", there.look().get2DDataValue());
        o.add("room", room);
        return o;
    }

    private static com.google.gson.JsonElement vec(Vec3 v) {
        return json(java.util.List.of(v)).get(0);
    }

    /** They have looked into it for long enough. */
    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (looked || !o.has("looked")) return;
        looked = true;
        after = switch (what.look().does()) {
            case NOTHING -> 0;
            case BREAKS -> 10;
            case REACHES -> 50;
            case WRITES -> 60;
        };
        if (after == 0) {
            after = -1;
            Actions.run(p, what.then(), where);
            return;
        }
        if (here == null) return;
        JsonObject now = about(p, false);
        now.addProperty("deed", true);
        for (ServerPlayer x : here.level().players()) if (know.contains(x.getUUID())) MceNetwork.send(x, new PlayPayloads.Told("glass", true, now.toString()));
    }

    /** The same one with something else in it hangs where it was. */
    @Override
    protected void after(OwnRun<Glass> was) {
        GlassRun w = (GlassRun) was;
        boolean same = w.what.anchor().equals(what.anchor())
                && w.what.pos().equals(what.pos())
                && w.what.turn() == what.turn()
                && w.what.wide() == what.wide();
        if (!same) return;
        hangs = w.hangs;
        looks = w.looks;
    }

    @Override
    protected void end(ServerPlayer p) {
        if (here == null) return;
        JsonObject o = about(p, false);
        for (ServerPlayer x : here.level().players())
            MceNetwork.send(x, new PlayPayloads.Told("glass", false, o.toString()));
    }

    @Override
    protected void gone() {
        here = null;
        know.clear();
        age = 0;
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("looked", looked);
        o.addProperty("after", after);
        o.addProperty("look", looks);
        if (hangs != null) o.add("at", vec(hangs));
    }

    @Override
    protected void load(JsonObject o) {
        looked = o.has("looked") && o.get("looked").getAsBoolean();
        after = o.has("after") ? o.get("after").getAsInt() : -1;
        looks = o.has("look") ? o.get("look").getAsInt() : 0;
        hangs = o.has("at") ? vec(o.getAsJsonArray("at")) : null;
    }
}
