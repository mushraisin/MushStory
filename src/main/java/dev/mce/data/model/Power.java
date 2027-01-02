package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;

/**
 * Something that has a place in the world for a while and does something to whoever is there (D282): nothing weighs, a ray
 * of light strikes, a shield keeps things out. It is one for all players, whoever has begun it.
 */
public sealed interface Power extends Own permits Power.Weightless, Power.Ray, Power.Dome, Gun, Effort, Haunt, Tape, Dolls, Loose, Shove {
    /** By this name it is ended. */
    String called();

    /** True ends the one with this name, without a name all of the kind in the story. */
    boolean off();

    V3 at();

    Optional<String> anchor();

    /** So long it takes to come. */
    double seconds();

    /** So long it stays then; 0 until it is ended. */
    double lasts();

    /** When it is over, or, when it stays, as soon as it is there. */
    List<Action> then();

    /** It says itself when {@link #then} comes, for whom it concerns; the story does not wait for that. */
    default boolean own() {
        return false;
    }

    /** How far from its place it does anything. */
    double reach();

    @Override
    default String name() {
        return called().isEmpty() ? anchor().orElse("") + at() : called();
    }

    /**
     * Nothing weighs in a round place: players float, steer a little and land softly; beings and things float too.
     *
     * @param self not a place but the player, wherever they go
     * @param rise blocks a second everybody is borne up
     * @param crumbs bits of the ground come off and float
     * @param entered for whoever comes into it
     */
    record Weightless(
            boolean off,
            String called,
            V3 at,
            Optional<String> anchor,
            boolean self,
            double radius,
            double high,
            double rise,
            boolean crumbs,
            double seconds,
            double lasts,
            List<Action> entered,
            List<Action> then)
            implements Power {
        @Override
        public String type() {
            return "weightless";
        }

        @Override
        public double reach() {
            return Math.max(radius, high);
        }

        @Override
        public void look(Seen s) {
            s.actions("entered", entered);
            s.actions("then", then);
        }
    }

    /**
     * A ray of light from one place to another.
     *
     * @param from where it comes from
     * @param harm half hearts a second
     * @param lifts whoever is in it is borne up
     * @param wander its foot goes round its place in a circle as large as this
     * @param pace blocks a second its foot goes
     * @param seeks its foot goes after the nearest player instead, not farther than {@code wander}
     * @param hit for whoever it meets
     */
    record Ray(
            boolean off,
            String called,
            V3 at,
            V3 from,
            Optional<String> anchor,
            double width,
            int color,
            double seconds,
            double lasts,
            double harm,
            boolean lifts,
            double wander,
            double pace,
            boolean seeks,
            List<Action> hit,
            List<Action> then)
            implements Power {
        @Override
        public String type() {
            return "ray";
        }

        @Override
        public double reach() {
            return wander + width;
        }

        public boolean goes() {
            return wander > 0 && pace > 0;
        }

        @Override
        public void look(Seen s) {
            if (!off && from.equals(at)) s.error("from", "ray_short", "a ray needs two places");
            s.actions("hit", hit);
            s.actions("then", then);
        }
    }

