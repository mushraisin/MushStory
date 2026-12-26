package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** The words {@link TrackKey.Control} is made of: how the player takes part in a scene (D27). */
public final class Control {
    private Control() {}

    public enum Mode {
        /** Pick one of the keys; with one key and a time limit this is a quick time event. */
        CHOOSE("choose"),
        /** The piece of the scene goes on only while a key is held. */
        HOLD("hold"),
        /** Every press moves the piece of the scene a step on. */
        MASH("mash");

        public final String id;

        Mode(String id) {
            this.id = id;
        }

        public static final Codec<Mode> CODEC = Primitives.enumOf(values(), m -> m.id);
    }

    /** Actions, not physical keys: the hint shows what the player has bound to them. */
    public enum Key {
        FORWARD("forward"),
        BACK("back"),
        LEFT("left"),
        RIGHT("right"),
        JUMP("jump"),
        SNEAK("sneak"),
        SPRINT("sprint"),
        USE("use"),
        ATTACK("attack"),
        DROP("drop"),
        INVENTORY("inventory"),
        SWAP("swap"),
        ONE("1"),
        TWO("2"),
        THREE("3"),
        FOUR("4");

        public final String id;

        Key(String id) {
            this.id = id;
        }

        public static final Codec<Key> CODEC = Primitives.enumOf(values(), k -> k.id);
    }

    /** What happens next: a jump to a checkpoint, another scene, things done to the story. */
    public record Outcome(Optional<String> go, Optional<ResourceLocation> scene, List<Action> actions) {
        public static final Outcome NONE = new Outcome(Optional.empty(), Optional.empty(), List.of());

        public static final Codec<Outcome> CODEC = StrictCodec.of(RecordCodecBuilder.<Outcome>mapCodec(i -> i.group(
                        opt("go", Primitives.LOCAL).forGetter(Outcome::go),
                        opt("scene", Primitives.ID).forGetter(Outcome::scene),
                        opt("do", IndexedListCodec.of(Action.CODEC), List.<Action>of())
                                .forGetter(Outcome::actions))
                .apply(i, Outcome::new)));

        public boolean nothing() {
            return equals(NONE);
        }
    }

    /**
     * @param back holding it runs the piece of the scene backwards
     * @param spot with a cursor: the answer stands over this place of the scene
     * @param hover with a cursor: what happens while it is near this answer
     * @param require without it the answer is closed (D176)
     */
    public record Input(
            Key key,
            Optional<String> text,
            boolean back,
            Outcome then,
            Optional<Target> spot,
            List<Lean> hover,
            Optional<Expr> require) {
        public static final Codec<Input> CODEC = StrictCodec.of(RecordCodecBuilder.<Input>mapCodec(i -> i.group(
                        req("key", Key.CODEC).forGetter(Input::key),
                        opt("text", Primitives.TEXT_KEY).forGetter(Input::text),
                        opt("back", Codec.BOOL, false).forGetter(Input::back),
                        opt("then", Outcome.CODEC, Outcome.NONE).forGetter(Input::then),
                        opt("spot", Target.CODEC).forGetter(Input::spot),
                        opt("hover", IndexedListCodec.of(Lean.CODEC), List.<Lean>of())
                                .forGetter(Input::hover),
                        opt("require", ExprCodec.CODEC).forGetter(Input::require))
                .apply(i, Input::new)));
    }
}
