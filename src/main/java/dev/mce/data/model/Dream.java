package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;

/**
 * The player falls asleep, remembers something or has a nightmare: another place, where the world ends in the haze and
 * the body obeys other rules (D97). Without a place it comes over them where they are.
 *
 * @param far how far one sees, in blocks
 * @param gravity a part of the usual one
 * @param speed a part of the usual one
 * @param look how the picture looks
 * @param floating blocks of the place drift around it
 * @param seconds 0: until the story ends it
 * @param back the player wakes up where they fell asleep
 * @param then runs when they are awake again
 */
public record Dream(
        boolean on,
        Kind kind,
        Optional<String> anchor,
        Optional<V3> pos,
        double far,
        Optional<Double> gravity,
        Optional<Double> speed,
        Optional<Enums.Look> look,
        Optional<Boolean> floating,
        double seconds,
        boolean back,
        List<Action> then)
        implements Own {
    public String type() {
        return "dream";
    }

    public boolean elsewhere() {
        return anchor.isPresent() || pos.isPresent();
    }

    public double falls() {
        return gravity.orElse(kind == Kind.DREAM ? 0.35 : 1);
    }

    public double goes() {
        return speed.orElse(kind == Kind.DREAM ? 0.85 : 0.75);
    }

    public Enums.Look picture() {
        return look.orElse(
                switch (kind) {
                    case DREAM -> Enums.Look.DREAM;
                    case MEMORY -> Enums.Look.SEPIA;
                    case NIGHTMARE -> Enums.Look.HORROR;
                });
    }

    public boolean drifts() {
        return floating.orElse(kind != Kind.MEMORY);
    }

    @Override
    public void look(Seen s) {
        s.actions("then", then);
    }

    public enum Kind {
        DREAM("dream"),
        MEMORY("memory"),
        NIGHTMARE("nightmare");

        public final String id;

        Kind(String id) {
            this.id = id;
        }

        public static final Codec<Kind> CODEC = Primitives.enumOf(values(), o -> o.id);
    }
}
