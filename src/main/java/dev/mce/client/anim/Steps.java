package dev.mce.client.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * How the legs go (D144). Where they are in their pair of steps comes from the ground covered and from how far the
 * animation says two steps reach, so the feet stay where they stand whatever the pace and the way of going.
 */
final class Steps {
    /** Blocks per tick: a walk becomes a brisk one between these two, and a brisk one a run between the others. */
    private static final double WALK = 0.125, BRISK = 0.185, FAST = 0.225, RUN = 0.27;
    /** Slower than this the steps get shorter. */
    private static final double WHOLE = 0.07;
    /** Ticks a character needs at most to turn into its way. */
    private static final int TURNS = 16;

    /** Something that goes over into what it should be instead of jumping there. */
    static final class Eased {
        float now, was;

        void to(float want, float part) {
            was = now;
            now += (want - now) * part;
            if (Math.abs(now) < 1e-3f && want == 0) now = 0;
        }

        float at(float partial) {
            return Mth.lerp(partial, was, now);
        }
    }

    /** A walk, the brisk one it goes over into, and the run after that; they may be the same. */
    record Ways(AnimDef walk, AnimDef brisk, AnimDef run) {
        /** 0 a walk, 1 a brisk one, 2 a run, and whatever is between them. */
        static float gear(double pace) {
            double p = Math.abs(pace);
            return (float) (Math.clamp((p - WALK) / (BRISK - WALK), 0, 1) + Math.clamp((p - FAST) / (RUN - FAST), 0, 1));
        }

        double stride(float gear) {
            return gear < 1
                    ? Mth.lerp(gear, walk.stride(), brisk.stride())
                    : Mth.lerp(Math.min(1, gear - 1), brisk.stride(), run.stride());
        }

        double cycles(double blocks, double pace, float gear) {
            return blocks / stride(gear) / Math.max(0.4, much(pace));
        }

        static float much(double pace) {
            return (float) Math.min(1, Math.abs(pace) / WHOLE);
        }

        void pose(BodyPose out, double phase, double pace, float gear, float weight) {
            float much = much(pace) * weight;
            if (much <= 0) return;
            double part = phase - Math.floor(phase);
            float quick = Math.min(1, gear), runs = Math.clamp(gear - 1, 0, 1);
            if (quick < 1 && brisk != walk || brisk == walk && runs < 1) out.add(walk, part * walk.length(), much);
            if (quick > 0 && runs < 1 && brisk != walk) out.add(brisk, part * brisk.length(), much * quick);
            if (runs > 0) out.add(run, part * run.length(), much * runs);
        }

        /** What comes over it later must not hold the legs; without steps of its own ({@code mce:none}) somebody rides. */
        void goes(BodyPose out, double pace) {
            if (!walk.keys().isEmpty()) out.going(much(pace));
        }

        /** Somebody who turns on the spot lifts the feet. */
        void turns(BodyPose out, double phase, float weight) {
            if (weight > 0.01f) out.add(walk, (phase - Math.floor(phase)) * walk.length(), weight);
        }
    }

    /** The legs of somebody in the world. */
    static final class Legs {
        private double phase, was;
        private int behind;
        final Eased pace = new Eased(), gear = new Eased(), pivot = new Eased();
        /** How the pace changes, and how fast it turns. */
        final Eased push = new Eased(), turn = new Eased();

        /** After every tick of the body. {@code runs}: whether it does, or null to judge by the pace. */
        void tick(LivingEntity who, Ways ways, Boolean runs) {
            var went = dev.mce.client.scene.Decks.went(who);
            double x = went.x, z = went.z;
            double d = Math.hypot(x, z);
            if (d > 1.5) d = 0; // it was put somewhere else
            double face = Math.toRadians(who.yBodyRot);
            behind = z * Math.cos(face) - x * Math.sin(face) < -0.3 * d ? behind + 1 : 0;
            // a character that turns round while it walks is not walking backwards yet
            if (behind > (runs == null ? TURNS : 0)) d = -d;
            float before = pace.now;
            pace.to((float) d, 0.4f);
            push.to(Math.clamp((pace.now - before) * 20, -1, 1), 0.35f);
            float turned = Mth.wrapDegrees(who.yBodyRot - who.yBodyRotO);
            turn.to(turned * Math.min(1, Math.abs(pace.now) * 5), 0.25f);
            gear.to(runs == null ? Ways.gear(pace.now) : runs ? 2 : Math.min(1, Ways.gear(pace.now)), 0.3f);
            boolean spot = Math.abs(pace.now) < 0.02f && who.onGround();
            pivot.to(spot ? Math.min(1, Math.max(0, Math.abs(turned) - 1) / 7) : 0, spot && Math.abs(turned) > 1 ? 0.5f : 0.22f);
            was = phase;
            phase += ways.cycles(d, pace.now, gear.now);
            if (spot && pivot.now > 0) phase += Math.max(0.03, Math.min(0.09, Math.abs(turned) / 110));
        }

