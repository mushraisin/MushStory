package dev.mce.client.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.anim.PlayList;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Somebody who only stands does not stand like a post (D164): the weight goes over to the other leg, the eyes wander, now and
 * then there is a small movement. What comes next depends on who it is and on the time, so two beside each other never do the
 * same and it does not come round again after a few seconds.
 */
final class Living {
    private static final ResourceLocation[] STANDS = {id("idle_easy"), id("idle_shift"), id("idle_wrist")};
    private static final ResourceLocation[] SMALL = {id("roll_shoulders"), id("adjust_clothes"), id("scratch_head")};
    private static final int SETTLES = 50, SHORTEST = 200, LONGEST = 420;
    /** One of so many times it is a small movement. */
    private static final int RARE = 4;

    private final PlayList plays = new PlayList();
    private int still, left, count;
    private boolean on;
    /** It has put its work aside. */
    final Steps.Eased aside = new Steps.Eased();

    /** What somebody does at work, which rests while they are spoken to (D281); any other way to stand goes on. */
    static boolean work(ResourceLocation idle) {
        return idle.getPath().startsWith("work_");
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", name);
    }

    /**
     * After every tick.
     *
     * @param stands does nothing at all
     * @param quiet no small movements now: it talks, or the author does not want them
     */
    void tick(int who, long now, boolean stands, boolean quiet, Function<ResourceLocation, AnimDef> defs) {
        if (!stands) {
            if (on) plays.start(new Play(PlayList.NOTHING, now));
            on = false;
            still = 0;
            return;
        }
        // they do not all begin at the same moment
        if (++still < SETTLES + Math.floorMod(who * 37, 60) || --left > 0 && on) return;
        int dice = Mth.murmurHash3Mixer(who * 7919 + count++ * 104729 + (int) (now / 1200));
        boolean small = on && !quiet && Math.floorMod(dice >> 5, RARE) == 0;
        ResourceLocation[] from = small ? SMALL : STANDS;
        AnimDef def = defs.apply(from[Math.floorMod(dice >> 9, from.length)]);
        left = small ? def.length() : SHORTEST + Math.floorMod(dice >> 13, LONGEST - SHORTEST);
        double speed = 0.9 + Math.floorMod(dice >> 3, 20) / 100.0;
        // somewhere in it, so that the same one does not always begin the same way
        double at = small ? 0 : Math.floorMod(dice >> 17, Math.max(1, def.length()));
        plays.start(new Play(def, now, !small, small ? 1 : speed, at));
        on = true;
    }

    void pose(BodyPose out, double now) {
        if (!plays.over(now)) plays.pose(out, now);
    }
}
