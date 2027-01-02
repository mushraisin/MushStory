package dev.mce.runtime.power;

import dev.mce.MceServices;
import dev.mce.data.model.Effort;
import dev.mce.runtime.npc.Company;
import dev.mce.runtime.npc.NpcEntity;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A character who takes a free handle of something heavy, waits for a player there and moves it with them (D283). */
final class Helper {
    /** So far away they are looked for, and so near to the handles a player has to be. */
    private static final double FAR = 48, CALLS = 14;
    /** So far before the handle they stand, and as exactly. */
    private static final double BEFORE = 1.2, THERE = 0.35;

    private static final ResourceLocation POSE = ResourceLocation.fromNamespaceAndPath("mce", "push");

    private final ResourceLocation id;
    private NpcEntity npc;
    private int handle = -1, age;
    /** Somebody else has it go with them; whether it moves its arms now. */
    private boolean goes, pushes;

    Helper(ResourceLocation id) {
        this.id = id;
    }

    /** One more who can help. */
    boolean there() {
        return npc != null;
    }

    boolean is(UUID who) {
        return npc != null && npc.getUUID().equals(who);
    }

    void tick(ServerLevel level, OpenPower o, Effort e) {
        age++;
        if (npc != null && !free(npc)) {
            o.holds.remove(npc.getUUID());
            end();
        }
        boolean asked = o.places.stream().anyMatch(v -> level.players().stream().anyMatch(p -> p.isAlive() && !p.isSpectator() && p.position().distanceTo(v) < CALLS));
        if (npc == null && asked && age % 10 == 1) find(level, o);
        if (npc == null) return;
        UUID me = npc.getUUID();
        boolean held = o.holds.containsKey(me);
        if (!asked) {
            o.holds.remove(me);
            end();
            return;
        }
        if (!held && (handle < 0 || o.holds.containsValue(handle))) handle = near(o);
        if (handle < 0) { // all of them are taken
            npc.getNavigation().stop();
            return;
        }
        Vec3 at = o.places.get(handle), stand = at.add(Vec3.directionFromRotation(0, o.turn).scale(BEFORE));
        double off = npc.position().subtract(stand).horizontalDistance();
        if (off > THERE && !held) {
            plays(false);
            if (off > 1) npc.motion().walkTo(stand, 1.2);
            else {
                npc.getNavigation().stop();
                npc.getMoveControl().setWantedPosition(stand.x, npc.getY(), stand.z, 0.6);
            }
            return;
        }
        npc.getNavigation().stop();
        boolean helps = o.holds.keySet().stream().anyMatch(u -> !u.equals(me));
        // they look at whoever they wait for, and at their work while it goes on
        Vec3 eyes = helps ? at.add(0, 1.2, 0) : Optional.ofNullable(level.getNearestPlayer(npc, CALLS + 4)).map(p -> p.getEyePosition()).orElse(at);
        if (helps) Company.look(npc, eyes);
        else npc.getLookControl().setLookAt(eyes.x, eyes.y, eyes.z, 20, 30);
        plays(helps);
        if (helps && !held) o.holds.put(me, handle);
        else if (!helps) o.holds.remove(me);
    }

    private void find(ServerLevel level, OpenPower o) {
        npc = level.getEntitiesOfClass(NpcEntity.class, new AABB(o.at, o.at).inflate(FAR), n -> n.npcId().filter(id::equals).isPresent() && free(n)).stream()
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(o.at)))
                .orElse(null);
        if (npc == null) return;
        MceServices.get().progress().world().leaves(npc);
        goes = npc.companion();
        npc.setCompanion(true);
        npc.helps = true;
        handle = -1;
    }

    private static boolean free(NpcEntity n) {
        return !n.isRemoved() && n.isAlive() && !n.sceneActor() && !n.fighting() && n.talkingTo == null && !n.told() && !n.motion().leading() && n.pair().isEmpty();
    }

    private int near(OpenPower o) {
        int best = -1;
        for (int i = 0; i < o.places.size(); i++) {
            if (o.holds.containsValue(i)) continue;
            if (best < 0 || npc.position().distanceToSqr(o.places.get(i)) < npc.position().distanceToSqr(o.places.get(best))) best = i;
        }
        return best;
    }

    private void plays(boolean on) {
        if (on == pushes) return;
        pushes = on;
        if (on) npc.playAnimation(POSE, true, 1);
        else npc.stopAnimation();
    }

    /** They are free again. */
    void end() {
        if (npc == null) return;
        plays(false);
        npc.getNavigation().stop();
        npc.helps = false;
        if (!goes) npc.setCompanion(false);
        npc = null;
        handle = -1;
    }
}
