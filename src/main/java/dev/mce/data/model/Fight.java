package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A fight with a character who stands in the world (D79): what they do, and how that changes as they grow weaker.
 *
 * @param room how far from the place of the character the fight goes on
 * @param item what they hold
 * @param look what shows how strong they still are
 * @param won what happens when they fall
 * @param lost what happens each time the player has died; the fight begins anew when they come back
 */
public record Fight(
        ResourceLocation npc,
        Optional<String> name,
        int health,
        float damage,
        double speed,
        double room,
        Optional<ResourceLocation> item,
        Enums.BossLook look,
        List<Phase> phases,
        List<Action> won,
        List<Action> lost) {

    /** The ways to hit. Each is shown on the ground before it comes. */
    public enum Blow {
        /** Before them, near. */
        STRIKE("strike", 16),
        /** All around them, near. */
        SPIN("spin", 22),
        /** They jump to where the player stands. */
        LEAP("leap", 26),
        /** They run through a straight lane. */
        CHARGE("charge", 24),
        /** A ring runs over the ground: jump over it. */
        WAVE("wave", 24),
        /** Something falls from above in several places. */
        RAIN("rain", 30),
        /** Helpers come. */
        CALL("call", 30);

        public final String id;
        public final int ready;

        Blow(String id, int ready) {
            this.id = id;
            this.ready = ready;
        }

        public static final Codec<Blow> CODEC = Primitives.enumOf(values(), b -> b.id);
    }

    /**
     * @param power a part of the damage of the fight
     * @param ready how long it is shown before it comes; 0 is as usual
     * @param count how many fall or come
     * @param entity who comes to help
     */
    public record Move(
            Blow kind,
            float power,
            int ready,
            int count,
            ResourceLocation entity,
            Optional<ResourceLocation> anim,
            Optional<ResourceLocation> effect) {
        static final Codec<Move> CODEC = RecordCodecBuilder.create(i -> i.group(
                        req("kind", Blow.CODEC).forGetter(Move::kind),
                        opt("power", Primitives.floatRange(0f, 10f), 1f).forGetter(Move::power),
                        opt("ready", Primitives.intRange(0, 200), 0).forGetter(Move::ready),
                        opt("count", Primitives.intRange(1, 12), 3).forGetter(Move::count),
                        opt("entity", Primitives.ID, ResourceLocation.withDefaultNamespace("zombie"))
                                .forGetter(Move::entity),
                        opt("anim", Primitives.ID).forGetter(Move::anim),
                        opt("effect", Primitives.ID).forGetter(Move::effect))
                .apply(i, Move::new));

        public int readyTicks() {
            return ready > 0 ? ready : kind.ready;
        }
    }

    /**
     * @param below it begins when so many percent of the health are left
     * @param pause ticks between two moves
     */
    public record Phase(int below, Optional<String> title, int pause, List<Move> moves, List<Action> actions) {
        static final Codec<Phase> CODEC = RecordCodecBuilder.create(i -> i.group(
                        opt("below", Primitives.intRange(1, 100), 100).forGetter(Phase::below),
                        opt("title", Primitives.TEXT_KEY).forGetter(Phase::title),
                        opt("pause", Primitives.intRange(0, 400), 30).forGetter(Phase::pause),
                        req("moves", IndexedListCodec.of(Move.CODEC, 1, 16)).forGetter(Phase::moves),
                        opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Phase::actions))
                .apply(i, Phase::new));
    }

    static final MapCodec<Fight> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    req("npc", Primitives.ID).forGetter(Fight::npc),
                    opt("name", Primitives.TEXT_KEY).forGetter(Fight::name),
                    opt("health", Primitives.intRange(1, 10000), 100).forGetter(Fight::health),
                    opt("damage", Primitives.floatRange(0f, 100f), 5f).forGetter(Fight::damage),
                    opt("speed", Primitives.doubleRange(0.1, 4), 1.2).forGetter(Fight::speed),
                    opt("room", Primitives.doubleRange(4, 64), 18.0).forGetter(Fight::room),
                    opt("item", Primitives.ID).forGetter(Fight::item),
                    opt("look", Enums.BossLook.CODEC, Enums.BossLook.BLADE).forGetter(Fight::look),
                    req("phases", IndexedListCodec.of(Phase.CODEC, 1, 8)).forGetter(Fight::phases),
                    opt("won", KitCodecs.NESTED, List.<Action>of()).forGetter(Fight::won),
                    opt("lost", KitCodecs.NESTED, List.<Action>of()).forGetter(Fight::lost))
            .apply(i, Fight::new));

    /** The phase after this one begins at this part of the health, 0 when it is the last. */
    public float next(int phase) {
        return phase + 1 < phases.size() ? phases.get(phase + 1).below() / 100f : 0;
    }

    void seen(Play.Seen s) {
        s.npc("npc", npc);
        name.ifPresent(t -> s.text("name", t));
        item.ifPresent(i -> s.item("item", i));
        int before = 101;
        for (int i = 0; i < phases.size(); i++) {
            Phase f = phases.get(i);
            String at = "phases[" + i + "].";
            f.title().ifPresent(t -> s.text(at + "title", t));
            s.actions(at + "do", f.actions());
            for (int j = 0; j < f.moves().size(); j++) {
                String to = at + "moves[" + j + "].";
                f.moves().get(j).anim().ifPresent(a -> s.anim(to + "anim", a));
                f.moves().get(j).effect().ifPresent(e -> s.effect(to + "effect", e));
            }
            if (i > 0 && f.below() >= Math.min(before, 100))
                s.error(at + "below", "boss_phase", "a phase must begin with less health than the one before it");
            before = f.below();
        }
        s.actions("won", won);
        s.actions("lost", lost);
    }
}
