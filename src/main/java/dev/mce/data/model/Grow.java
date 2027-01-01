package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** The player grows (D109): memories of what they did are put into skills like coloured glass. */
public sealed interface Grow extends Own {
    /** What a gift can be besides an attribute of the game or of a mod. */
    List<String> GIFTS = List.of(
            "health",
            "armor",
            "speed",
            "jump",
            "power",
            "mining",
            "reach",
            "fall",
            "breath",
            "quiet",
            "focus",
            "fear",
            "hunger",
            "mend",
            "climb",
            "recover",
            "care",
            "dressing",
            "bag",
            "slot",
            "light",
            "trade",
            "strike",
            "knock",
            "push",
            "far",
            "sneak",
            "swim",
            "step",
            "burn",
            "luck",
            "crit",
            "rage",
            "back",
            "arrow",
            "leech",
            "second",
            "ward",
            "yield",
            "learn");

    /**
     * What a memory is about.
     *
     * @param item its sign
     */
    record Kind(String id, String name, int color, ResourceLocation item) {
        static final Codec<Kind> CODEC = StrictCodec.of(RecordCodecBuilder.<Kind>mapCodec(i -> i.group(
                        req("id", Primitives.LOCAL).forGetter(Kind::id),
                        req("name", Primitives.TEXT_KEY).forGetter(Kind::name),
                        opt("color", Primitives.COLOR_RGB, 0x7AA2FF).forGetter(Kind::color),
                        opt("item", Primitives.ID, ResourceLocation.withDefaultNamespace("amethyst_shard"))
                                .forGetter(Kind::item))
                .apply(i, Kind::new)));
    }

    /**
     * What one memory in a skill gives.
     *
     * @param kind only one of this kind; without it any
     * @param with only together with a memory of this kind in the same skill, and only once; the same kind: two of it
     * @param what one of {@link #GIFTS} or an attribute
     */
    record Gift(Optional<String> kind, Optional<String> with, String what, double much) {
        static final Codec<Gift> CODEC = StrictCodec.of(RecordCodecBuilder.<Gift>mapCodec(i -> i.group(
                        opt("kind", Primitives.LOCAL).forGetter(Gift::kind),
                        opt("with", Primitives.LOCAL).forGetter(Gift::with),
                        req("what", Codec.STRING).forGetter(Gift::what),
                        opt("much", Primitives.doubleRange(-1000, 1000), 10.0).forGetter(Gift::much))
                .apply(i, Gift::new)));
    }

    /**
     * One skill.
     *
     * @param holds how many memories go into it
     * @param then when the first one is in it
     * @param item its sign in the look {@code own}
     * @param at where it stands there: parts of the picture from 0 to 1, across and down
     */
    record Skill(
            String id,
            String name,
            Optional<String> about,
            int holds,
            List<Gift> gives,
            List<Action> then,
            Optional<ResourceLocation> item,
            Optional<List<Double>> at) {
        static final Codec<Skill> CODEC = StrictCodec.of(RecordCodecBuilder.<Skill>mapCodec(i -> i.group(
                        req("id", Primitives.LOCAL).forGetter(Skill::id),
                        req("name", Primitives.TEXT_KEY).forGetter(Skill::name),
                        opt("about", Primitives.TEXT_KEY).forGetter(Skill::about),
                        opt("holds", Primitives.intRange(1, 3), 2).forGetter(Skill::holds),
                        opt("gives", IndexedListCodec.of(Gift.CODEC, 0, 16), List.<Gift>of())
                                .forGetter(Skill::gives),
                        opt("then", Reel.NESTED, List.<Action>of()).forGetter(Skill::then),
                        opt("item", Primitives.ID).forGetter(Skill::item),
                        opt("at", IndexedListCodec.of(Primitives.doubleRange(0, 1), 2, 2)).forGetter(Skill::at))
                .apply(i, Skill::new)));
    }

    /** Where the player may change something. */
    enum Where {
        /** At the block of the mod that is made for it (D177). */
        PLACE("place"),
        /** Also at a lit campfire, and at a camp. */
        FIRE("fire"),
        /** Only when the story opens it. */
        STORY("story");

        public final String id;

        Where(String id) {
            this.id = id;
        }

        static final Codec<Where> CODEC =
                Primitives.enumOf(values(), o -> o.id, java.util.Map.of("always", PLACE));
    }

