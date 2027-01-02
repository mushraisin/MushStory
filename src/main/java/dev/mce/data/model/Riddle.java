package dev.mce.data.model;

import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Riddles the player solves with their own hands (D86): beams and mirrors, a lock, a melody, a rune. */
public sealed interface Riddle extends Own {
    List<Action> solved();

    /** Those with their own window. */
    sealed interface Window extends Riddle {
        List<Action> lost();

        @Override
        default void look(Seen s) {
            s.actions("solved", solved());
            s.actions("lost", lost());
        }
    }

    /**
     * A beam goes from its source; the player turns mirrors until every crystal shines.
     *
     * @param name several at once
     */
    record Beams(
            boolean on,
            String name,
            Optional<String> anchor,
            Spot from,
            List<Spot> mirrors,
            List<Crystal> crystals,
            int color,
            List<Action> solved)
            implements Riddle {
        /** @param turn where it looks, in degrees as in the game */
        public record Spot(V3 pos, double turn) {}

        public record Crystal(V3 pos) {}

        public String type() {
            return "beams";
        }

        @Override
        public void look(Seen s) {
            s.actions("solved", solved);
        }
    }

    /**
     * A lock and a pick.
     *
     * @param level 1 easy, 5 very hard
     * @param picks how many may break
     * @param item what the player picks with; one is gone with each that breaks
     */
    record Lock(int level, int picks, Optional<ResourceLocation> item, List<Action> solved, List<Action> lost)
            implements Window {
        public String type() {
            return "lock";
        }

        @Override
        public void look(Seen s) {
            Window.super.look(s);
            item.ifPresent(i -> s.item("item", i));
        }
    }

    /**
     * Strings to repeat a melody on.
     *
     * @param notes the strings by their number, 1 to 8
     * @param pace ticks between two notes
     * @param tries 0 without an end
     */
    record Melody(List<Integer> notes, String sound, int pace, int tries, List<Action> solved, List<Action> lost)
            implements Window {
        public String type() {
            return "melody";
        }
    }

    /**
     * A thing of blocks whose shadow is a picture when it is turned right (D272).
     *
     * @param pictures one, or two: from the front and from the side; each is a name or a drawing, see {@link Shade}
     * @param block what it is made of
     * @param hint the picture is drawn on the wall with chalk
     */
    record Shadow(List<String> pictures, ResourceLocation block, boolean hint, List<Action> solved) implements Window {
        public static final ResourceLocation PLANKS = ResourceLocation.withDefaultNamespace("oak_planks");

        public String type() {
            return "shadow";
        }

        @Override
        public List<Action> lost() {
            return List.of();
        }
    }

    /**
     * A find is cleaned with a brush on a bench (D273).
     *
     * @param cover the block it lies under
     * @param tags what can be noticed on it
     */
    record Unearth(ResourceLocation item, ResourceLocation cover, List<Tag> tags, List<Action> solved) implements Window {
        public static final ResourceLocation DIRT = ResourceLocation.withDefaultNamespace("dirt");

        /** @param at a place on the find, 0 to 1 from the left and from the top */
        public record Tag(List<Double> at, Optional<String> text, List<Action> actions) {}

        public String type() {
            return "unearth";
        }

        @Override
        public List<Action> lost() {
            return List.of();
        }

        @Override
        public void look(Seen s) {
            Window.super.look(s);
            s.item("item", item);
            for (int i = 0; i < tags.size(); i++) {
                String at = "tags[" + i + "].";
                tags.get(i).text().ifPresent(t -> s.text(at + "text", t));
                s.actions(at + "do", tags.get(i).actions());
            }
        }
    }

    /**
     * A sign drawn with the mouse.
     *
     * @param drawing an own sign instead of a known one: x and y by turns, 0 to 1
     * @param hint the sign can be seen faintly
     */
    record Rune(Shape shape, List<Double> drawing, boolean hint, int tries, List<Action> solved, List<Action> lost)
            implements Window {
        public enum Shape {
            CIRCLE,
            TRIANGLE,
            SQUARE,
            STAR,
            SPIRAL,
            BOLT,
            WAVE,
            INFINITY;

            public final String id = name().toLowerCase(java.util.Locale.ROOT);
        }

        public String type() {
            return "rune";
        }
    }
}
