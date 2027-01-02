package dev.mce.client.anim;

import dev.mce.client.anim.Steps.Eased;
import dev.mce.client.anim.Steps.Legs;
import dev.mce.client.anim.Steps.Ways;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Part;
import dev.mce.data.model.Manner;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Manners;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * How a player moves when nobody asks for anything (D144): stands and breathes, goes, runs, creeps, jumps, climbs.
 * Seen from outside only, and where the game needs the arms, for a bow, a shield, a blow, they stay as the game has them.
 */
final class Usual {
    private static final ResourceLocation BREATHE = id("breathe"), WALK = id("walk"), BRISK = id("walk_brisk");
    private static final ResourceLocation RUN = id("run"), SNEAK = id("sneak"), CROUCH = id("sneak_stand");
    private static final ResourceLocation AIR = id("air"), LAND = id("land"), CLIMB = id("climb"), WATER = id("tread_water");
    private static final ResourceLocation RIGHT = id("leap_right"), LEFT = id("leap_left");
    /** Blocks per tick: from the first of them on a jump becomes a leap, at the second it is one. */
    private static final double SLOW = 0.1, FAST = 0.25;

    private static final class State {
        final Legs legs = new Legs(), creep = new Legs();
        final Eased on = new Eased(), arms = new Eased(), sneak = new Eased(), air = new Eased();
        final Eased climb = new Eased(), water = new Eased(), rise = new Eased(), hit = new Eased();
        /** How much the jump is a leap, and with which leg ahead: 0 the right one, 1 the left one. */
        final Eased leap = new Eased(), side = new Eased();
        boolean left;
        final Living living = new Living();
        double climbed, climbedWas;
        int flies, landed = 100;
        long seen;
    }

    private final Map<Integer, State> all = new HashMap<>();
    private final Function<ResourceLocation, AnimDef> defs;
    private final BiFunction<ResourceLocation, Part, AnimDef> cut;

    Usual(Function<ResourceLocation, AnimDef> defs, BiFunction<ResourceLocation, Part, AnimDef> cut) {
        this.defs = defs;
        this.cut = cut;
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", name);
    }

    void forget() {
        all.clear();
    }

    /** After every tick. {@code told}: the story says how this one goes. */
    void tick(Player p, long now, boolean told) {
        Manner m = p.getData(Manners.OF);
        State s = all.computeIfAbsent(p.getId(), k -> new State());
        s.seen = now;
        if (now % 100 == 0) all.values().removeIf(x -> now - x.seen > 100);
        boolean up = !p.onGround() && !p.isInWater();
        boolean climbs = up && p.onClimbable();
        s.on.to(!m.on() || told || !fits(p) ? 0 : 1, 0.25f);
        s.arms.to(busy(p) ? 0 : 1, busy(p) ? 0.7f : 0.2f);
        s.sneak.to(p.isCrouching() ? 1 : 0, 0.35f);
        s.climb.to(climbs ? 1 : 0, 0.35f);
        s.water.to(p.isInWater() && !p.onGround() ? 1 : 0, 0.2f);
        double rises = p.getY() - p.yo;
        // a step down is no jump
        boolean flies = up && !climbs && (s.flies > 3 || rises > 0.15);
        if (s.air.now > 0.5f && p.onGround() && s.landed > 20) {
            s.landed = 0;
            // whoever runs on does not sink to the knees
            s.hit.now = s.hit.was = (float) Math.clamp((-s.rise.now - 0.25) / 0.6, 0, 1) * (1 - leaps(p, m));
        } else s.landed++;
        s.flies = up && !climbs ? s.flies + 1 : 0;
        if (flies && s.air.now < 0.5f) s.left = s.legs.right(); // off the leg that stands
        s.air.to(flies ? 1 : 0, flies ? 0.45f : 0.6f);
        if (up) s.rise.to((float) rises, s.flies < 2 ? 1 : 0.5f);
        s.climbedWas = s.climbed;
        if (climbs) s.climbed += rises / defs.apply(m.climb().orElse(CLIMB)).stride();
        s.legs.tick(p, ways(m), p.isSprinting());
        float leaps = leaps(p, m);
        // while in the air it stays what it was, or a jump against a wall would change in the middle
        if (!flies || leaps > s.leap.now || s.flies < 3) s.leap.to(leaps, 0.5f);
        else s.leap.to(s.leap.now, 1);
        s.side.to(s.left ? 1 : 0, 0.4f);
        if (flies && s.leap.now > 0.3f) s.legs.comes(s.left ? 0.5 : 0);
        AnimDef creep = defs.apply(m.sneak().orElse(SNEAK));
        s.creep.tick(p, new Ways(creep, creep, creep), false);
        boolean stands = m.idle().isEmpty() && m.lively() && s.arms.now > 0.9f && s.legs.pace.now == 0;
        s.living.tick(p.getId(), now, stands && !up && !p.isCrouching() && s.on.now > 0.9f, false, defs);
    }

    private Ways ways(Manner m) {
        return ways(m, defs);
    }

