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
 * Something in the hand gives light and runs down (D111). What is left out is as usual for the thing.
 *
 * @param item any thing; the lights of the mod work without an action too
 * @param minutes how long one filling lasts, 0: for ever
 * @param fuel what it is filled with; a thing without fuel is used up itself
 * @param reach how many blocks it lights
 * @param empty each time it has run down
 */
public record Handlight(
        boolean on,
        ResourceLocation item,
        Optional<Shape> shape,
        Optional<Double> minutes,
        Optional<ResourceLocation> fuel,
        Optional<Double> reach,
        Optional<Integer> color,
        Optional<Weak> weak,
        List<Action> empty)
        implements Own {
    public enum Shape {
        /** A cone to where the player looks. */
        BEAM("beam"),
        /** To all sides. */
        ROUND("round");

        public static final Codec<Shape> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Shape(String id) {
            this.id = id;
        }
    }

    /** What is wrong with it. */
    public enum Weak {
        NOTHING("nothing"),
        /** It fails when little is left; blows bring it back. */
        CONTACT("contact"),
        /** It goes out when the player runs. */
        WIND("wind");

        public static final Codec<Weak> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Weak(String id) {
            this.id = id;
        }
    }

    /** A light with nothing left out. */
    public record Full(
            Shape shape, double minutes, Optional<ResourceLocation> fuel, double reach, int color, Weak weak) {}

    private static final Full OTHER = new Full(Shape.ROUND, 5, Optional.empty(), 11, 0xFFB45E, Weak.NOTHING);

    /** The lights of the mod. */
    public static final Map<ResourceLocation, Full> USUAL = Map.of(
            id("flashlight"), new Full(Shape.BEAM, 6, Optional.of(id("battery")), 26, 0xFFF0D2, Weak.CONTACT),
            id("oil_lamp"), new Full(Shape.ROUND, 10, Optional.of(id("oil")), 13, 0xFFB45A, Weak.NOTHING),
            id("candle"), new Full(Shape.ROUND, 8, Optional.empty(), 8, 0xFFA244, Weak.WIND));

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mce", path);
    }

    public static Handlight usual(ResourceLocation item) {
        return new Handlight(
                true,
                item,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of());
    }

    /** Something that gives light as a block and hangs on a belt: it does not burn down (D154). */
    public static Handlight hung(ResourceLocation item, int light) {
        boolean soul = item.getPath().contains("soul"), red = item.getPath().contains("redstone");
        return new Handlight(
                true,
                item,
                Optional.of(Shape.ROUND),
                Optional.of(0.0),
                Optional.empty(),
                Optional.of(2 + light * 0.7),
                Optional.of(soul ? 0x6FE0E8 : red ? 0xFF5A3C : 0xFFB45E),
                Optional.of(Weak.NOTHING),
                List.of());
    }

    public Full full() {
        Full u = USUAL.getOrDefault(item, OTHER);
        return new Full(
                shape.orElse(u.shape),
                minutes.orElse(u.minutes),
                fuel.or(() -> u.fuel),
                reach.orElse(u.reach),
                color.orElse(u.color),
                weak.orElse(u.weak));
    }

    @Override
    public String type() {
        return "handlight";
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
        s.actions("empty", empty);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "handlight",
                RecordCodecBuilder.<Handlight>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Handlight::on),
                                req("item", Primitives.ID).forGetter(Handlight::item),
                                opt("shape", Shape.CODEC).forGetter(Handlight::shape),
                                opt("minutes", Primitives.doubleRange(0, 600)).forGetter(Handlight::minutes),
                                opt("fuel", Primitives.ID).forGetter(Handlight::fuel),
                                opt("reach", Primitives.doubleRange(2, 48)).forGetter(Handlight::reach),
                                opt("color", Primitives.COLOR_RGB).forGetter(Handlight::color),
                                opt("weak", Weak.CODEC).forGetter(Handlight::weak),
                                opt("empty", KitCodecs.NESTED, List.<Action>of())
                                        .forGetter(Handlight::empty))
                        .apply(i, Handlight::new)));
    }
}
