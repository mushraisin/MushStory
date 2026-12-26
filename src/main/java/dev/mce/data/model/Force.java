package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** What the game and other mods can do to a player, for the author's use (D201). */
public sealed interface Force extends Own {
    /**
     * The player is thrown.
     *
     * @param up, forward blocks a second; forward is where the player looks, or away from the place
     * @param anchor away from it; below zero towards it
     */
    record Push(double up, double forward, Optional<String> anchor) implements Force {
        public String type() {
            return "push";
        }
    }

    /**
     * An effect as a potion gives it, also one of another mod.
     *
     * @param on false takes it away
     * @param seconds 0: until it is taken away
     */
    record Potion(boolean on, Optional<ResourceLocation> potion, double seconds, int power, boolean quiet)
            implements Force {
        public String type() {
            return "potion";
        }

        @Override
        public void look(Seen s) {
            if (on && potion.isEmpty()) s.error("potion", "missing", "which effect");
        }
    }

    /**
     * Beings of the game or of a mod come up around a place.
     *
     * @param angry they go for the player at once
     * @param then when all of them are beaten
     */
    record Summon(
            boolean on,
            String called,
            Optional<ResourceLocation> entity,
            int count,
            Optional<String> anchor,
            double radius,
            boolean angry,
            List<Action> then)
            implements Force {
        public String type() {
            return "summon";
        }

        /** Without a name of their own those of one kind belong together. */
        @Override
        public String name() {
            return called.isEmpty() ? entity.map(ResourceLocation::toString).orElse("") : called;
        }

        @Override
        public boolean endsAll() {
            return !on && name().isEmpty();
        }

        @Override
        public void look(Seen s) {
            if (on && entity.isEmpty()) s.error("entity", "missing", "who comes");
            s.actions("then", then);
        }
    }

    /** Any command of the game or of a mod, as a function of a data pack would give it, where the player stands. */
    record Command(String run) implements Force {
        public String type() {
            return "command";
        }

        @Override
        public void look(Seen s) {
            if (run.isBlank()) s.error("run", "missing", "which command");
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        Codec<Double> speed = Primitives.doubleRange(-60, 60);
        return b.add(
                        "push",
                        RecordCodecBuilder.<Push>mapCodec(i -> i.group(
                                        opt("up", speed, 8.0).forGetter(Push::up),
                                        opt("forward", speed, 0.0).forGetter(Push::forward),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Push::anchor))
                                .apply(i, Push::new)))
                .add(
                        "potion",
                        RecordCodecBuilder.<Potion>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Potion::on),
                                        opt("potion", Primitives.ID).forGetter(Potion::potion),
                                        opt("seconds", Primitives.doubleRange(0, 86400), 30.0).forGetter(Potion::seconds),
                                        opt("power", Primitives.intRange(1, 100), 1).forGetter(Potion::power),
                                        opt("quiet", Codec.BOOL, false).forGetter(Potion::quiet))
                                .apply(i, Potion::new)))
                .add(
                        "summon",
                        RecordCodecBuilder.<Summon>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Summon::on),
                                        opt("name", Codec.STRING, "").forGetter(Summon::called),
                                        opt("entity", Primitives.ID).forGetter(Summon::entity),
                                        opt("count", Primitives.intRange(1, 32), 1).forGetter(Summon::count),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Summon::anchor),
                                        opt("radius", Primitives.doubleRange(0, 48), 6.0).forGetter(Summon::radius),
                                        opt("angry", Codec.BOOL, true).forGetter(Summon::angry),
                                        opt("then", Reel.NESTED, List.<Action>of()).forGetter(Summon::then))
                                .apply(i, Summon::new)))
                .add(
                        "command",
                        RecordCodecBuilder.<Command>mapCodec(i -> i.group(
                                        req("run", Codec.STRING).forGetter(Command::run))
                                .apply(i, Command::new)));
    }
}
