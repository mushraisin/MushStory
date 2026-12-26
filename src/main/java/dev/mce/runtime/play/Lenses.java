package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Lens;
import dev.mce.runtime.npc.NpcEntity;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Things one looks through (D115). */
public final class Lenses {
    private Lenses() {}

    /** One of the mod; what is left in it goes with it. */
    static final class Device extends Handlights.Charged {
        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player who, InteractionHand hand) {
            return InteractionResultHolder.pass(who.getItemInHand(hand)); // the client raises it
        }
    }

    /** Right click with one: the thing itself does nothing else. */
    static boolean onUse(ServerPlayer p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        return !s.isEmpty() && !own(s) && run(p.getUUID(), s) != null;
    }

    static boolean own(ItemStack s) {
        return s.getItem() instanceof Device;
    }

    private static OwnRun<?> run(UUID who, ItemStack s) {
        return MceServices.get().progress().own("lens").of(who, Handlights.id(s).toString());
    }

    /** Those of the mod need no story. */
    public static void tick(ServerPlayer p) {
        for (ItemStack s : p.getHandSlots())
            if (own(s) && run(p.getUUID(), s) == null)
                MceServices.get().progress().own(p, Lens.usual(Handlights.id(s)), Handlights.ANYWHERE);
    }

    /** The one that is before the eyes. */
    private static LensRun up(UUID who) {
        LensRun[] found = {null};
        MceServices.get().progress().own("lens").each(who, r -> {
            if (r instanceof LensRun l && l.works()) found[0] = l;
        });
        return found[0];
    }

    /** For conditions: the player looks through something. */
    public static boolean looks(UUID who) {
        return up(who) != null;
    }

    /** This character is not there for the player now. */
    public static boolean hides(ServerPlayer p, NpcEntity npc) {
        if (npc.npcId().isEmpty() || npc.sceneActor()) return false;
        boolean[] hidden = {false};
        MceServices.get().progress().own("lens").each(p.getUUID(), r -> {
            if (r instanceof LensRun l && !l.works())
                hidden[0] |= l.hides(npc.npcId().get());
        });
        return hidden[0];
    }

    /** The player sees that place with it although it is dark. */
    static boolean shows(ServerPlayer p, Vec3 at) {
        LensRun l = up(p.getUUID());
        return l != null && l.dark() && at.distanceTo(p.getEyePosition()) < l.reach();
    }

    /** As light as the dark is to somebody who looks through it. */
    static int light(ServerPlayer p) {
        LensRun l = up(p.getUUID());
        return l != null && l.dark() ? 5 : 0;
    }
}