    /**
     * Which skills there are.
     *
     * @param look the picture they are in: a wing, a window, a jug, or a picture of the author (own)
     * @param figure how the player stands beside the wing: turned away, facing it, not at all
     * @param kinds without them courage, kindness and loss
     * @param skills without them those of the mod
     * @param keep a memory cannot be taken out again
     * @param earn also what the player does in the game becomes memories
     * @param fades after so many minutes of play a memory is gone, one of the story three times later; 0: never
     * @param deeds what becomes a memory; without them those of the mod
     */
    /** @param others the skills also help while the player plays another character; else they rest and cannot be opened (D259) */
    record Skills(
            boolean on,
            String look,
            String figure,
            Where where,
            boolean keep,
            boolean earn,
            int fades,
            boolean others,
            List<Kind> kinds,
            List<Skill> skills,
            List<Deed> deeds)
            implements Grow {
        public static final int FADES = 90;

        public static Skills usual(Where where) {
            return new Skills(true, "wing", "facing", where, false, true, FADES, false, List.of(), List.of(), List.of());
        }

        public String type() {
            return "growth";
        }

        /** With all that the author has left to the mod. */
        public Skills whole() {
            return new Skills(
                    on,
                    look,
                    figure,
                    where,
                    keep,
                    earn,
                    fades,
                    others,
                    kinds.isEmpty() ? GrowUsual.KINDS : kinds,
                    skills.isEmpty() ? GrowUsual.SKILLS : skills,
                    !earn ? List.of() : deeds.isEmpty() ? usualDeeds() : deeds);
        }

        /** A story with other kinds of memories does not know those of the mod. */
        private List<Deed> usualDeeds() {
            return Deed.USUAL.stream()
                    .filter(d -> kinds.isEmpty() || kinds.stream().anyMatch(k -> k.id.equals(d.kind())))
                    .toList();
        }

        @Override
        public void look(Seen s) {
            for (int i = 0; i < kinds.size(); i++) {
                s.text("kinds[" + i + "].name", kinds.get(i).name);
                s.item("kinds[" + i + "].item", kinds.get(i).item);
            }
            for (int i = 0; i < skills.size(); i++) {
                Skill k = skills.get(i);
                String at = "skills[" + i + "].";
                s.text(at + "name", k.name);
                k.about.ifPresent(t -> s.text(at + "about", t));
                k.item.ifPresent(x -> s.item(at + "item", x));
                for (int n = 0; n < k.gives.size(); n++) {
                    Gift g = k.gives.get(n);
                    if (!GIFTS.contains(g.what) && !g.what.contains(":"))
                        s.error(at + "gives[" + n + "].what", "invalid_value", "one of " + GIFTS + " or an attribute");
                    g.kind.ifPresent(x -> known(s, x, at + "gives", "kind"));
                    g.with.ifPresent(x -> known(s, x, at + "gives", "with"));
                }
                s.actions(at + "then", k.then);
            }
            for (int i = 0; i < deeds.size(); i++) {
                s.text("deeds[" + i + "].name", deeds.get(i).name());
                known(s, deeds.get(i).kind(), "deeds[" + i + "]", "kind");
            }
        }

        private void known(Seen s, String kind, String at, String key) {
            if (whole().kinds.stream().noneMatch(x -> x.id.equals(kind)))
                s.error(at + "." + key, "unknown_kind", "no such kind of memories here: " + kind);
        }
    }

    /** The player looks at their skills now, wherever they are. */
    record Open(List<Action> then) implements Grow {
        public String type() {
            return "growth_open";
        }

        @Override
        public void look(Seen s) {
            s.actions("then", then);
        }
    }

    /**
     * A moth brings a memory: the player has to touch it.
     *
     * @param text of the memory
     * @param anchor where it waits; without one it comes near the player, and leaves if nobody goes after it
     * @param hops how many times it flies on before it can be touched
     * @param lasts as that of {@link Reel.Moment}
     */
    record Find(String text, String kind, Optional<String> anchor, int hops, Optional<Integer> lasts, List<Action> then)
            implements Grow {
        public String type() {
            return "memory_moth";
        }

        @Override
        public String name() {
            return text;
        }

        @Override
        public void look(Seen s) {
            s.text("text", text);
            s.actions("then", then);
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "growth",
                        RecordCodecBuilder.<Skills>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Skills::on),
                                        opt("look", Primitives.LOCAL, "wing").forGetter(Skills::look),
                                        opt("figure", Primitives.LOCAL, "facing").forGetter(Skills::figure),
                                        opt("where", Where.CODEC, Where.PLACE).forGetter(Skills::where),
                                        opt("keep", Codec.BOOL, false).forGetter(Skills::keep),
                                        opt("earn", Codec.BOOL, true).forGetter(Skills::earn),
                                        opt("fades", Primitives.intRange(0, 10000), Skills.FADES)
                                                .forGetter(Skills::fades),
                                        opt("others", Codec.BOOL, false).forGetter(Skills::others),
                                        opt("kinds", IndexedListCodec.of(Kind.CODEC, 0, 5), List.<Kind>of())
                                                .forGetter(Skills::kinds),
                                        opt("skills", IndexedListCodec.of(Skill.CODEC, 0, 8), List.<Skill>of())
                                                .forGetter(Skills::skills),
                                        opt("deeds", IndexedListCodec.of(Deed.CODEC, 0, 40), List.<Deed>of())
                                                .forGetter(Skills::deeds))
                                .apply(i, Skills::new)))
                .add(
                        "memory_moth",
                        RecordCodecBuilder.<Find>mapCodec(i -> i.group(
                                        req("text", Primitives.TEXT_KEY).forGetter(Find::text),
                                        opt("kind", Primitives.LOCAL, "wonder").forGetter(Find::kind),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Find::anchor),
                                        opt("hops", Primitives.intRange(0, 8), 0)
                                                .forGetter(Find::hops),
                                        opt("lasts", Primitives.intRange(0, 10000))
                                                .forGetter(Find::lasts),
                                        opt("then", Reel.NESTED, List.<Action>of())
                                                .forGetter(Find::then))
                                .apply(i, Find::new)))
                .add(
                        "growth_open",
                        RecordCodecBuilder.<Open>mapCodec(i -> i.group(opt("then", Reel.NESTED, List.<Action>of())
                                        .forGetter(Open::then))
                                .apply(i, Open::new)));
    }
}
