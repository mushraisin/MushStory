package dev.mce.runtime.npc;

import com.google.gson.JsonObject;
import dev.mce.data.model.NpcDef;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** What a character of the story does at this moment and where it is, in words for the author (D244). */
public final class NpcNow {
    private NpcNow() {}

    /**
     * {@code now}: what it does, {@code step}: which part of it, {@code stuck}: no way leads there, {@code far}: how many
     * blocks away, -1 in another world; left out when it is nowhere.
     */
    public static JsonObject of(ServerPlayer p, ResourceLocation id) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id.toString());
        NpcPlaces.Far at = NpcPlaces.far(p, id).orElse(null);
        if (at == null) {
            o.addProperty("now", NpcPlaces.dead(p.server, id) ? "dead" : "nowhere");
            return o;
        }
        NpcEntity npc = at.level().getEntity(at.who()) instanceof NpcEntity n ? n : null;
        Vec3 pos = npc == null ? at.at() : npc.position();
        o.addProperty("far", at.level() == p.level() ? (int) Math.round(pos.distanceTo(p.position())) : -1);
        o.addProperty("now", npc == null ? "unloaded" : npc.seenBy(p) ? now(npc) : "hidden");
        if (npc == null) return o;
        if (npc.errands() != null) o.addProperty("step", npc.errands());
        else if (now(npc).equals("routine"))
            o.addProperty("step", npc.motion().roundStep() + 1 + "/" + npc.def().flatMap(NpcDef::routine).map(r -> r.steps().size()).orElse(1));
        if (npc.motion().blocked()) o.addProperty("stuck", true);
        return o;
    }

    private static String now(NpcEntity npc) {
        if (npc.fighting()) return "fight";
        if (npc.pair().isPresent()) return "pair";
        if (npc.motion().leading()) return npc.motion().waitingForFollower() ? "waits" : "leads";
        if (npc.errands() != null) return "errand";
        if (npc.directed != null) return npc.directed.holds() ? "told" : "talk";
        if (npc.talkingTo != null) return "talk";
        if (npc.companion()) return "follows";
        NpcDef d = npc.def().orElse(null);
        if (d == null) return "stands";
        if (NpcRound.now(npc, d)) return "routine";
        if (NpcDay.now(npc, d).isPresent()) return "day";
        return d.patrol().isPresent() ? "patrol" : "stands";
    }

    /** The nearest one of this kind, when its land is loaded. */
    public static Optional<NpcEntity> nearest(ServerPlayer p, ResourceLocation id) {
        return NpcPlaces.far(p, id)
                .flatMap(at -> at.level().getEntity(at.who()) instanceof NpcEntity n ? Optional.of(n) : Optional.empty());
    }

    /** @param what a word of {@link dev.mce.data.expr.Expr.Who#WORDS} */
    public static boolean does(NpcEntity npc, String what) {
        String now = now(npc);
        boolean walks = !npc.getNavigation().isDone();
        return switch (what) {
            case "walks" -> walks;
            case "stuck" -> npc.motion().blocked();
            case "stands" -> !walks && !now.equals("fight");
            case "talks" -> now.matches("talk|told");
            case "errand" -> now.equals("errand");
            case "fights" -> now.equals("fight");
            case "follows" -> now.matches("follows|pair");
            case "leads" -> now.matches("leads|waits");
            default -> false;
        };
    }

    /** The author goes to it, or it comes to the author; where it lives does not change. */
    public static void meet(ServerPlayer p, ResourceLocation id, boolean here) {
        NpcPlaces.Far at = NpcPlaces.far(p, id).orElse(null);
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot()).scale(3);
        Vec3 before = p.position().add(look);
        if (at == null || here && at.level() != p.level()) {
            NpcPlaces.put(p, id, "move", before.x + " " + before.y + " " + before.z);
            return;
        }
        Optional<NpcEntity> npc = at.level().getEntity(at.who()) instanceof NpcEntity n ? Optional.of(n) : Optional.empty();
        if (!here) {
            Vec3 to = npc.map(NpcEntity::position).orElse(at.at());
            p.teleportTo(at.level(), to.x - look.x, to.y, to.z - look.z, p.getYRot(), 0);
            return;
        }
        if (npc.isPresent()) npc.get().teleportTo(before.x, before.y, before.z);
        else NpcPlaces.fetch(p.server, at.who(), n -> n.teleportTo(before.x, before.y, before.z));
    }
}