    /**
     * A shield of light over a place.
     *
     * @param strength what it takes until it breaks; 0 never breaks
     * @param heals so much of it comes back in a second, once it is left alone
     * @param players players cannot get in
     * @param monsters monsters cannot get in
     * @param shots arrows and blasts do not get in
     * @param inward nothing of these gets out instead
     * @param broken when it breaks
     */
    record Dome(
            boolean off,
            String called,
            V3 at,
            Optional<String> anchor,
            double radius,
            int color,
            double seconds,
            double lasts,
            double strength,
            double heals,
            boolean players,
            boolean monsters,
            boolean shots,
            boolean inward,
            List<Action> broken,
            List<Action> then)
            implements Power {
        @Override
        public String type() {
            return "dome";
        }

        @Override
        public double reach() {
            return radius;
        }

        @Override
        public void look(Seen s) {
            s.actions("broken", broken);
            s.actions("then", then);
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "weightless",
                        RecordCodecBuilder.<Weightless>mapCodec(i -> i.group(
                                        opt("off", Codec.BOOL, false).forGetter(Weightless::off),
                                        opt("name", Codec.STRING, "").forGetter(Weightless::called),
                                        opt("at", V3.CODEC, V3.ZERO).forGetter(Weightless::at),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Weightless::anchor),
                                        opt("self", Codec.BOOL, false).forGetter(Weightless::self),
                                        opt("radius", Primitives.doubleRange(2, 96), 12.0).forGetter(Weightless::radius),
                                        opt("high", Primitives.doubleRange(2, 128), 14.0).forGetter(Weightless::high),
                                        opt("rise", Primitives.doubleRange(0, 8), 0.8).forGetter(Weightless::rise),
                                        opt("crumbs", Codec.BOOL, true).forGetter(Weightless::crumbs),
                                        opt("seconds", Primitives.doubleRange(0, 60), 2.0).forGetter(Weightless::seconds),
                                        opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Weightless::lasts),
                                        opt("entered", KitCodecs.NESTED, List.<Action>of()).forGetter(Weightless::entered),
                                        opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Weightless::then))
                                .apply(i, Weightless::new)))
                .add(
                        "ray",
                        RecordCodecBuilder.<Ray>mapCodec(i -> i.group(
                                        opt("off", Codec.BOOL, false).forGetter(Ray::off),
                                        opt("name", Codec.STRING, "").forGetter(Ray::called),
                                        opt("at", V3.CODEC, V3.ZERO).forGetter(Ray::at),
                                        opt("from", V3.CODEC, new V3(0, 60, 0)).forGetter(Ray::from),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Ray::anchor),
                                        opt("width", Primitives.doubleRange(0.2, 24), 2.0).forGetter(Ray::width),
                                        opt("color", Primitives.COLOR_RGB, 0x7FB8FF).forGetter(Ray::color),
                                        opt("seconds", Primitives.doubleRange(0, 60), 1.0).forGetter(Ray::seconds),
                                        opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Ray::lasts),
                                        opt("harm", Primitives.doubleRange(0, 40), 0.0).forGetter(Ray::harm),
                                        opt("lifts", Codec.BOOL, false).forGetter(Ray::lifts),
                                        opt("wander", Primitives.doubleRange(0, 64), 0.0).forGetter(Ray::wander),
                                        opt("pace", Primitives.doubleRange(0, 20), 3.0).forGetter(Ray::pace),
                                        opt("seeks", Codec.BOOL, false).forGetter(Ray::seeks),
                                        opt("hit", KitCodecs.NESTED, List.<Action>of()).forGetter(Ray::hit),
                                        opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Ray::then))
                                .apply(i, Ray::new)))
                .add(
                        "dome",
                        RecordCodecBuilder.<Dome>mapCodec(i -> i.group(
                                        opt("off", Codec.BOOL, false).forGetter(Dome::off),
                                        opt("name", Codec.STRING, "").forGetter(Dome::called),
                                        opt("at", V3.CODEC, V3.ZERO).forGetter(Dome::at),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Dome::anchor),
                                        opt("radius", Primitives.doubleRange(2, 64), 10.0).forGetter(Dome::radius),
                                        opt("color", Primitives.COLOR_RGB, 0x7FB8FF).forGetter(Dome::color),
                                        opt("seconds", Primitives.doubleRange(0, 60), 2.0).forGetter(Dome::seconds),
                                        opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Dome::lasts),
                                        opt("strength", Primitives.doubleRange(0, 10000), 0.0).forGetter(Dome::strength),
                                        opt("heals", Primitives.doubleRange(0, 1000), 0.0).forGetter(Dome::heals),
                                        opt("players", Codec.BOOL, false).forGetter(Dome::players),
                                        opt("monsters", Codec.BOOL, true).forGetter(Dome::monsters),
                                        opt("shots", Codec.BOOL, true).forGetter(Dome::shots),
                                        opt("inward", Codec.BOOL, false).forGetter(Dome::inward),
                                        opt("broken", KitCodecs.NESTED, List.<Action>of()).forGetter(Dome::broken),
                                        opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Dome::then))
                                .apply(i, Dome::new)))
                .add("gun", Gun.CODEC)
                .add("effort", Effort.CODEC)
                .add("haunt", Haunt.CODEC)
                .add("tape", Tape.CODEC)
                .add("dolls", Dolls.CODEC)
                .add("loose", Loose.CODEC)
                .add("shove", Shove.CODEC);
    }
}
