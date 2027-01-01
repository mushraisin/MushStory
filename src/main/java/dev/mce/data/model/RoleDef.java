package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.model.RealmDef.State;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A character the player has (D257, DATA_FORMAT §9h): a room of their own in the window of characters, what they can learn,
 * their quests and their talks with others. The story opens, locks and hides them.
 *
 * @param hero a character of the story, or {@code me}
 * @param name without it they are called as the character is
 * @param state how it is until the story says otherwise
 * @param require they are locked while this is not so
 * @param shut what the player reads while they are locked
 * @param changes what is different later; the last one that fits counts
 * @param plays the player may go on as this character from the window
 * @param price what learning costs
 * @param room the look of their room
 * @param body what they have and where they are when they are played
 */
public record RoleDef(
        String hero,
        Optional<String> name,
        Optional<String> about,
        Optional<Integer> color,
        State state,
        Optional<Expr> require,
        Optional<String> shut,
        List<Change> changes,
        boolean plays,
        Price price,
        List<Step> steps,
        List<Task> tasks,
        List<Talk> talks,
        Room room,
        Body body) {

    public enum Price {
        /** Of this character alone, for their quests and talks. */
        POINTS("points"),
        FRAGMENTS("fragments"),
        LEVELS("levels");

        public final String id;

        Price(String id) {
            this.id = id;
        }

        static final Codec<Price> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Room {
        STUDY("study"),
        WORKSHOP("workshop"),
        GARDEN("garden"),
        CABIN("cabin"),
        CAMP("camp"),
        CELLAR("cellar"),
        KITCHEN("kitchen"),
        LAB("lab");

        public final String id;

        Room(String id) {
            this.id = id;
        }

        public static final Codec<Room> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What is not said stays as it was. */
    public record Change(
            Expr require,
            Optional<String> name,
            Optional<String> about,
            Optional<State> state,
            Optional<String> shut,
            Optional<Room> room) {}

    /** What one step gives. @param what one of {@link Grow#GIFTS} or an attribute */
    public record Gives(String what, double much) {}

    /**
     * Something the character can learn.
     *
     * @param times how often it can be learned, each time it gives the same once more
     * @param more so much dearer it is each time
     * @param needs steps that come before it
     * @param then each time it is learned
     */
    public record Step(
            String id,
            String name,
            Optional<String> about,
            ResourceLocation item,
            int cost,
            int more,
            int times,
            List<String> needs,
            Optional<Expr> require,
            List<Gives> gives,
            List<Action> then) {}

    /** A quest of this character. @param require it is not seen while this is not so, @param points for doing it */
    public record Task(ResourceLocation quest, Optional<Expr> require, int points) {}

    /**
     * A talk of this character with somebody.
     *
     * @param with who sits there, too
     * @param again it can be heard more than once
     */
    public record Talk(
            ResourceLocation dialogue,
            String name,
            Optional<ResourceLocation> with,
            Optional<Expr> require,
            int points,
            boolean again) {}

    /** The same as of a character in the action {@code heroes}. */
    public record Body(
            Optional<String> anchor,
            List<Hero.Thing> items,
            int health,
            double speed,
            double power,
            Optional<ResourceLocation> doing,
            List<Action> can) {
        static final MapCodec<Body> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("anchor", Primitives.ANCHOR).forGetter(Body::anchor),
                        opt("items", IndexedListCodec.of(HeroCodecs.THING, 0, 36), List.<Hero.Thing>of()).forGetter(Body::items),
                        opt("health", Primitives.intRange(1, 200), 20).forGetter(Body::health),
                        opt("speed", Primitives.doubleRange(0.3, 3), 1.0).forGetter(Body::speed),
                        opt("power", Primitives.doubleRange(0.1, 10), 1.0).forGetter(Body::power),
                        opt("doing", Primitives.ID).forGetter(Body::doing),
                        opt("can", Reel.NESTED, List.<Action>of()).forGetter(Body::can))
                .apply(i, Body::new));
    }

    public Hero.One one() {
        return new Hero.One(
                hero, about, body.doing, Optional.empty(), Optional.empty(), Optional.empty(), body.anchor, body.items,
                body.health, body.speed, body.power, body.can);
    }

    private static final Codec<Change> CHANGE = StrictCodec.of(RecordCodecBuilder.<Change>mapCodec(i -> i.group(
                    req("require", ExprCodec.CODEC).forGetter(Change::require),
                    opt("name", Primitives.TEXT_KEY).forGetter(Change::name),
                    opt("about", Primitives.TEXT_KEY).forGetter(Change::about),
                    opt("state", State.CODEC).forGetter(Change::state),
                    opt("shut", Primitives.TEXT_KEY).forGetter(Change::shut),
                    opt("room", Room.CODEC).forGetter(Change::room))
            .apply(i, Change::new)));

    private static final Codec<Gives> GIVES = StrictCodec.of(RecordCodecBuilder.<Gives>mapCodec(i -> i.group(
                    req("what", Codec.STRING).forGetter(Gives::what),
                    opt("much", Primitives.doubleRange(-1000, 1000), 10.0).forGetter(Gives::much))
            .apply(i, Gives::new)));

    private static final Codec<Step> STEP = StrictCodec.of(RecordCodecBuilder.<Step>mapCodec(i -> i.group(
                    req("id", Primitives.LOCAL).forGetter(Step::id),
                    req("name", Primitives.TEXT_KEY).forGetter(Step::name),
                    opt("about", Primitives.TEXT_KEY).forGetter(Step::about),
                    opt("item", Primitives.ID, ResourceLocation.withDefaultNamespace("book")).forGetter(Step::item),
                    opt("cost", Primitives.intRange(0, 9999), 1).forGetter(Step::cost),
                    opt("more", Primitives.intRange(0, 9999), 0).forGetter(Step::more),
                    opt("times", Primitives.intRange(1, 10), 1).forGetter(Step::times),
                    opt("needs", IndexedListCodec.of(Primitives.LOCAL, 0, 8), List.<String>of()).forGetter(Step::needs),
                    opt("require", ExprCodec.CODEC).forGetter(Step::require),
                    opt("gives", IndexedListCodec.of(GIVES, 0, 8), List.<Gives>of()).forGetter(Step::gives),
                    opt("then", Reel.NESTED, List.<Action>of()).forGetter(Step::then))
            .apply(i, Step::new)));

    private static final Codec<Task> TASK = StrictCodec.of(RecordCodecBuilder.<Task>mapCodec(i -> i.group(
                    req("quest", Primitives.ID).forGetter(Task::quest),
                    opt("require", ExprCodec.CODEC).forGetter(Task::require),
                    opt("points", Primitives.intRange(0, 9999), 1).forGetter(Task::points))
            .apply(i, Task::new)));

    private static final Codec<Talk> TALK = StrictCodec.of(RecordCodecBuilder.<Talk>mapCodec(i -> i.group(
                    req("dialogue", Primitives.ID).forGetter(Talk::dialogue),
                    req("name", Primitives.TEXT_KEY).forGetter(Talk::name),
                    opt("with", Primitives.ID).forGetter(Talk::with),
                    opt("require", ExprCodec.CODEC).forGetter(Talk::require),
                    opt("points", Primitives.intRange(0, 9999), 0).forGetter(Talk::points),
                    opt("again", Codec.BOOL, true).forGetter(Talk::again))
            .apply(i, Talk::new)));

    private static final Codec<String> WHO = Codec.STRING.validate(s -> s.equals(Hero.ME) || ResourceLocation.tryParse(s) != null && s.contains(":")
            ? com.mojang.serialization.DataResult.success(s)
            : com.mojang.serialization.DataResult.error(() -> "'" + s + "' is neither a character nor 'me'"));

    public static final Codec<RoleDef> CODEC = StrictCodec.of(RecordCodecBuilder.<RoleDef>mapCodec(i -> i.group(
                    opt("hero", WHO, Hero.ME).forGetter(RoleDef::hero),
                    opt("name", Primitives.TEXT_KEY).forGetter(RoleDef::name),
                    opt("about", Primitives.TEXT_KEY).forGetter(RoleDef::about),
                    opt("color", Primitives.COLOR_RGB).forGetter(RoleDef::color),
                    opt("state", State.CODEC, State.OPEN).forGetter(RoleDef::state),
                    opt("require", ExprCodec.CODEC).forGetter(RoleDef::require),
                    opt("shut", Primitives.TEXT_KEY).forGetter(RoleDef::shut),
                    opt("changes", IndexedListCodec.of(CHANGE, 0, 32), List.<Change>of()).forGetter(RoleDef::changes),
                    opt("plays", Codec.BOOL, true).forGetter(RoleDef::plays),
                    opt("price", Price.CODEC, Price.POINTS).forGetter(RoleDef::price),
                    opt("steps", IndexedListCodec.of(STEP, 0, 24), List.<Step>of()).forGetter(RoleDef::steps),
                    opt("tasks", IndexedListCodec.of(TASK, 0, 32), List.<Task>of()).forGetter(RoleDef::tasks),
                    opt("talks", IndexedListCodec.of(TALK, 0, 32), List.<Talk>of()).forGetter(RoleDef::talks),
                    opt("room", Room.CODEC, Room.STUDY).forGetter(RoleDef::room),
                    Body.MAP.forGetter(RoleDef::body))
            .apply(i, RoleDef::new)));
}
