package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;

/** What holds at a place of the world, and where one comes back to (D181). */
public sealed interface Ground extends Own {
    /** Asked for later: an event holds actions itself. */
    Codec<TriggerDef.Shape> SHAPE = Codec.lazyInitialized(() -> TriggerDef.SHAPE_CODEC);

    /**
     * Rules of a place; what is not said stays as the game has it. They do not hold in creative mode.
     *
     * @param name by which it is ended; without one "off" ends every place of the player
     * @param breaks blocks may be broken there
     * @param builds blocks may be put there
     * @param uses doors, levers, chests and the like may be used there
     * @param fights the player may hit and be hit there
     * @param harm the player may be hurt there by anything at all
     * @param monsters may appear there and come in
     * @param enter the player may go in
     * @param leave the player may go out again
     * @param text what is said when something is not allowed, in place of the usual words
     * @param require only while this is so
     */
    record Zone(
            boolean on,
            Optional<String> called,
            Optional<TriggerDef.Shape> shape,
            Optional<String> anchor,
            boolean breaks,
            boolean builds,
            boolean uses,
            boolean fights,
            boolean harm,
            boolean monsters,
            boolean enter,
            boolean leave,
            Optional<String> text,
            Optional<Expr> require)
            implements Ground {
        public String type() {
            return "zone";
        }

        @Override
        public String name() {
            return called.orElseGet(() -> anchor.orElse("") + shape.map(Object::toString).orElse(""));
        }

        @Override
        public boolean endsAll() {
            return !on && name().isEmpty();
        }

        @Override
        public void look(Seen s) {
            text.ifPresent(t -> s.text("text", t));
            if (on && shape.isEmpty()) s.error("shape", "nowhere", "a place is needed");
        }
    }

    /**
     * From now on the player comes back here after a death.
     *
     * @param then happens each time they do
     */
    record Revive(boolean on, Optional<V3> pos, Optional<String> anchor, List<Action> then) implements Ground {
        public String type() {
            return "revive";
        }

        @Override
        public void look(Seen s) {
            s.actions("then", then);
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "zone",
                        RecordCodecBuilder.<Zone>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Zone::on),
                                        opt("name", Primitives.LOCAL).forGetter(Zone::called),
                                        opt("shape", SHAPE).forGetter(Zone::shape),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Zone::anchor),
                                        opt("break", Codec.BOOL, true).forGetter(Zone::breaks),
                                        opt("build", Codec.BOOL, true).forGetter(Zone::builds),
                                        opt("use", Codec.BOOL, true).forGetter(Zone::uses),
                                        opt("fight", Codec.BOOL, true).forGetter(Zone::fights),
                                        opt("harm", Codec.BOOL, true).forGetter(Zone::harm),
                                        opt("monsters", Codec.BOOL, true).forGetter(Zone::monsters),
                                        opt("enter", Codec.BOOL, true).forGetter(Zone::enter),
                                        opt("leave", Codec.BOOL, true).forGetter(Zone::leave),
                                        opt("text", Primitives.TEXT_KEY).forGetter(Zone::text),
                                        opt("require", ExprCodec.CODEC).forGetter(Zone::require))
                                .apply(i, Zone::new)))
                .add(
                        "revive",
                        RecordCodecBuilder.<Revive>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Revive::on),
                                        opt("pos", V3.CODEC).forGetter(Revive::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Revive::anchor),
                                        opt("then", Reel.NESTED, List.<Action>of())
                                                .forGetter(Revive::then))
                                .apply(i, Revive::new)));
    }
}
