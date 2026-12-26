package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Hero;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.npc.Reach;
import dev.mce.runtime.story.Travel;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Where the heroes are in the beginning, and the choice shown to an author who only wants to look at it (D91). */
public final class HeroStands {
    private HeroStands() {}

    /** The character of the story who stands for this one, if there is one around. */
    static Optional<NpcEntity> there(ServerPlayer p, Kept k) {
        return MceServices.get().npcs().find(p, k.id(), 128);
    }

    /** @param beside how many already stand beside the player, as nobody said where they are */
    static int find(ServerPlayer p, Kept k, int beside) {
        var npc = there(p, k);
        var spot =
                k.def.pos().or(() -> k.def.anchor().map(a -> V3.ZERO)).flatMap(v -> Travel.spot(p, v, k.def.anchor()));
        if (spot.isPresent()) k.stands(spot.get().level(), spot.get().pos(), p.getYRot());
        else if (npc.isPresent())
            k.stands(p.serverLevel(), npc.get().position(), npc.get().getYRot());
        else if (NpcPlaces.far(p, k.id()).isPresent()) {
            var far = NpcPlaces.far(p, k.id()).get();
            k.stands(far.level(), far.at(), 0);
        } else {
            Vec3 side = p.getLookAngle().multiply(1, 0, 1).normalize().yRot((float) Math.PI / -2);
            k.stands(p.serverLevel(), p.position().add(side.scale(1.5 * ++beside)), p.getYRot());
        }
        return beside;
    }

    /** The character of the story stands for them from now on, also one who is far from everybody (D170). */
    static void take(ServerPlayer p, Kept k) {
        var near = there(p, k);
        if (near.isPresent()) {
            NpcEntity n = near.get();
            k.body = n.getUUID();
            k.home = n.home();
            MceServices.get().progress().world().leaves(n);
            n.moveTo(k.at.x, k.at.y, k.at.z, k.yaw, 0);
            n.setHome(k.at);
            return;
        }
        var far = NpcPlaces.far(p, k.id()).orElse(null);
        if (far == null) return;
        k.body = far.who();
        k.home = far.at();
        MceServices.get().progress().world().leaves(k.body, k.id(), k.home);
        ServerLevel to = k.in(p.server);
        if (far.level() == to && far.at().distanceTo(k.at) < 0.1) return;
        k.coming = true;
        var where = List.of(new Reach.Spot(far.level(), far.at()), new Reach.Spot(to, k.at));
        MceServices.get().npcs().reach().then(where, () -> {
            k.coming = false;
            if (far.level() != to) { // a new body stands there soon
                NpcPlaces.leave(p.server, far.who());
                k.body = null;
            } else if (to.getEntity(far.who()) instanceof NpcEntity n) {
                n.moveTo(k.at.x, k.at.y, k.at.z, k.yaw, 0);
                n.setHome(k.at);
            }
        });
    }

    /** Nobody plays them any more: who came with the story leaves, the others are taken home when it begins anew. */
    static void leave(MinecraftServer server, Kept k) {
        if (k.body == null) return;
        if (k.home == null) NpcPlaces.leave(server, k.body);
        else MceServices.get().progress().world().leaves(k.body, k.id(), k.home);
    }

    /** The same as in the story, but nobody is moved and nothing is changed. */
    public static JsonObject look(ServerPlayer p, Hero.Heroes what, List<Hero.One> cast) {
        HeroesRun run = new HeroesRun(new Hero.Heroes(
                true, what.cast().isEmpty() ? cast : what.cast(), what.as(), what.offer(), Hero.Open.ONCE, false, 0, true, List.of()));
        return run.look(p);
    }

    /** Those who can be played in this story, wherever in it that is said. */
    public static List<Hero.One> cast(Iterable<JsonElement> documents) {
        for (JsonElement d : documents) {
            JsonObject o = cast(d);
            if (o == null) continue;
            var action = dev.mce.data.model.Action.CODEC
                    .parse(com.mojang.serialization.JsonOps.INSTANCE, o)
                    .result();
            if (action.isPresent() && action.get() instanceof Hero.Heroes h) return h.cast();
        }
        return List.of();
    }

    private static JsonObject cast(JsonElement e) {
        if (e instanceof JsonArray a) {
            for (JsonElement x : a) {
                JsonObject o = cast(x);
                if (o != null) return o;
            }
        } else if (e instanceof JsonObject o) {
            boolean heroes = o.get("type") instanceof com.google.gson.JsonPrimitive t
                    && t.getAsString().equals("heroes");
            if (heroes && o.has("cast")) return o;
            for (var x : o.entrySet()) {
                JsonObject in = cast(x.getValue());
                if (in != null) return in;
            }
        }
        return null;
    }
}
