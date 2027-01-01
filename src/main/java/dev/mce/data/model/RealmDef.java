package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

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

/**
 * A world the player can choose at a gate (D233, DATA_FORMAT §9f). The story opens, locks, hides and changes it.
 *
 * @param anchor where one arrives; without it nobody can go there yet
 * @param item stands for it where there is no picture of it
 * @param state how it is until the story says otherwise
 * @param require it is locked while this is not so
 * @param shut what the player reads when it is locked
 * @param changes what is different later; the last one that fits counts
 * @param first happens when the player is there for the first time
 * @param enter happens every time
 * @param rules what holds there: where one comes back to, what is kept, the void (D254)
 */
public record RealmDef(
        String name,
        Optional<String> about,
        Optional<String> anchor,
        Optional<ResourceLocation> item,
        Optional<Integer> color,
        State state,
        Optional<Expr> require,
        Optional<String> shut,
        List<Change> changes,
        List<Action> first,
        List<Action> enter,
        WorldRules rules) {

    public enum State {
        OPEN("open"),
        LOCKED("locked"),
        /** The player does not know about it. */
        HIDDEN("hidden");

        public final String id;

        State(String id) {
            this.id = id;
        }

        public static final Codec<State> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What is not said stays as it was. */
    public record Change(
            Expr require,
            Optional<String> name,
            Optional<String> about,
            Optional<String> anchor,
            Optional<ResourceLocation> item,
            Optional<Integer> color,
            Optional<State> state,
            Optional<String> shut) {}

    private static final Codec<Change> CHANGE = StrictCodec.of(RecordCodecBuilder.<Change>mapCodec(i -> i.group(
                    req("require", ExprCodec.CODEC).forGetter(Change::require),
                    opt("name", Primitives.TEXT_KEY).forGetter(Change::name),
                    opt("about", Primitives.TEXT_KEY).forGetter(Change::about),
                    opt("anchor", Primitives.ANCHOR).forGetter(Change::anchor),
                    opt("item", Primitives.ID).forGetter(Change::item),
                    opt("color", Primitives.COLOR_RGB).forGetter(Change::color),
                    opt("state", State.CODEC).forGetter(Change::state),
                    opt("shut", Primitives.TEXT_KEY).forGetter(Change::shut))
            .apply(i, Change::new)));

    public static final Codec<RealmDef> CODEC = StrictCodec.of(RecordCodecBuilder.<RealmDef>mapCodec(i -> i.group(
                    req("name", Primitives.TEXT_KEY).forGetter(RealmDef::name),
                    opt("about", Primitives.TEXT_KEY).forGetter(RealmDef::about),
                    opt("anchor", Primitives.ANCHOR).forGetter(RealmDef::anchor),
                    opt("item", Primitives.ID).forGetter(RealmDef::item),
                    opt("color", Primitives.COLOR_RGB).forGetter(RealmDef::color),
                    opt("state", State.CODEC, State.OPEN).forGetter(RealmDef::state),
                    opt("require", ExprCodec.CODEC).forGetter(RealmDef::require),
                    opt("shut", Primitives.TEXT_KEY).forGetter(RealmDef::shut),
                    opt("changes", IndexedListCodec.of(CHANGE, 0, 32), List.<Change>of()).forGetter(RealmDef::changes),
                    opt("first", NESTED, List.<Action>of()).forGetter(RealmDef::first),
                    opt("enter", NESTED, List.<Action>of()).forGetter(RealmDef::enter),
                    WorldRules.MAP.forGetter(RealmDef::rules))
            .apply(i, RealmDef::new)));
}
