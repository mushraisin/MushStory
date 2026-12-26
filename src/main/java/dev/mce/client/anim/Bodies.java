package dev.mce.client.anim;

import dev.mce.client.GuiseEvent;
import dev.mce.client.NpcLookEvent;
import dev.mce.data.model.Figure;
import dev.mce.runtime.anim.Build;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;

/** The form of somebody's body (D217) and how tall it is (D218). A player has those of the character they play. */
public final class Bodies {
    private Bodies() {}

    private static NpcLookEvent.Look look(LivingEntity who) {
        if (who instanceof NpcEntity npc)
            return npc.npcId()
                    .map(id -> NeoForge.EVENT_BUS.post(new NpcLookEvent(id.toString())).look())
                    .orElse(null);
        if (!(who instanceof AbstractClientPlayer p) || p instanceof Mannequin m && m.themselves()) return null;
        return NeoForge.EVENT_BUS.post(new GuiseEvent(p.getUUID())).look();
    }

    static Figure figure(AbstractClientPlayer p) {
        if (p instanceof Mannequin m && m.figure() != null) return m.figure();
        NpcLookEvent.Look look = look(p);
        return look == null ? Figure.USUAL : look.figure();
    }

    /** How much taller than a player they are. */
    public static float grown(LivingEntity who) {
        if (who instanceof Mannequin m && m.figure() != null) return m.grown();
        NpcLookEvent.Look look = look(who);
        return look == null ? 1 : look.grown();
    }

    static Build build(LivingEntity who) {
        return Build.of(grown(who));
    }
}
