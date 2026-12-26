package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Hunted;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

/** What the parts of hiding and looking for (D110) ask each other. */
public final class Hunts {
    /** A wardrobe can be used in a world without a story too. */
    private static final String ANYWHERE = "mce:hide";

    /** How far a thing that falls is heard. */
    static final double THROWN = 12;

    private Hunts() {}

    static HideRun hiding(UUID who) {
        return MceServices.get().progress().own("hide").of(who, "") instanceof HideRun r ? r : null;
    }

    /** Whether nobody can see the player where they are. */
    public static boolean hidden(UUID who) {
        HideRun r = hiding(who);
        return r != null && r.hidden();
    }

    static void each(UUID who, Consumer<HuntRun> does) {
        MceServices.get().progress().own("hunt").each(who, r -> does.accept((HuntRun) r));
    }

    static boolean hunted(UUID who) {
        boolean[] any = {false};
        each(who, r -> any[0] = true);
        return any[0];
    }

    /** For conditions: "hidden" is 0 or 1; "hunted" is 0 nobody, 1 somebody looks for them, 2 somebody sees them. */
    public static int level(String of, UUID who) {
        if (of.equals("hidden")) return hidden(who) ? 1 : 0;
        int[] most = {0};
        each(who, r -> most[0] = Math.max(most[0], r.level()));
        return most[0];
    }

    /** The player may hide from now on, unless the story has said no. */
    static HideRun ready(ServerPlayer p) {
        HideRun r = hiding(p.getUUID());
        if (r != null) return r;
        MceServices.get().progress().own(p, Hunted.Hide.USUAL, ANYWHERE);
        return hiding(p.getUUID());
    }

    /** @return whether they go in */
    public static boolean hide(ServerPlayer p, BlockPos pos) {
        return ready(p).enter(p, pos);
    }

    /** Beds and blocks of the author; they do something else by themselves, so the player ducks. */
    static boolean onUse(ServerPlayer p, BlockPos pos) {
        if (!p.isShiftKeyDown() || p.level().getBlockState(pos).getBlock() instanceof Wardrobe) return false;
        HideRun r = hiding(p.getUUID());
        if (r == null && !hunted(p.getUUID())) return false;
        r = ready(p);
        Direction to = Direction.fromYRot(p.getYRot() + 180);
        return HidePlace.at(p.level(), pos, r.what, to) != null && r.enter(p, pos);
    }

    /** Whoever looks for somebody and is near enough goes there. */
    static void noise(ServerLevel level, Vec3 at, double loud) {
        for (ServerPlayer p : level.players()) each(p.getUUID(), r -> r.hears(level, at, loud));
    }

    static void onThrown(ServerPlayer p, ItemEntity what) {
        each(p.getUUID(), r -> r.thrown(what));
    }
}
