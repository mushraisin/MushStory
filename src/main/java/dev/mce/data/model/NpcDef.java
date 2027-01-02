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
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** NPC definition (DATA_FORMAT §8). */
public record NpcDef(
        String name,
        int nameColor,
        Model model,
        Map<String, ResourceLocation> portraits,
        Enums.Nameplate nameplate,
        Optional<LookAt> lookAt,
        Optional<ResourceLocation> dialogue,
        Optional<Interaction> interaction,
        List<Bark> barks,
        Optional<Patrol> patrol,
        boolean invulnerable,
        boolean persistent,
        Optional<String> unknownName,
        boolean bubbles,
        Manner manner,
        Optional<Senses> senses,
        Optional<Expr> seenIf,
        Optional<Flight> flies,
        Optional<Lamp> light,
        Optional<ResourceLocation> aura,
        Optional<String> sign,
        List<Hour> day,
        List<React> reacts,
        Ties ties,
        List<Talk> talks,
        List<Outfit> looks,
        Optional<Gender> gender,
        Routine.Held held,
        Optional<Routine> routine,
        double speed,
        Doors doors) {

    /** Which doors and gates it opens on its way (D229). */
    public enum Doors {
        /** Those a hand opens. */
        USUAL("usual"),
        /** Iron ones, too. */
        ALL("all"),
        NONE("none");

        public final String id;

        Doors(String id) {
            this.id = id;
        }

        public static final Codec<Doors> CODEC = Primitives.enumOf(values(), d -> d.id);
    }

    /**
     * One of several talks of a character (D179); the first one that can begin now is taken.
     *
     * @param often {@link Often#ONCE}: not again once it has been heard
     * @param mark a sign over the head tells the player that there is something to say
     */
    public record Talk(ResourceLocation dialogue, Optional<Expr> require, Often often, boolean mark) {
        static final Codec<Talk> CODEC = StrictCodec.of(RecordCodecBuilder.<Talk>mapCodec(i -> i.group(
                        req("dialogue", Primitives.ID).forGetter(Talk::dialogue),
                        opt("require", ExprCodec.CODEC).forGetter(Talk::require),
                        opt("often", Often.CODEC, Often.ALWAYS).forGetter(Talk::often),
                        opt("mark", Codec.BOOL, false).forGetter(Talk::mark))
                .apply(i, Talk::new)));
    }

    /**
     * What a character looks like while something is so (D179); the first one that fits is taken, for each player.
     *
     * @param name what they are called then
     */
    public record Outfit(Expr require, Model model, Optional<String> name) {}

    private static final MapCodec<Routine.Held> HELD = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("mainhand", Primitives.ID).forGetter(Routine.Held::hand),
                    opt("offhand", Primitives.ID).forGetter(Routine.Held::offhand),
                    opt("wears", IndexedListCodec.of(Primitives.ID), List.<ResourceLocation>of())
                            .forGetter(Routine.Held::wears))
            .apply(i, Routine.Held::new));

    /** Some fields read as one: a codec group holds 16 at most. */
    private record Stay(
            boolean persistent,
            Optional<Expr> seenIf,
            Optional<Flight> flies,
            Optional<Lamp> light,
            Optional<ResourceLocation> aura,
            Optional<String> sign,
            List<Hour> day,
            List<React> reacts,
            Ties ties,
            List<Talk> talks,
            List<Outfit> looks,
            Optional<Gender> gender,
            Routine.Held held,
            Optional<Routine> routine,
            double speed,
            Doors doors) {
        static final MapCodec<Stay> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("persistent", Codec.BOOL, true).forGetter(Stay::persistent),
                        opt("seenIf", ExprCodec.CODEC).forGetter(Stay::seenIf),
                        opt("flies", Flight.CODEC).forGetter(Stay::flies),
                        opt("light", Lamp.CODEC).forGetter(Stay::light),
                        opt("aura", Primitives.ID).forGetter(Stay::aura),
                        opt("sign", Stars.CODEC).forGetter(Stay::sign),
                        opt("day", IndexedListCodec.of(Hour.CODEC), List.<Hour>of())
                                .forGetter(Stay::day),
                        opt("reacts", IndexedListCodec.of(React.CODEC), List.<React>of())
                                .forGetter(Stay::reacts),
                        opt("bond", Ties.CODEC, Ties.NONE).forGetter(Stay::ties),
                        opt("talks", IndexedListCodec.of(Talk.CODEC), List.<Talk>of())
                                .forGetter(Stay::talks),
                        opt("looks", IndexedListCodec.of(OUTFIT), List.<Outfit>of())
                                .forGetter(Stay::looks),
                        opt("gender", Gender.CODEC).forGetter(Stay::gender),
                        HELD.forGetter(Stay::held),
                        opt("routine", Routine.CODEC).forGetter(Stay::routine),
                        opt("speed", Primitives.doubleRange(LOWEST_SPEED, HIGHEST_SPEED), USUAL_SPEED)
                                .forGetter(Stay::speed),
                        opt("doors", Doors.CODEC, Doors.USUAL).forGetter(Stay::doors))
                .apply(i, Stay::new));
    }

    /** It keeps {@code height} blocks over the ground of its place and never quite stands still (D74). */
    public record Flight(double height, double sway) {
        public static final Codec<Flight> CODEC = StrictCodec.of(RecordCodecBuilder.<Flight>mapCodec(i -> i.group(
                        opt("height", Primitives.doubleRange(0, 32), 1.2).forGetter(Flight::height),
                        opt("sway", Primitives.doubleRange(0, 2), 0.25).forGetter(Flight::sway))
                .apply(i, Flight::new)));
    }

    public sealed interface Model {
        String kind();
    }

    public record PlayerModel(Optional<ResourceLocation> skin, boolean slim, FaceDef face, Figure figure, double height)
            implements Model {
        public String kind() {
            return "player";
        }
    }

    /** GeckoLib is mandatory (D5), so this model kind is always available. */
    public record GeoModel(
            ResourceLocation model,
            Optional<ResourceLocation> texture,
            Optional<ResourceLocation> animations,
            double scale,
            boolean glass)
            implements Model {
        public String kind() {
            return "geckolib";
        }
    }

    public static final Codec<Model> MODEL_CODEC = DispatchCodec.<Model>builder("kind", Model::kind)
            .add(
                    "player",
                    RecordCodecBuilder.<PlayerModel>mapCodec(i -> i.group(
                                    opt("skin", Primitives.ID).forGetter(PlayerModel::skin),
                                    opt("slim", Codec.BOOL, false).forGetter(PlayerModel::slim),
                                    opt("face", FaceDef.CODEC, FaceDef.USUAL).forGetter(PlayerModel::face),
                                    opt("bust", Figure.CODEC, Figure.USUAL).forGetter(PlayerModel::figure),
                                    opt("height", Codec.doubleRange(NpcDef.LOWEST, NpcDef.HIGHEST), NpcDef.TALL)
                                            .forGetter(PlayerModel::height))
                            .apply(i, PlayerModel::new)))
            .add(
                    "geckolib",
                    RecordCodecBuilder.<GeoModel>mapCodec(i -> i.group(
                                    req("model", Primitives.ID).forGetter(GeoModel::model),
                                    opt("texture", Primitives.ID).forGetter(GeoModel::texture),
                                    opt("animations", Primitives.ID).forGetter(GeoModel::animations),
                                    opt("scale", Primitives.doubleRange(0.05, 20), 1.0)
                                            .forGetter(GeoModel::scale),
                                    opt("glass", Codec.BOOL, false).forGetter(GeoModel::glass))
                            .apply(i, GeoModel::new)))
            .build();

    public record LookAt(double range, boolean headOnly) {
        public static final Codec<LookAt> CODEC = StrictCodec.of(RecordCodecBuilder.<LookAt>mapCodec(i -> i.group(
                        opt("range", Primitives.doubleRange(0.5, 64), 6.0).forGetter(LookAt::range),
                        opt("headOnly", Codec.BOOL, true).forGetter(LookAt::headOnly))
                .apply(i, LookAt::new)));
    }

    public record Interaction(String prompt, double range, Optional<Expr> require) {
        public static final Codec<Interaction> CODEC =
                StrictCodec.of(RecordCodecBuilder.<Interaction>mapCodec(i -> i.group(
                                req("prompt", Primitives.TEXT_KEY).forGetter(Interaction::prompt),
                                opt("range", Primitives.doubleRange(0.5, 16), 3.0)
                                        .forGetter(Interaction::range),
                                opt("require", ExprCodec.CODEC).forGetter(Interaction::require))
                        .apply(i, Interaction::new)));
    }

    public record Bark(
            String text, Optional<ResourceLocation> voice, int cooldown, Optional<Expr> require, double range) {
        public static final Codec<Bark> CODEC = StrictCodec.of(RecordCodecBuilder.<Bark>mapCodec(i -> i.group(
                        req("text", Primitives.TEXT_KEY).forGetter(Bark::text),
                        opt("voice", Primitives.ID).forGetter(Bark::voice),
                        opt("cooldown", Primitives.TICKS, 600).forGetter(Bark::cooldown),
                        opt("require", ExprCodec.CODEC).forGetter(Bark::require),
                        opt("range", Primitives.doubleRange(1, 64), 8.0).forGetter(Bark::range))
                .apply(i, Bark::new)));
    }

    public record Patrol(List<V3> points, boolean loop, double speed, int waitTicks) {
        public static final Codec<Patrol> CODEC = StrictCodec.of(RecordCodecBuilder.<Patrol>mapCodec(i -> i.group(
                        req("points", IndexedListCodec.of(V3.CODEC, 2, 256)).forGetter(Patrol::points),
                        opt("loop", Codec.BOOL, true).forGetter(Patrol::loop),
                        opt("speed", Primitives.doubleRange(0.05, 4), 0.6).forGetter(Patrol::speed),
                        opt("wait", Primitives.TICKS, 40).forGetter(Patrol::waitTicks))
                .apply(i, Patrol::new)));
    }

    private static final Codec<Outfit> OUTFIT = StrictCodec.of(RecordCodecBuilder.<Outfit>mapCodec(i -> i.group(
                    req("require", ExprCodec.CODEC).forGetter(Outfit::require),
                    req("model", MODEL_CODEC).forGetter(Outfit::model),
                    opt("name", Primitives.TEXT_KEY).forGetter(Outfit::name))
            .apply(i, Outfit::new)));

    public static final Codec<NpcDef> CODEC = StrictCodec.of(RecordCodecBuilder.<NpcDef>mapCodec(i -> i.group(
                    req("name", Primitives.TEXT_KEY).forGetter(NpcDef::name),
                    opt("nameColor", Primitives.COLOR_RGB, 0xFFFFFF).forGetter(NpcDef::nameColor),
                    req("model", MODEL_CODEC).forGetter(NpcDef::model),
                    opt(
                                    "portraits",
                                    Codec.unboundedMap(Primitives.LOCAL, Primitives.ID),
                                    Map.<String, ResourceLocation>of())
                            .forGetter(NpcDef::portraits),
                    opt("nameplate", Enums.Nameplate.CODEC, Enums.Nameplate.NEAR)
                            .forGetter(NpcDef::nameplate),
                    opt("lookAt", LookAt.CODEC).forGetter(NpcDef::lookAt),
                    opt("dialogue", Primitives.ID).forGetter(NpcDef::dialogue),
                    opt("interaction", Interaction.CODEC).forGetter(NpcDef::interaction),
                    opt("barks", IndexedListCodec.of(Bark.CODEC), List.<Bark>of())
                            .forGetter(NpcDef::barks),
                    opt("patrol", Patrol.CODEC).forGetter(NpcDef::patrol),
                    opt("invulnerable", Codec.BOOL, true).forGetter(NpcDef::invulnerable),
                    Stay.CODEC.forGetter(n -> new Stay(
                            n.persistent(),
                            n.seenIf(),
                            n.flies(),
                            n.light(),
                            n.aura(),
                            n.sign(),
                            n.day(),
                            n.reacts(),
                            n.ties(),
                            n.talks(),
                            n.looks(),
                            n.gender(),
                            n.held(),
                            n.routine(),
                            n.speed(),
                            n.doors())),
                    opt("unknownName", Primitives.TEXT_KEY).forGetter(NpcDef::unknownName),
                    opt("bubbles", Codec.BOOL, true).forGetter(NpcDef::bubbles),
                    Manner.NPC.forGetter(NpcDef::manner),
                    opt("senses", Senses.CODEC).forGetter(NpcDef::senses))
            .apply(
                    i,
                    (name,
                            color,
                            model,
                            portraits,
                            plate,
                            look,
                            dialogue,
                            talk,
                            barks,
                            patrol,
                            safe,
                            stay,
                            unknown,
                            bubbles,
                            manner,
                            senses) -> new NpcDef(
                            name,
                            color,
                            model,
                            portraits,
                            plate,
                            look,
                            dialogue,
                            talk,
                            barks,
                            patrol,
                            safe,
                            stay.persistent(),
                            unknown,
                            bubbles,
                            manner,
                            senses,
                            stay.seenIf(),
                            stay.flies(),
                            stay.light(),
                            stay.aura(),
                            stay.sign(),
                            stay.day(),
                            stay.reacts(),
                            stay.ties(),
                            stay.talks(),
                            stay.looks(),
                            stay.gender(),
                            stay.held(),
                            stay.routine(),
                            stay.speed(),
                            stay.doors()))));

    /** The same one, looking like this. */
    public NpcDef in(Outfit o) {
        return in(o.model(), o.name());
    }

    public NpcDef in(Model as, Optional<String> called) {
        return new NpcDef(
                called.orElse(name),
                nameColor,
                as,
                portraits,
                nameplate,
                lookAt,
                dialogue,
                interaction,
                barks,
                patrol,
                invulnerable,
                persistent,
                called.isPresent() ? Optional.empty() : unknownName,
                bubbles,
                manner,
                senses,
                seenIf,
                flies,
                light,
                aura,
                sign,
                day,
                reacts,
                ties,
                talks,
                looks,
                gender,
                held,
                routine,
                speed,
                doors);
    }

    /** Knows by itself where to go. */
    public boolean busy() {
        return !day.isEmpty() || patrol.isPresent() || routine.isPresent();
    }

    /** The form of the body they have now. */
    public Figure figure() {
        return model instanceof PlayerModel m ? m.figure() : Figure.USUAL;
    }

    /** How tall a player is, and how small and tall a character with such a body can be, in blocks. */
    public static final double TALL = 1.8, LOWEST = 1.1, HIGHEST = 2.5;

    /** How fast a character walks by default, how much slower and faster it may be, and the speed of steps. */
    public static final double BASE_SPEED = 0.3, USUAL_SPEED = 1, LOWEST_SPEED = 0.25, HIGHEST_SPEED = 3;

    /** How much larger than a player they are; a model of its own has its own size. */
    public float grown() {
        return model instanceof PlayerModel m ? (float) (m.height() / TALL) : 1;
    }

    /** How their lines without a voice are heard, see {@link LetterSound}. */
    public boolean high() {
        return gender.filter(Gender.FEMALE::equals).isPresent();
    }
}
