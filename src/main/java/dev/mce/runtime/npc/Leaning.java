package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Errand.How;
import dev.mce.data.model.NpcDef;
import dev.mce.runtime.anim.Touch;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * Somebody who shows a movement that leans on a block goes to that block first (D164), whether it is told to or stands like
 * this by itself. It ends when something else is wanted.
 */
public final class Leaning implements Directed {
    /** Who stands so by itself does not go far for a wall. */
    private static final double OWN = 1.3;

    private final NpcEntity npc;
    private final ResourceLocation anim;
    private Deed deed;

    private Leaning(NpcEntity npc, ResourceLocation anim, Deed deed) {
        this.npc = npc;
        this.anim = anim;
        this.deed = deed;
    }

    /** What a movement touches, if it does. */
    public static Optional<Touch> rest(ResourceLocation anim) {
        AnimDef def = MceServices.get().stories().current().animations().get(anim);
        return def == null ? Optional.empty() : Touch.of(def);
    }

    /** The deed of it, or null when it is no such movement or no block is near. */
    public static Deed deed(NpcEntity npc, ResourceLocation anim) {
        if (rest(anim).isEmpty()) return null;
        Deed d = new Deed(npc, null, How.LEAN, Optional.empty(), Optional.of(anim), null, -1, 0.8, "");
        return d.leans() ? d : null;
    }

    /** Plays a movement, at a block if it leans on one and there is one near. */
    public static void show(NpcEntity npc, ResourceLocation anim, boolean loop) {
        if (!begin(npc, anim)) npc.playAnimation(anim, loop, 1);
    }

    /** @return false when it is to be played where it stands */
    private static boolean begin(NpcEntity npc, ResourceLocation anim) {
        if (npc.directed instanceof Leaning l) {
            if (l.anim.equals(anim)) return true;
            l.stop();
        }
        if (npc.directed != null || npc.sceneActor()) return false;
        Deed d = deed(npc, anim);
        if (d == null) return false;
        npc.directed = new Leaning(npc, anim, d);
        return true;
    }

    /** Its usual stand leans on something: it does so at home, whenever it has nothing else to do. */
    static void usual(NpcEntity npc, NpcDef def) {
        ResourceLocation idle = def.manner().idle().orElse(null);
        if (idle == null || npc.directed != null || npc.storyAnim() != null) return;
        if (!npc.getNavigation().isDone() || npc.position().distanceTo(npc.home()) > OWN || rest(idle).isEmpty()) return;
        var spot = Leans.near(npc.level(), npc.position(), npc.yBodyRot, rest(idle).get(), OWN);
        if (spot.isEmpty()) return;
        Deed d = deed(npc, idle);
        if (d != null) npc.directed = new Leaning(npc, idle, d);
    }

    /** Somebody else goes on with it: it keeps leaning while it talks. */
    public Deed handOver() {
        Deed d = deed;
        deed = null;
        npc.directed = null;
        return d;
    }

    public void stop() {
        if (deed != null) deed.stop();
        deed = null;
        npc.freeBody();
        if (npc.directed == this) npc.directed = null;
    }

    @Override
    public boolean tick() {
        if (deed == null || npc.directed != this) return false;
        StoryAnim now = npc.storyAnim();
        boolean other = now != null && now.loop() && !now.name().equals(anim.toString()) && deed.arrived();
        boolean wanted = npc.companion() || npc.motion().leading() || npc.pair().isPresent() || npc.sceneActor();
        if (other || wanted || deed.tick()) {
            if (deed != null) deed.stop();
            deed = null;
            return false;
        }
        return true;
    }

    @Override
    public boolean holds() {
        return deed != null;
    }

    @Override
    public void look() {
        if (deed == null || !deed.arrived()) return;
        npc.turnBody(npc.yBodyRot);
        npc.motion().lookAround(npc.def().orElse(null));
    }

    @Override
    public void saved(CompoundTag tag) {
        if (npc.def().flatMap(NpcDef::flies).isEmpty()) tag.remove("NoGravity");
    }
}
