package dev.mce.data.model;

import dev.mce.data.expr.Expr;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * One key on a timeline track (DATA_FORMAT §7.2). {@link #oneShot()} drives seeking: state keys
 * are replayed up to the target tick, one-shot keys fire only when the clock crosses them.
 */
public sealed interface TrackKey {
    int t();

    default boolean oneShot() {
        return false;
    }

    record Camera(int t, CameraShot shot) implements TrackKey {}

    /**
     * @param smooth goes through the keys without stopping at each
     * @param gait the animation of one walking cycle, instead of the usual walk
     * @param with the place is counted from this character: forward, up, right
     */
    record Actor(
            int t,
            V3 pos,
            Optional<V3> rot,
            Easing ease,
            Optional<Target> lookAt,
            boolean smooth,
            Optional<ResourceLocation> gait,
            Optional<String> with)
            implements TrackKey {}

    /**
     * A thing at a moment (D35). {@code pos}, {@code rot} count from what it is tied to: {@code on} (a
     * character or another thing), the spot {@code at} of their body, or the top of a {@code block}.
     * {@code power} and {@code color} are of its light, until another key says otherwise (D76).
     */
    record Prop(
            int t,
            V3 pos,
            V3 rot,
            V3 scale,
            Easing ease,
            boolean smooth,
            Optional<String> on,
            Optional<Contact> at,
            Optional<V3> block,
            boolean hidden,
            Optional<Double> power,
            Optional<Integer> color,
            double apart)
            implements TrackKey {}

    /** {@code from}: the tick of the animation to start at. */
    record Anim(
            int t,
            ResourceLocation anim,
            boolean loop,
            float speed,
            AnimDef.Part part,
            boolean mirror,
            int from,
            Optional<Integer> blend)
            implements TrackKey {}

    /** A pose set in the scene itself (D43); {@code free}: from here the body is on its own again. */
    record Pose(
            int t,
            Easing ease,
            Map<AnimDef.Bone, V3> rot,
            Map<AnimDef.Bone, V3> pos,
            Map<AnimDef.Face, V3> face,
            Map<AnimDef.Feature, V3> facePos,
            Map<AnimDef.Feature, V3> faceSize,
            boolean free)
            implements TrackKey {
        /** The same as a key of an animation. */
        public AnimDef.Key bones() {
            return new AnimDef.Key(t, ease, rot, pos, face, facePos, faceSize);
        }
    }

    /**
     * @param from so many ticks of the sound are left out at its beginning
     * @param ticks for how long it is heard; to its end when empty
     */
    record Audio(
            int t,
            ResourceLocation sound,
            Enums.AudioCategory category,
            float volume,
            float pitch,
            int fadeIn,
            int fadeOut,
            Optional<V3> pos,
            Optional<Float> duck,
            int from,
            Optional<Integer> ticks,
            List<Level> levels)
            implements TrackKey {
        @Override
        public boolean oneShot() {
            return true;
        }
    }

    /** How loud a sound is {@code t} ticks after it has begun; from one of these to the next it goes over softly. */
    record Level(int t, float volume) {}

    record Subtitle(int t, String text, Optional<ResourceLocation> speaker, int ticks, Optional<Enums.Mood> mood)
            implements TrackKey {}

    /** Free words on the screen. */
    record Text(int t, String text, int ticks, ScreenText look) implements TrackKey {}

    /** Event track keys, dispatched on "action". */
    sealed interface Event extends TrackKey {
        String action();

        @Override
        default boolean oneShot() {
            return true;
        }
    }

    record Shake(int t, float power, int ticks) implements Event {
        public String action() {
            return "shake";
        }
    }

    record Fade(int t, int color, int in, int hold, int out) implements Event {
        public String action() {
            return "fade";
        }
    }

    record Flash(int t, int color, int ticks) implements Event {
        public String action() {
            return "flash";
        }
    }

    record Particle(int t, ResourceLocation particle, V3 pos, int count, double spread) implements Event {
        public String action() {
            return "particle";
        }
    }

    /**
     * An effect of the story (D61): at a place, on somebody or on a thing.
     *
     * @param ticks for how long it goes on, else as the effect itself says
     * @param on a character, the player or a thing; {@code at} is a spot of their body
     * @param pos away from there: forward, up, right
     */
    record Effect(
            int t,
            ResourceLocation effect,
            Optional<Integer> ticks,
            Optional<String> on,
            Optional<Contact> at,
            V3 pos,
            double scale,
            double turn)
            implements Event {
        public String action() {
            return "effect";
        }
    }

    record SetVar(int t, ResourceLocation var, Enums.SetOp op, Expr value) implements Event {
        public String action() {
            return "set";
        }

        @Override
        public boolean oneShot() {
            return false; // variable state must be reproduced on seek
        }
    }

    /** An item in the hand of a character, until the next such key; {@code minecraft:air} empties it. */
    record Hold(int t, String actor, ResourceLocation item, boolean off) implements Event {
        public String action() {
            return "hold";
        }

        @Override
        public boolean oneShot() {
            return false;
        }
    }

    /**
     * A hand on another character or on a place (D25). {@code mutual}: the other one does the same
     * back; two hands meet in the middle. {@code offset} is in blocks: forward, up, right.
     */
    record Touch(
            int t,
            String actor,
            Contact.Hand hand,
            Optional<String> to,
            Contact at,
            Optional<V3> pos,
            V3 offset,
            boolean mutual,
            int ticks,
            int blend)
            implements Event {
        public String action() {
            return "touch";
        }
    }

    record Dialogue(int t, ResourceLocation dialogue, boolean await) implements Event {
        public String action() {
            return "dialogue";
        }
    }

    /** Any actions for everybody who takes part (D42). */
    record Do(int t, List<dev.mce.data.model.Action> actions) implements Event {
        public String action() {
            return "do";
        }
    }

    record Checkpoint(int t, String name) implements Event {
        public String action() {
            return "checkpoint";
        }

        @Override
        public boolean oneShot() {
            return false;
        }
    }

    /**
     * The player takes part (D27): the scene stops at {@code t} and the piece of {@code ticks} after
     * it goes the way the keys say.
     *
     * @param time game ticks to react in, 0 for as long as it takes; then {@code miss} happens
     * @param speed how fast the piece runs: while choosing, or while the key is held
     * @param presses for mashing: how many presses the whole piece takes
     * @param cursor the answers stand on the screen and are picked with the mouse
     * @param slip for mashing: ticks it slides back while nobody presses
     * @param vote for choosing: what most of those who watch say (D204)
     */
    record Control(
            int t,
            dev.mce.data.model.Control.Mode mode,
            int ticks,
            List<dev.mce.data.model.Control.Input> inputs,
            Optional<String> text,
            int time,
            Optional<Float> speed,
            int presses,
            float slip,
            dev.mce.data.model.Control.Outcome then,
            dev.mce.data.model.Control.Outcome miss,
            boolean cursor,
            Optional<Vote> vote)
            implements Event {
        public String action() {
            return "control";
        }
    }

    /** The player may turn the camera this far with the mouse, in degrees to each side. */
    record Look(int t, int ticks, float yaw, float pitch) implements Event {
        public String action() {
            return "look";
        }
    }

    /** Goes on from a checkpoint, when {@code when} holds. */
    record Jump(int t, String to, Optional<Expr> when) implements Event {
        public String action() {
            return "jump";
        }
    }

    /** Slow motion, or a faster piece: {@code ticks} of the scene at this speed. */
    record Speed(int t, float speed, int ticks, int blend) implements Event {
        public String action() {
            return "speed";
        }
    }

    /** {@code to}: how strong it is at the end, when that is not {@code power}. {@code color}: for a tint. */
    record Filter(
            int t, Enums.Look look, int ticks, float power, Optional<Float> to, Optional<Integer> color, int blend)
            implements Event {
        public String action() {
            return "filter";
        }
    }

    /** Everything but {@code on} gets out of focus; without it, what the camera looks at stays sharp. */
    record Blur(int t, int ticks, Optional<Target> on, float power, int blend) implements Event {
        public String action() {
            return "blur";
        }
    }

    /**
     * Another sky over the scene (D186). What is not said is as the {@code look} has it.
     *
     * @param low,middle,high colours at the horizon, above it and over the head
     * @param glow of the bright place at the horizon, {@code turn} degrees to the right of straight ahead
     * @param light the colour of the light on the land
     * @param haze how many blocks away the land is lost in it
     * @param clouds how much of the sky they cover, 0 to 1
     */
    record Sky(
            int t,
            SkyLook look,
            Optional<Integer> low,
            Optional<Integer> middle,
            Optional<Integer> high,
            Optional<Integer> glow,
            Optional<Integer> light,
            Optional<Double> turn,
            Optional<Double> haze,
            Optional<Double> clouds,
            Optional<Double> stars,
            Easing ease)
            implements TrackKey {}

    /**
     * Another land in the sky (D186).
     *
     * @param near 0 a ball far away, 1 it nearly touches the ground
     * @param turn,up where its middle is: degrees to the right of straight ahead and above the horizon
     * @param spin,tilt which side of it is seen, in degrees
     * @param sun where its light comes from: 0 from behind the viewer, 90 from the right, 180 from behind it
     * @param crack how far it is broken by fire, 0 to 1
     * @param mist how much of it is lost in the air, 0 to 1
     * @param tone how much it stands in the air of this sky: its colours, the haze before its lower part; 0 to 1 (D195)
     * @param lights how bright its towns are at night
     * @param land one of the ready ones or a picture of the story; stays until another key says something else
     * @param size how many blocks it is across; stays too, and jumps
     * @param ease how it goes to the next key; without one it goes evenly through all of them (D188)
     */
    record Planet(
            int t,
            double near,
            double turn,
            double up,
            double spin,
            double tilt,
            double sun,
            double crack,
            double mist,
            double tone,
            double lights,
            Optional<Integer> air,
            Optional<String> land,
            Optional<Integer> size,
            boolean hidden,
            Optional<Easing> ease)
            implements TrackKey {}

    /** World track keys, dispatched on "action"; all are state keys. */
    sealed interface World extends TrackKey {
        String action();
    }

    record Time(int t, int time) implements World {
        public String action() {
            return "time";
        }
    }

    record WeatherKey(int t, Enums.Weather weather) implements World {
        public String action() {
            return "weather";
        }
    }

    record Block(int t, V3 pos, String block) implements World {
        public String action() {
            return "block";
        }
    }
}
