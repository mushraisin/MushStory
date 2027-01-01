package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.codec.UnionCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Quest definition (DATA_FORMAT §9). */
public record QuestDef(
        String title,
        Optional<String> description,
        Enums.QuestScope scope,
        Optional<ResourceLocation> giver,
        boolean sequential,
        List<Objective> objectives,
        List<Reward> rewards,
        List<Action> onComplete,
        List<Action> onFail,
        Optional<ResourceLocation> next,
        Optional<Expr> failIf) {

    public record Marker(Target target, Optional<ResourceLocation> icon) {
        public static final Codec<Marker> CODEC = StrictCodec.of(RecordCodecBuilder.<Marker>mapCodec(i -> i.group(
                        req("target", Target.CODEC).forGetter(Marker::target),
                        opt("icon", Primitives.ID).forGetter(Marker::icon))
                .apply(i, Marker::new)));
    }

    /** Fields every objective has; flattened next to the "kind" discriminator. */
    public record Info(String id, String text, boolean optional, boolean hidden, Optional<Marker> marker) {
        static final MapCodec<Info> MAP = RecordCodecBuilder.<Info>mapCodec(i -> i.group(
                        req("id", Primitives.LOCAL).forGetter(Info::id),
                        req("text", Primitives.TEXT_KEY).forGetter(Info::text),
                        opt("optional", Codec.BOOL, false).forGetter(Info::optional),
                        opt("hidden", Codec.BOOL, false).forGetter(Info::hidden),
                        opt("marker", Marker.CODEC).forGetter(Info::marker))
                .apply(i, Info::new));
    }

    public sealed interface Objective {
        Info info();

        String kind();
    }

    public record Talk(Info info, ResourceLocation npc, Optional<ResourceLocation> dialogue) implements Objective {
        public String kind() {
            return "talk";
        }
    }

    public record Kill(Info info, IdOrTag entity, int count) implements Objective {
        public String kind() {
            return "kill";
        }
    }

    public record Collect(Info info, IdOrTag item, int count, boolean consume) implements Objective {
        public String kind() {
            return "collect";
        }
    }

    /** Give: the things are handed to the character by the player, a few at a time if they like (D211). */
    public record Give(Info info, ResourceLocation npc, IdOrTag item, int count) implements Objective {
        public String kind() {
            return "give";
        }
    }

    /** Reach: anchor space with {@code anchor}, otherwise relative to where the quest started. */
    public record Reach(Info info, V3 pos, double radius, Optional<String> anchor) implements Objective {
        public String kind() {
            return "reach";
        }
    }

    public record FlagObjective(Info info, Expr when) implements Objective {
        public String kind() {
            return "flag";
        }
    }

    public record Custom(Info info, ResourceLocation event) implements Objective {
        public String kind() {
            return "custom";
        }
    }

    /**
     * What the hero thinks or asks themselves (D255). Nothing is to be done about it: the story closes it.
     *
     * @param when it comes up as soon as this is so; without it at once
     * @param until it is closed when this is so; without it by the action {@code quest}
     * @param answer what is written under it then
     */
    public record Think(Info info, Optional<Expr> when, Optional<Expr> until, Optional<String> answer)
            implements Objective {
        public String kind() {
            return "think";
        }
    }

    /** Only thoughts: no task, and nobody is told that it is done. */
    public boolean thoughts() {
        return objectives.stream().allMatch(o -> o instanceof Think);
    }

    public static final Codec<Objective> OBJECTIVE_CODEC = DispatchCodec.<Objective>builder("kind", Objective::kind)
            .add(
                    "talk",
                    RecordCodecBuilder.<Talk>mapCodec(i -> i.group(
                                    Info.MAP.forGetter(Talk::info),
                                    req("npc", Primitives.ID).forGetter(Talk::npc),
                                    opt("dialogue", Primitives.ID).forGetter(Talk::dialogue))
                            .apply(i, Talk::new)))
            .add(
                    "kill",
                    RecordCodecBuilder.<Kill>mapCodec(i -> i.group(
                                    Info.MAP.forGetter(Kill::info),
                                    req("entity", IdOrTag.CODEC).forGetter(Kill::entity),
                                    opt("count", Primitives.intRange(1, 10000), 1)
                                            .forGetter(Kill::count))
                            .apply(i, Kill::new)))
            .add(
                    "collect",
                    RecordCodecBuilder.<Collect>mapCodec(i -> i.group(
                                    Info.MAP.forGetter(Collect::info),
                                    req("item", IdOrTag.CODEC).forGetter(Collect::item),
                                    opt("count", Primitives.intRange(1, 10000), 1)
                                            .forGetter(Collect::count),
                                    opt("consume", Codec.BOOL, false).forGetter(Collect::consume))
                            .apply(i, Collect::new)))
            .add(
                    "give",
                    RecordCodecBuilder.<Give>mapCodec(i -> i.group(
                                    Info.MAP.forGetter(Give::info),
                                    req("npc", Primitives.ID).forGetter(Give::npc),
                                    req("item", IdOrTag.CODEC).forGetter(Give::item),
                                    opt("count", Primitives.intRange(1, 10000), 1)
                                            .forGetter(Give::count))
                            .apply(i, Give::new)))
            .add(
                    "reach",
                    RecordCodecBuilder.<Reach>mapCodec(i -> i.group(
                                    Info.MAP.forGetter(Reach::info),
                                    req("pos", V3.CODEC).forGetter(Reach::pos),
                                    opt("radius", Primitives.doubleRange(0.5, 256), 3.0)
                                            .forGetter(Reach::radius),
                                    opt("anchor", Primitives.ANCHOR).forGetter(Reach::anchor))
                            .apply(i, Reach::new)))
            .add(
                    "flag",
                    RecordCodecBuilder.<FlagObjective>mapCodec(i -> i.group(
                                    Info.MAP.forGetter(FlagObjective::info),
                                    req("when", ExprCodec.CODEC).forGetter(FlagObjective::when))
                            .apply(i, FlagObjective::new)))
            .add(
                    "custom",
                    RecordCodecBuilder.<Custom>mapCodec(i -> i.group(
                                    Info.MAP.forGetter(Custom::info),
                                    req("event", Primitives.ID).forGetter(Custom::event))
                            .apply(i, Custom::new)))
            .add(
                    "think",
                    RecordCodecBuilder.<Think>mapCodec(i -> i.group(
                                    Info.MAP.forGetter(Think::info),
                                    opt("when", ExprCodec.CODEC).forGetter(Think::when),
                                    opt("until", ExprCodec.CODEC).forGetter(Think::until),
                                    opt("answer", Primitives.TEXT_KEY).forGetter(Think::answer))
                            .apply(i, Think::new)))
            .build();

    public sealed interface Reward {}

    public record ItemReward(ResourceLocation item, int count) implements Reward {}

    public record XpReward(int xp) implements Reward {}

    public record SetReward(ResourceLocation var, Expr value) implements Reward {}

    public static final Codec<Reward> REWARD_CODEC = UnionCodec.<Reward>builder()
            .add(
                    "item",
                    ItemReward.class,
                    RecordCodecBuilder.<ItemReward>mapCodec(i -> i.group(
                                    req("item", Primitives.ID).forGetter(ItemReward::item),
                                    opt("count", Primitives.intRange(1, 6400), 1)
                                            .forGetter(ItemReward::count))
                            .apply(i, ItemReward::new)))
            .add(
                    "xp",
                    XpReward.class,
                    RecordCodecBuilder.<XpReward>mapCodec(i -> i.group(
                                    req("xp", Primitives.intRange(1, 1_000_000)).forGetter(XpReward::xp))
                            .apply(i, XpReward::new)))
            .add(
                    "set",
                    SetReward.class,
                    RecordCodecBuilder.<SetReward>mapCodec(i -> i.group(
                                    req("set", Primitives.ID).forGetter(SetReward::var),
                                    req("value", ExprCodec.CODEC).forGetter(SetReward::value))
                            .apply(i, SetReward::new)))
            .build();

    private static final Codec<List<Action>> ACTIONS = IndexedListCodec.of(Action.CODEC);

    public static final Codec<QuestDef> CODEC = StrictCodec.of(RecordCodecBuilder.<QuestDef>mapCodec(i -> i.group(
                    req("title", Primitives.TEXT_KEY).forGetter(QuestDef::title),
                    opt("description", Primitives.TEXT_KEY).forGetter(QuestDef::description),
                    opt("scope", Enums.QuestScope.CODEC, Enums.QuestScope.PLAYER)
                            .forGetter(QuestDef::scope),
                    opt("giver", Primitives.ID).forGetter(QuestDef::giver),
                    opt("sequential", Codec.BOOL, true).forGetter(QuestDef::sequential),
                    req("objectives", IndexedListCodec.of(OBJECTIVE_CODEC, 1, 64))
                            .forGetter(QuestDef::objectives),
                    opt("rewards", IndexedListCodec.of(REWARD_CODEC), List.<Reward>of())
                            .forGetter(QuestDef::rewards),
                    opt("onComplete", ACTIONS, List.<Action>of()).forGetter(QuestDef::onComplete),
                    opt("onFail", ACTIONS, List.<Action>of()).forGetter(QuestDef::onFail),
                    opt("next", Primitives.ID).forGetter(QuestDef::next),
                    opt("failIf", ExprCodec.CODEC).forGetter(QuestDef::failIf))
            .apply(i, QuestDef::new)));
}
