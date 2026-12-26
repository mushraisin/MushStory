package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** A rest by the fire, and how close somebody is to the player (D104). */
public sealed interface Camp extends Own {
    /** As close as somebody can be. */
    int CLOSE = 100;

    ResourceLocation SITS = ResourceLocation.fromNamespaceAndPath("mce", "sit");

    /**
     * Somebody by the fire.
     *
     * @param talk what they talk about when the player turns to them
     * @param doing an animation
     * @param require they are here only when this is so
     */
    record Guest(
            ResourceLocation npc, Optional<ResourceLocation> talk, ResourceLocation doing, Optional<Expr> require) {
        static final Codec<Guest> CODEC = StrictCodec.of(RecordCodecBuilder.<Guest>mapCodec(i -> i.group(
                        req("npc", Primitives.ID).forGetter(Guest::npc),
                        opt("talk", Primitives.ID).forGetter(Guest::talk),
                        opt("doing", Primitives.ID, SITS).forGetter(Guest::doing),
                        opt("require", ExprCodec.CODEC).forGetter(Guest::require))
                .apply(i, Guest::new)));
    }

    /**
     * Something that happens while the player sleeps here.
     *
     * @param hour when, between the hour they came and the morning
     * @param chance in percent
     * @param wakes the player wakes up at this hour, and the rest of the night does not come
     */
    record Night(double hour, int chance, Optional<Expr> require, boolean wakes, List<Action> actions) {
        static final Codec<Night> CODEC = StrictCodec.of(RecordCodecBuilder.<Night>mapCodec(i -> i.group(
                        opt("hour", Primitives.doubleRange(0, 24), 3.0).forGetter(Night::hour),
                        opt("chance", Primitives.intRange(1, 100), 100).forGetter(Night::chance),
                        opt("require", ExprCodec.CODEC).forGetter(Night::require),
                        opt("wakes", Codec.BOOL, false).forGetter(Night::wakes),
                        opt("do", NESTED, List.<Action>of()).forGetter(Night::actions))
                .apply(i, Night::new)));
    }

    /**
     * The player sits down by a fire with others, talks to them and sleeps until the morning.
     *
     * @param pos where the fire is; without a place the nearest one, or a new one before the player
     * @param hour how late it is in the picture of the player
     * @param until when they get up after the sleep
     * @param sleep whether they may sleep here
     * @param daylight by day they sit in the light of the day and may wait until {@code hour}; else it is always night here
     * @param night what may happen before the morning
     * @param slept after a whole night here
     * @param then after they got up, with or without sleep
     */
    record Rest(
            boolean on,
            Optional<V3> pos,
            Optional<String> anchor,
            List<Guest> people,
            double hour,
            double until,
            boolean sleep,
            boolean daylight,
            List<Night> night,
            List<Action> slept,
            List<Action> then)
            implements Camp {
        public String type() {
            return "camp";
        }

        @Override
        public void look(Seen s) {
            for (int i = 0; i < people.size(); i++) {
                String at = "people[" + i + "].";
                s.npc(at + "npc", people.get(i).npc);
                s.anim(at + "doing", people.get(i).npc, people.get(i).doing);
            }
            for (int i = 0; i < night.size(); i++) s.actions("night[" + i + "].do", night.get(i).actions);
            s.actions("slept", slept);
            s.actions("then", then);
        }
    }

    /**
     * Somebody gets closer to the player or goes away from them.
     *
     * @param add below 0: they go away
     * @param set exactly so close, from 0 to {@link #CLOSE}
     * @param quiet nothing on the screen tells about it
     * @param often without it once for each place in a talk or a scene, and every time anywhere else (D176)
     */
    record Bond(ResourceLocation npc, double add, Optional<Double> set, boolean quiet, Optional<Often> often)
            implements Camp {
        public String type() {
            return "bond";
        }

        @Override
        public String name() {
            return npc.toString();
        }

        @Override
        public void look(Seen s) {
            s.npc("npc", npc);
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "camp",
                        RecordCodecBuilder.<Rest>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Rest::on),
                                        opt("pos", V3.CODEC).forGetter(Rest::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Rest::anchor),
                                        opt("people", IndexedListCodec.of(Guest.CODEC, 0, 6), List.<Guest>of())
                                                .forGetter(Rest::people),
                                        opt("hour", Primitives.doubleRange(0, 24), 22.0)
                                                .forGetter(Rest::hour),
                                        opt("until", Primitives.doubleRange(0, 24), 7.0)
                                                .forGetter(Rest::until),
                                        opt("sleep", Codec.BOOL, true).forGetter(Rest::sleep),
                                        opt("wait", Codec.BOOL, true).forGetter(Rest::daylight),
                                        opt("night", IndexedListCodec.of(Night.CODEC, 0, 12), List.<Night>of())
                                                .forGetter(Rest::night),
                                        opt("slept", NESTED, List.<Action>of()).forGetter(Rest::slept),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Rest::then))
                                .apply(i, Rest::new)))
                .add(
                        "bond",
                        RecordCodecBuilder.<Bond>mapCodec(i -> i.group(
                                        req("npc", Primitives.ID).forGetter(Bond::npc),
                                        opt("add", Primitives.doubleRange(-CLOSE, CLOSE), 0.0)
                                                .forGetter(Bond::add),
                                        opt("set", Primitives.doubleRange(0, CLOSE))
                                                .forGetter(Bond::set),
                                        opt("quiet", Codec.BOOL, false).forGetter(Bond::quiet),
                                        opt("often", Often.CODEC).forGetter(Bond::often))
                                .apply(i, Bond::new)));
    }
}
