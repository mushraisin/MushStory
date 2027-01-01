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
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;

/**
 * Something an author draws on the screen of the player (D236, DATA_FORMAT §9e): a hotbar, an inventory, a window with
 * buttons.
 *
 * @param window it takes the mouse and is closed; else it is there while one plays
 * @param always it is there by itself, without an action of a story
 * @param key opens and closes it; {@link #INVENTORY}: in place of the inventory
 * @param require it is seen only while this is so
 * @param hides what of the game is not drawn meanwhile
 * @param dim how dark the world behind a window is
 */
public record PanelDef(
        Optional<String> name,
        boolean window,
        boolean always,
        Optional<String> key,
        Optional<Expr> require,
        List<Hides> hides,
        double dim,
        List<Part> parts) {
    /** Whatever key the player opens the inventory with. */
    public static final String INVENTORY = "inventory";

    public static final Codec<String> KEY =
            Primitives.pattern(Pattern.compile("[a-z0-9][a-z0-9_.]{0,23}"), "name of a key ([a-z0-9_.])");

    public enum Hides {
        HOTBAR("hotbar"),
        HEALTH("health"),
        FOOD("food"),
        ARMOR("armor"),
        AIR("air"),
        XP("xp"),
        CROSSHAIR("crosshair"),
        EFFECTS("effects");

        public final String id;

        Hides(String id) {
            this.id = id;
        }

        static final Codec<Hides> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Kind {
        TEXT("text"),
        BAR("bar"),
        /** A row of the same picture, as hearts. */
        ROW("row"),
        PICTURE("picture"),
        ITEM("item"),
        /** A place of the inventory of the player. */
        SLOT("slot"),
        BUTTON("button"),
        BOX("box");

        public final String id;

        Kind(String id) {
            this.id = id;
        }

        static final Codec<Kind> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** The edge or the corner of the screen it keeps to. */
    public enum Side {
        TOP_LEFT("top_left", 0, 0),
        TOP("top", 0.5, 0),
        TOP_RIGHT("top_right", 1, 0),
        LEFT("left", 0, 0.5),
        MIDDLE("middle", 0.5, 0.5),
        RIGHT("right", 1, 0.5),
        BOTTOM_LEFT("bottom_left", 0, 1),
        BOTTOM("bottom", 0.5, 1),
        BOTTOM_RIGHT("bottom_right", 1, 1);

        public final String id;
        public final double x, y;

        Side(String id, double x, double y) {
            this.id = id;
            this.x = x;
            this.y = y;
        }

        static final Codec<Side> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Way {
        RIGHT("right"),
        LEFT("left"),
        UP("up"),
        DOWN("down");

        public final String id;

        Way(String id) {
            this.id = id;
        }

        static final Codec<Way> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What the client knows of its player without asking. */
    public static final Set<String> OWN = Set.of("health", "food", "armor", "air", "xp", "level", "items", "chosen");
    /** What it is told. */
    public static final Set<String> TOLD = Set.of("purse", "fear", "hour", "day");

    /**
     * @param at so far from its side, in points of the interface
     * @param of whose number it shows: one of {@link #OWN}, {@link #TOLD} or a variable
     * @param most the number a full bar stands for; 0: as the thing itself says
     * @param color of the words or of what is full
     * @param back of what is empty, or behind it
     * @param look a part of the style of the game part, instead of a colour
     * @param item what an item or a row shows, or what is counted
     * @param slot of the inventory: 0-8 at hand, 9-35 in the bag, 36-39 armour from the boots, 40 the other hand, -1 in the hand
     * @param actions what a click does in a window
     */
    public record Part(
            Kind kind,
            Side side,
            List<Integer> at,
            List<Integer> size,
            Optional<String> text,
            Optional<String> of,
            double most,
            Optional<Integer> color,
            Optional<Integer> back,
            String look,
            Way way,
            Optional<ResourceLocation> picture,
            Optional<ResourceLocation> item,
            int slot,
            Optional<Expr> require,
            List<Action> actions) {
        public int width() {
            return size.get(0);
        }

        public int height() {
            return size.get(1);
        }

        /** Where it begins on a screen that is so wide. */
        public int left(int screen) {
            return (int) Math.round((screen - width()) * side.x) + at.get(0);
        }

        public int top(int screen) {
            return (int) Math.round((screen - height()) * side.y) + at.get(1);
        }

        public boolean variable() {
            return of.filter(o -> o.indexOf(':') > 0).isPresent();
        }
    }

    private static Codec<List<Integer>> pair(int low, int high) {
        return Primitives.intRange(low, high).listOf(2, 2);
    }

    /** What a part can look like without a colour. */
    public static final String LOOKS = "none window panel inset button plate";

    private static final Codec<String> LOOK = Primitives.pattern(Pattern.compile(LOOKS.replace(' ', '|')), "look, one of " + LOOKS);

    private static final Codec<Part> PART = StrictCodec.of(RecordCodecBuilder.<Part>mapCodec(i -> i.group(
                    req("kind", Kind.CODEC).forGetter(Part::kind),
                    opt("side", Side.CODEC, Side.MIDDLE).forGetter(Part::side),
                    opt("at", pair(-4000, 4000), List.of(0, 0)).forGetter(Part::at),
                    opt("size", pair(1, 4000), List.of(18, 18)).forGetter(Part::size),
                    opt("text", Primitives.TEXT_KEY).forGetter(Part::text),
                    opt("of", Primitives.pattern(Pattern.compile("[a-z0-9_./-]+(:[a-z0-9_./-]+)?"), "source of a number")).forGetter(Part::of),
                    opt("most", Primitives.doubleRange(0, 1_000_000), 0.0).forGetter(Part::most),
                    opt("color", Primitives.COLOR_RGB).forGetter(Part::color),
                    opt("back", Primitives.COLOR_RGB).forGetter(Part::back),
                    opt("look", LOOK, "none").forGetter(Part::look),
                    opt("way", Way.CODEC, Way.RIGHT).forGetter(Part::way),
                    opt("picture", Primitives.ID).forGetter(Part::picture),
                    opt("item", Primitives.ID).forGetter(Part::item),
                    opt("slot", Primitives.intRange(-1, 40), 0).forGetter(Part::slot),
                    opt("require", ExprCodec.CODEC).forGetter(Part::require),
                    opt("actions", NESTED, List.<Action>of()).forGetter(Part::actions))
            .apply(i, Part::new)));

    public static final Codec<PanelDef> CODEC = StrictCodec.of(RecordCodecBuilder.<PanelDef>mapCodec(i -> i.group(
                    opt("name", Primitives.TEXT_KEY).forGetter(PanelDef::name),
                    opt("window", Codec.BOOL, false).forGetter(PanelDef::window),
                    opt("always", Codec.BOOL, false).forGetter(PanelDef::always),
                    opt("key", KEY).forGetter(PanelDef::key),
                    opt("require", ExprCodec.CODEC).forGetter(PanelDef::require),
                    opt("hides", IndexedListCodec.of(Hides.CODEC, 0, 8), List.<Hides>of()).forGetter(PanelDef::hides),
                    opt("dim", Primitives.doubleRange(0, 1), 0.5).forGetter(PanelDef::dim),
                    req("parts", IndexedListCodec.of(PART, 0, 128)).forGetter(PanelDef::parts))
            .apply(i, PanelDef::new)));
}