        double phase(float partial) {
            return Mth.lerp(partial, was, phase);
        }

        /** Whether the right foot is the one that stands: it does so in the first half of a pair of steps. */
        boolean right() {
            double part = phase - Math.floor(phase);
            return part < 0.45 || part > 0.95;
        }

        /** In the air they do not go on, they come to the step the jump ends with; never backwards. */
        void comes(double part) {
            double left = part - was;
            phase = was + (left - Math.floor(left + 0.02)) * 0.3;
        }

        void pose(BodyPose out, Ways ways, float partial) {
            ways.turns(out, phase(partial), pivot.at(partial) * 0.5f);
            ways.pose(out, phase(partial), pace.at(partial), gear.at(partial), 1);
            sway(out, partial, 1);
            ways.goes(out, pace.at(partial));
        }

        /** The body goes into a start, against a stop and into a turn. */
        void sway(BodyPose out, float partial, float weight) {
            float w = weight * Math.min(1, Math.abs(pace.at(partial)) / 0.1f);
            out.tip(push.at(partial) * 7 * weight, Math.clamp(-turn.at(partial) * 0.5f, -8, 8) * w);
        }
    }

    private final Function<ResourceLocation, AnimDef> defs;
    /** Where the legs of an actor are at every tick of a scene, worked out as far as it was asked for. */
    private final Map<SceneTimeline, Map<String, double[]>> scenes = new WeakHashMap<>();

    Steps(Function<ResourceLocation, AnimDef> defs) {
        this.defs = defs;
    }

    void forget() {
        scenes.clear();
    }

    Ways ways(Optional<ResourceLocation> walk, Optional<ResourceLocation> run) {
        AnimDef w = defs.apply(walk.orElse(ClientAnims.WALK));
        return new Ways(
                w,
                walk.isPresent() ? w : defs.apply(ClientAnims.BRISK),
                run.map(defs).orElseGet(() -> walk.isPresent() ? w : defs.apply(ClientAnims.RUN)));
    }

    /** An actor on its way. */
    void scene(BodyPose out, SceneTimeline scene, String id, double time) {
        scene.walk(id, time).ifPresent(w -> {
            if (Math.abs(w.speed()) < 0.004) return;
            Ways ways = ways(w.gait(), Optional.empty());
            ways.pose(out, phase(scene, id, time), w.speed(), Ways.gear(w.speed()), 1);
            ways.goes(out, w.speed());
        });
    }

    /** How many pairs of steps an actor has made since the scene began. The same whichever way one comes to it. */
    double phase(SceneTimeline scene, String id, double time) {
        int need = (int) Math.max(0, Math.ceil(time)) + 1;
        Map<String, double[]> of = scenes.computeIfAbsent(scene, s -> new HashMap<>());
        double[] all = of.get(id);
        if (all == null || all.length <= need) {
            int from = all == null ? 1 : all.length;
            double[] more = new double[Math.max(need + 1, Math.min(from * 2, need + 1200))];
            if (all != null) System.arraycopy(all, 0, more, 0, all.length);
            for (int t = from; t < more.length; t++) {
                var a = scene.walk(id, t - 1);
                var b = scene.walk(id, t);
                more[t] = more[t - 1];
                if (a.isEmpty() || b.isEmpty()) continue;
                double speed = b.get().speed() == 0 ? a.get().speed() : b.get().speed();
                Ways ways = ways(b.get().gait(), Optional.empty());
                double c = ways.cycles(b.get().distance() - a.get().distance(), speed, Ways.gear(speed));
                more[t] += speed < 0 ? -c : c;
            }
            of.put(id, all = more);
        }
        int i = (int) Math.floor(Math.max(0, time));
        return Mth.lerp(Math.max(0, time) - i, all[i], all[i + 1]);
    }
}
