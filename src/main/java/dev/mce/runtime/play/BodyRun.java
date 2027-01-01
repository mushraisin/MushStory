package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Own;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** A run that moves a character of the story. The same character may be after several players (D116). */
abstract class BodyRun<A extends Own> extends OwnRun<A> {
    protected NpcEntity npc;
    /** Where somebody who came only for this has been last. */
    protected Vec3 begins;

    private int sought;

    BodyRun(A what) {
        super(what);
    }

    /** @return whether they are there */
    protected boolean find(ServerPlayer p, ResourceLocation who, Supplier<Vec3> place) {
        if (npc != null && npc.isRemoved()) npc = null;
        if (npc != null) return true;
        if (sought++ % 10 != 0) return false;
        npc = MceServices.get().npcs().find(p, who, 64).orElse(null);
        if (npc == null && !Guests.may(p)) return false;
        if (npc == null) npc = Guests.at(p.serverLevel(), who, begins != null ? begins : place.get(), p.getYRot());
        MceServices.get().progress().world().leaves(npc);
        npc.setCompanion(true);
        npc.stopAnimation();
        came(p);
        return true;
    }

    protected void came(ServerPlayer p) {}

    /** They are free again, or go away if they came only for this; not while somebody else has them. */
    protected void release() {
        if (npc != null && !npc.isRemoved()) {
            begins = npc.position();
            if (alone) {
                npc.setCompanion(false);
                npc.getNavigation().stop();
                npc.stopAnimation();
                Guests.leave(npc);
            }
        }
        npc = null;
    }

    @Override
    protected Object shared() {
        return npc;
    }

    /** Far away for those who are not there or cannot be got. */
    @Override
    protected double claim(ServerPlayer p) {
        boolean there = npc != null && p.level() == npc.level() && !p.isSpectator() && !p.isDeadOrDying();
        return there ? npc.distanceTo(p) : 1e6;
    }
}