    /** Not for whoever has a way of their own in the air or on the ground. */
    private static float leaps(Player p, Manner m) {
        if (m.air().isPresent() || m.walk().isPresent() || m.run().isPresent()) return 0;
        var went = dev.mce.client.scene.Decks.went(p);
        double x = went.x, z = went.z, face = Math.toRadians(p.yBodyRot);
        double ahead = z * Math.cos(face) - x * Math.sin(face);
        return (float) Math.clamp((ahead - SLOW) / (FAST - SLOW), 0, 1);
    }

    /** Not where the game turns or folds the whole body itself. */
    private static boolean fits(Player p) {
        return !p.isPassenger()
                && !p.isSleeping()
                && !p.isFallFlying()
                && !p.isAutoSpinAttack()
                && !p.isVisuallySwimming()
                && !p.isSpectator()
                && p.isAlive();
    }

    private static boolean busy(Player p) {
        var hand = p.getMainHandItem();
        return p.isUsingItem()
                || p.swinging
                || hand.is(net.minecraft.world.item.Items.CROSSBOW)
                        && net.minecraft.world.item.CrossbowItem.isCharged(hand);
    }

    /** Not in the own eyes of the player: the hands there are those of the game. */
    void pose(BodyPose out, Player p, float partial, double now) {
        Minecraft mc = Minecraft.getInstance();
        State s = all.get(p.getId());
        if (s == null || p == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) return;
        float on = s.on.at(partial);
        if (on <= 0.01f) return;
        Manner m = p.getData(Manners.OF);
        float arms = s.arms.at(partial), pace = s.legs.pace.at(partial), run = s.legs.gear.at(partial);
        double phase = s.legs.phase(partial);
        float goes = Steps.Ways.much(pace), low = s.sneak.at(partial), up = s.air.at(partial);
        for (Part half : new Part[] {Part.LOWER, Part.UPPER}) {
            float w = half == Part.UPPER ? on * arms : on;
            if (w <= 0.01f) continue;
            // what is as the game has it must not have the hands of somebody who stands
            boolean plain = none(m.walk()) && goes > 0;
            play(out, m.idle().orElse(BREATHE), half, now, plain ? w * (1 - goes) : w);
            if (half == Part.LOWER) s.living.pose(out, now);
            Ways goesSo = ways(m, id -> cut.apply(id, half));
            if (!plain) goesSo.turns(out, phase, s.legs.pivot.at(partial) * 0.5f * w);
            goesSo.pose(out, phase, pace, run, w);
            if (low > 0.01f) {
                if (m.sneak().isEmpty()) play(out, CROUCH, half, now, w * low);
                else at(out, m.sneak().get(), half, 0, w * low);
                AnimDef creep = cut.apply(m.sneak().orElse(SNEAK), half);
                new Ways(creep, creep, creep).pose(out, s.creep.phase(partial), pace, 0, w * low);
            }
            if (s.landed < 12) at(out, LAND, half, s.landed + partial, w * s.hit.now);
            if (up > 0.01f) {
                AnimDef air = cut.apply(m.air().orElse(AIR), half);
                double part = Math.clamp(0.5 - s.rise.at(partial) * 1.1, 0, 1);
                out.add(air, part * air.length(), w * up);
                float leap = s.leap.at(partial), side = s.side.at(partial);
                if (leap > 0.01f) {
                    float all = w * up * leap, second = all * side;
                    // one after the other: together they weigh as much as one, in the shares of the two legs
                    out.add(cut.apply(RIGHT, half), part * 20, (all - second) / (1 - second + 1e-4f));
                    out.add(cut.apply(LEFT, half), part * 20, second);
                }
            }
            float climb = s.climb.at(partial);
            if (climb > 0.01f) {
                AnimDef way = cut.apply(m.climb().orElse(CLIMB), half);
                double c = net.minecraft.util.Mth.lerp(partial, s.climbedWas, s.climbed);
                out.add(way, (c - Math.floor(c)) * way.length(), w * climb);
            }
            float water = s.water.at(partial);
            if (water > 0.01f) play(out, m.water().orElse(WATER), half, now, w * water);
        }
        s.legs.sway(out, partial, on * (1 - up));
        if (!none(m.sneak())) out.upright(low * on);
        if (!none(m.walk())) out.going(goes * on * (1 - up));
    }

    private static Ways ways(Manner m, Function<ResourceLocation, AnimDef> defs) {
        return new Ways(
                defs.apply(m.walk().orElse(WALK)),
                defs.apply(m.walk().orElse(BRISK)),
                defs.apply(m.run().or(m::walk).orElse(RUN)));
    }

    private void play(BodyPose out, ResourceLocation id, Part half, double now, float weight) {
        AnimDef d = cut.apply(id, half);
        at(out, id, half, d.at(now + d.into(), true), weight);
    }

    private void at(BodyPose out, ResourceLocation id, Part half, double time, float weight) {
        if (weight > 0.01f) out.add(cut.apply(id, half), time, weight);
    }

    private static boolean none(Optional<ResourceLocation> id) {
        return id.isPresent() && id.get().getPath().equals("none");
    }
}
