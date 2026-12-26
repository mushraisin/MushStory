package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A thing one looks through (D115): it is held before the eyes and shows what is not seen without it. Any item can be
 * one; those of the mod work without a story too.
 *
 * @param minutes how long it works, 0 is without end
 * @param fuel what it is filled with
 * @param reach how many blocks it shows
 * @param hidden who and what is seen only through it
 * @param empty each time it has run down
 */
public record Lens(
        boolean on,
        ResourceLocation item,
        Optional<Shows> shows,
        Optional<Body> body,
        Optional<Integer> color,
        Optional<Double> minutes,
        Optional<ResourceLocation> fuel,
        Optional<Double> reach,
        List<Hidden> hidden,
        List<Action> empty)
        implements Own {
    public enum Shows {
        /** Dark places. */
        NIGHT("night"),
        /** A pale world with those who are hidden in it. */
        SPIRITS("spirits"),
        /** Whoever lives, through walls too. */
        LIVING("living");

        public static final Codec<Shows> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Shows(String id) {
            this.id = id;
        }
    }

    /** What it looks like from behind. */
    public enum Body {
        CAMCORDER("camcorder"),
        SPIRIT("spirit"),
        SCANNER("scanner"),
        /** A round glass without anything. */
        NONE("none");

        public static final Codec<Body> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Body(String id) {
            this.id = id;
        }
    }

    /**
     * Somebody who is seen only through it, or words on a wall.
     *
     * @param pos beside the anchor: a character comes to stand there, words are on the wall ahead
     * @param size how high a letter is, in blocks
     * @param actions when the player has first seen it
     */
    public record Hidden(
            Optional<ResourceLocation> npc,
            Optional<String> text,
            Optional<String> anchor,
            V3 pos,
            double size,
            Optional<Integer> color,
            List<Action> actions) {
        static final Codec<Hidden> CODEC = RecordCodecBuilder.create(i -> i.group(
                        opt("npc", Primitives.ID).forGetter(Hidden::npc),
                        opt("text", Codec.STRING).forGetter(Hidden::text),
                        opt("anchor", Primitives.ANCHOR).forGetter(Hidden::anchor),
                        opt("pos", V3.CODEC, V3.ZERO).forGetter(Hidden::pos),
                        opt("size", Primitives.doubleRange(0.1, 4), 0.5).forGetter(Hidden::size),
                        opt("color", Primitives.COLOR_RGB).forGetter(Hidden::color),
                        opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Hidden::actions))
                .apply(i, Hidden::new));
    }

    /** One with nothing left out. */
    public record Full(
            Shows shows, Body body, int color, double minutes, Optional<ResourceLocation> fuel, double reach) {}

    private static final Full OTHER = new Full(Shows.NIGHT, Body.NONE, 0xA8FF9C, 0, Optional.empty(), 18);

    /** Those of the mod. */
    public static final Map<ResourceLocation, Full> USUAL = Map.of(
            id("camcorder"), new Full(Shows.NIGHT, Body.CAMCORDER, 0x9CFF90, 8, Optional.of(id("battery")), 18),
            id("spirit_glass"), new Full(Shows.SPIRITS, Body.SPIRIT, 0xC4CEFF, 0, Optional.empty(), 24),
            id("scanner"), new Full(Shows.LIVING, Body.SCANNER, 0xFFA04A, 10, Optional.of(id("battery")), 28));

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mce", path);
    }

    public static Lens usual(ResourceLocation item) {
        return new Lens(
                true,
                item,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of(),
                List.of());
    }

    public Full full() {
        Full u = USUAL.getOrDefault(item, OTHER);
        return new Full(
                shows.orElse(u.shows),
                body.orElse(u.body),
                color.orElse(u.color),
                minutes.orElse(u.minutes),
                fuel.or(() -> u.fuel),
                reach.orElse(u.reach));
    }

    @Override
    public String type() {
        return "lens";
    }

    @Override
    public String name() {
        return item.toString();
    }

    @Override
    public boolean stays() {
        return true;
    }

    @Override
    public void look(Seen s) {
        s.item("item", item);
        fuel.ifPresent(f -> s.item("fuel", f));
        for (int i = 0; i < hidden.size(); i++) {
            Hidden h = hidden.get(i);
            String at = "hidden[" + i + "].";
            if (h.npc.isEmpty() && h.text.isEmpty()) s.error(at + "npc", "nobody", "a character or a text is needed");
            h.npc.ifPresent(n -> s.npc(at + "npc", n));
            h.text.ifPresent(t -> s.text(at + "text", t));
            s.actions(at + "do", h.actions);
        }
        s.actions("empty", empty);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "lens",
                RecordCodecBuilder.<Lens>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Lens::on),
                                req("item", Primitives.ID).forGetter(Lens::item),
                                opt("shows", Shows.CODEC).forGetter(Lens::shows),
                                opt("body", Body.CODEC).forGetter(Lens::body),
                                opt("color", Primitives.COLOR_RGB).forGetter(Lens::color),
                                opt("minutes", Primitives.doubleRange(0, 600)).forGetter(Lens::minutes),
                                opt("fuel", Primitives.ID).forGetter(Lens::fuel),
                                opt("reach", Primitives.doubleRange(2, 64)).forGetter(Lens::reach),
                                opt("hidden", Hidden.CODEC.listOf(), List.<Hidden>of())
                                        .forGetter(Lens::hidden),
                                opt("empty", KitCodecs.NESTED, List.<Action>of())
                                        .forGetter(Lens::empty))
                        .apply(i, Lens::new)));
    }
}
