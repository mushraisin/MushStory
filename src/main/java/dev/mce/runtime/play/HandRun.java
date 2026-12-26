package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.data.model.Together;
import dev.mce.runtime.npc.Guests;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A character stands before the player with a hand held out (D117). */
abstract class HandRun<A extends Own> extends BodyRun<A> {
    /** So near they come by themselves, and so far something can be handed over. */
    private static final double COMES = 2.6, REACH = 4.5;

    private ItemStack before = ItemStack.EMPTY;
    private String plays = "";
    protected String phase = "waits";
    /** Since the phase began. */
    protected int age;

    private int waited;
    protected List<Action> outcome = List.of();

    HandRun(A what) {
        super(what);
    }

    protected boolean find(ServerPlayer p, ResourceLocation who) {
        return find(p, who, () -> Guests.place(p, 2.4));
    }

    @Override
    protected void came(ServerPlayer p) {
        before = npc.getMainHandItem().copy();
        told = null;
    }

    /** Nobody else turns them away while something goes from hand to hand. */
    @Override
    protected double claim(ServerPlayer p) {
        return npc == null || phase.equals("waits") || phase.equals("shown") ? super.claim(p) : -1;
    }

    protected void phase(String to) {
        phase = to;
        age = 0;
        told = null;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("phase", phase);
        o.addProperty("entity", npc == null ? -1 : npc.getId());
        return true;
    }

    /** @return whether they have waited longer than that */
    protected boolean tired(double seconds) {
        return seconds > 0 && ++waited > seconds * 20;
    }

    /** They come near and look at the player; false while something else goes on. */
    protected boolean stands(ServerPlayer p) {
        if (p.level() != npc.level()
                || busy(p)
                || npc.talkingTo != null
                || npc.pair().isPresent()) {
            plays("");
            return false;
        }
        double far = npc.distanceTo(p);
        npc.getLookControl().setLookAt(p, 30, 30);
        if (far > COMES + 0.8 && far < 32) {
            plays("");
            if (npc.tickCount % 10 == 0) npc.getNavigation().moveTo(p, 1);
            return false;
        }
        if (far < COMES) npc.getNavigation().stop();
        if (!npc.getNavigation().isDone()) return false;
        Vec3 way = p.position().subtract(npc.position());
        float turn = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        npc.setYRot(turn);
        npc.setYBodyRot(turn);
        return true;
    }

    protected boolean near(ServerPlayer p) {
        return npc != null && p.level() == npc.level() && npc.distanceTo(p) < REACH;
    }

    protected void plays(String anim) {
        if (plays.equals(anim)) return;
        plays = anim;
        if (anim.isEmpty()) npc.stopAnimation();
        else
            npc.playAnimation(
                    ResourceLocation.fromNamespaceAndPath("mce", anim),
                    anim.equals("offer_hand") || anim.equals("look_hands"),
                    1);
    }

    protected void holds(ItemStack s) {
        npc.setItemSlot(EquipmentSlot.MAINHAND, s);
    }

    protected void free() {
        holds(before.copy());
    }

    /** Both bodies move together; what is in the bag is changed by this run itself. */
    protected boolean hands(ServerPlayer p, Together how, ItemStack what) {
        plays("");
        free();
        return MceServices.get()
                .npcs()
                .pairs()
                .start(
                        p,
                        new Action.Pair(
                                npc.npcId(),
                                how,
                                Optional.of(BuiltInRegistries.ITEM.getKey(what.getItem())),
                                0,
                                false));
    }

    @Override
    protected List<Action> over() {
        return outcome;
    }

    @Override
    protected void end(ServerPlayer p) {
        if (npc != null && alone) free();
        release();
    }

    @Override
    protected void gone() {
        if (npc != null && alone) free();
        release();
        phase = "waits";
        age = 0;
        plays = "";
    }
}
