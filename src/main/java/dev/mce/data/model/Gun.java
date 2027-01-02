package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;

/**
 * A large weapon that stands somewhere (D283): a player takes its handles, aims with the mouse and shoots. It is there for
 * all, one at a time.
 *
 * @param turn where it looks at first, as a character that stands there
 * @param look how it is built: {@code assets/<ns>/machines/<name>.json}
 * @param sweep so many degrees to each side it can be turned; 180 all around
 * @param reload seconds from one shot to the next
 * @param speed blocks a second of a shot; 0 is a ray that strikes at once
 * @param harm half hearts; a thing of a scene takes one blow for every {@link #BLOW}
 * @param burst a shot harms everybody so far around the place it strikes
 * @param item one of these is used up by each shot; without it there is no end to them
 * @param used for whoever takes it
 */
public record Gun(
        boolean off,
        String called,
        V3 at,
        Optional<String> anchor,
        double turn,
        String look,
        double sweep,
        double reload,
        double speed,
        double harm,
        double burst,
        Optional<IdOrTag> item,
        double seconds,
        double lasts,
        List<Action> used,
        List<Action> then)
        implements Power {
    /** So much harm is one blow of a hand against a thing of a scene. */
    public static final double BLOW = 5;
    /** How far its handles, the middle of its barrel over the ground and the end of it are from its place. */
    public static final double BACK = 1.95, HIGH = 1.3, MUZZLE = 1.5;
    /** Degrees it can be lowered and raised. */
    public static final double DOWN = 25, UP = 70;
    /** So far a ray goes. */
    public static final double FAR = 160;

    @Override
    public String type() {
        return "gun";
    }

    @Override
    public double reach() {
        return 4;
    }

    public boolean ray() {
        return speed == 0;
    }

    public int blows() {
        return (int) Math.max(1, Math.round(harm / BLOW));
    }

    @Override
    public void look(Seen s) {
        s.actions("used", used);
        s.actions("then", then);
    }

    /** The name of a machine; those of the mod without what stands before. */
    static final Codec<String> LOOK = Codec.STRING.validate(s -> s.matches("([a-z0-9_.-]+:)?[a-z0-9_/.-]+")
            ? com.mojang.serialization.DataResult.success(s)
            : com.mojang.serialization.DataResult.error(() -> "not the name of a machine: " + s));

    static final MapCodec<Gun> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("off", Codec.BOOL, false).forGetter(Gun::off),
                    opt("name", Codec.STRING, "").forGetter(Gun::called),
                    opt("at", V3.CODEC, V3.ZERO).forGetter(Gun::at),
                    opt("anchor", Primitives.ANCHOR).forGetter(Gun::anchor),
                    opt("turn", Primitives.doubleRange(-360, 360), 0.0).forGetter(Gun::turn),
                    opt("look", LOOK, "ballista").forGetter(Gun::look),
                    opt("sweep", Primitives.doubleRange(5, 180), 70.0).forGetter(Gun::sweep),
                    opt("reload", Primitives.doubleRange(0.1, 60), 1.6).forGetter(Gun::reload),
                    opt("speed", Primitives.doubleRange(0, 75), 55.0).forGetter(Gun::speed),
                    opt("harm", Primitives.doubleRange(0, 1000), 20.0).forGetter(Gun::harm),
                    opt("burst", Primitives.doubleRange(0, 16), 0.0).forGetter(Gun::burst),
                    opt("item", IdOrTag.CODEC).forGetter(Gun::item),
                    opt("seconds", Primitives.doubleRange(0, 60), 0.0).forGetter(Gun::seconds),
                    opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Gun::lasts),
                    opt("used", KitCodecs.NESTED, List.<Action>of()).forGetter(Gun::used),
                    opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Gun::then))
            .apply(i, Gun::new));
}
