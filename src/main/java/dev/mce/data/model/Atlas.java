package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** The map of a story and the ways between its places (D106). */
public sealed interface Atlas extends Own {
    /** What it looks like. */
    enum Look {
        /** The land stands in mist, one light goes over it. */
        MIST("mist"),
        /** A small copy of the land on a table. */
        TABLE("table"),
        /** Drawn with ink. */
        PAPER("paper"),
        /** Lines of light in the dark. */
        NIGHT("night");

        public final String id;

        Look(String id) {
            this.id = id;
        }

        public static final Codec<Look> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** From where one may go. */
    enum From {
        ANYWHERE("anywhere"),
        PLACES("places"),
        /** The map only shows. */
        NEVER("never");

        public final String id;

        From(String id) {
            this.id = id;
        }

        public static final Codec<From> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /**
     * Something on the map.
     *
     * @param icon a block or an item that stands there; without it a lantern
     * @param known seen from the beginning, not only when the player has been there
     * @param travel whether one can go there by the map
     * @param near found when the player is as near as that
     * @param require is there only when this is so
     * @param found runs when the player finds it on foot
     * @param then runs when the player has come by the map
     */
    record Place(
            String id,
            String name,
            Optional<String> about,
            Optional<V3> pos,
            Optional<String> anchor,
            Optional<ResourceLocation> icon,
            boolean known,
            boolean travel,
            double near,
            Optional<Expr> require,
            List<Action> found,
            List<Action> then) {
        static final Codec<Place> CODEC = StrictCodec.of(RecordCodecBuilder.<Place>mapCodec(i -> i.group(
                        req("id", Primitives.LOCAL).forGetter(Place::id),
                        req("name", Primitives.TEXT_KEY).forGetter(Place::name),
                        opt("about", Primitives.TEXT_KEY).forGetter(Place::about),
                        opt("pos", V3.CODEC).forGetter(Place::pos),
                        opt("anchor", Primitives.ANCHOR).forGetter(Place::anchor),
                        opt("icon", Primitives.ID).forGetter(Place::icon),
                        opt("known", Codec.BOOL, false).forGetter(Place::known),
                        opt("travel", Codec.BOOL, true).forGetter(Place::travel),
                        opt("near", Primitives.doubleRange(1, 500), 24.0).forGetter(Place::near),
                        opt("require", ExprCodec.CODEC).forGetter(Place::require),
                        opt("found", NESTED, List.<Action>of()).forGetter(Place::found),
                        opt("then", NESTED, List.<Action>of()).forGetter(Place::then))
                .apply(i, Place::new)));
    }

    /**
     * The player has a map.
     *
     * @param size how many blocks of the world it shows from side to side; 0: all the player has seen
     * @param open the whole land is seen at once, not only where the player has been
     * @param time a way takes as long as it would on foot
     * @param show it opens at once
     */
    record Chart(
            boolean on,
            String map,
            Look look,
            List<Place> places,
            From from,
            int size,
            boolean open,
            boolean time,
            boolean show)
            implements Atlas {
        public String type() {
            return "map";
        }

        /** Without it there would be that of the world again. */
        @Override
        public boolean stays() {
            return map.equals("map");
        }

        /** It is of no story: it shows the land around the player, wherever they go. */
        public boolean roams() {
            return places.isEmpty() && size > 0 && !open;
        }

        /** All land the player has seen is on it; an author who gives a size wants only so much (D139). */
        public boolean whole() {
            return roams() || size == 0 && !open;
        }

        @Override
        public String name() {
            return map;
        }

        @Override
        public void look(Seen s) {
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < places.size(); i++) {
                Place p = places.get(i);
                String at = "places[" + i + "].";
                s.text(at + "name", p.name);
                p.about.ifPresent(a -> s.text(at + "about", a));
                p.icon.ifPresent(x -> s.item(at + "icon", x));
                s.actions(at + "found", p.found);
                s.actions(at + "then", p.then);
                if (!ids.add(p.id)) s.error(at + "id", "twice", "another place has the same id");
            }
        }
    }

    /**
     * Somebody has told the player about a place, or it is no longer to be found.
     *
     * @param show the map opens there
     */
    record Mark(String map, String place, boolean known, boolean show) implements Atlas {
        public String type() {
            return "map_place";
        }

        @Override
        public String name() {
            return map + ":" + place;
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "map",
                        RecordCodecBuilder.<Chart>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Chart::on),
                                        opt("map", Primitives.LOCAL, "map").forGetter(Chart::map),
                                        opt("look", Look.CODEC, Look.MIST).forGetter(Chart::look),
                                        opt("places", IndexedListCodec.of(Place.CODEC, 0, 64), List.<Place>of())
                                                .forGetter(Chart::places),
                                        opt("from", From.CODEC, From.ANYWHERE).forGetter(Chart::from),
                                        opt("size", Primitives.intRange(0, 4096), 0)
                                                .forGetter(Chart::size),
                                        opt("open", Codec.BOOL, false).forGetter(Chart::open),
                                        opt("time", Codec.BOOL, true).forGetter(Chart::time),
                                        opt("show", Codec.BOOL, false).forGetter(Chart::show))
                                .apply(i, Chart::new)))
                .add(
                        "map_place",
                        RecordCodecBuilder.<Mark>mapCodec(i -> i.group(
                                        opt("map", Primitives.LOCAL, "map").forGetter(Mark::map),
                                        req("place", Primitives.LOCAL).forGetter(Mark::place),
                                        opt("known", Codec.BOOL, true).forGetter(Mark::known),
                                        opt("show", Codec.BOOL, false).forGetter(Mark::show))
                                .apply(i, Mark::new)));
    }
}
