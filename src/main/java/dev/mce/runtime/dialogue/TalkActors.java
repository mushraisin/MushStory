package dev.mce.runtime.dialogue;

import dev.mce.data.model.DialogueNode;
import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Characters one talk has brought, by the names it gave them, until it takes them away again. */
final class TalkActors {
    private final Map<String, NpcEntity> all = new HashMap<>();

    /** At an offset from the player, facing them; one of the same name goes away first. */
    void bring(ServerPlayer p, DialogueNode.Spawn s) {
        Vec3 pos = p.position().add(s.pos().x(), s.pos().y(), s.pos().z());
        double dx = p.getX() - pos.x, dz = p.getZ() - pos.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        take(s.actor());
        all.put(s.actor(), MceServices.get().npcs().spawn(p.serverLevel(), s.npc(), pos, yaw));
    }

    void take(String name) {
        NpcEntity npc = all.remove(name);
        if (npc != null && !npc.isRemoved()) npc.discard();
    }

    /** Null when this talk has not brought anybody of that name. */
    NpcEntity get(String name) {
        return all.get(name);
    }
}
