package dev.mce.core;

import java.util.List;
import java.util.Map;

/**
 * How the windows of the game part are built (D92): which pictures lie over each other in each of their parts, and the
 * colours of the words on them. Read from {@code look/styles/<id>.json}.
 *
 * @param shadow words have a shadow; not on paper
 * @param signs folder of the small pictures it has of its own, empty for the usual ones
 * @param letter colour of what is printed on a key
 * @param edge the dark line around everything
 * @param crest how far from the right something sits on a large window; words above it end before
 * @param colors of what lies on a panel
 * @param world of words right over the world
 */
public record Style(
        String id,
        boolean shadow,
        String signs,
        int letter,
        int edge,
        int crest,
        Map<Look.Tone, Integer> colors,
        Map<Look.Tone, Integer> world,
        Map<String, List<Layer>> parts) {
    public static final int LETTER = 0xFF1B1A2B, EDGE = 0xFF1A0A18;
    public static final String FIRST = "moth";

    /** Before the files are read. */
    public static final Style NONE = new Style("", true, "", LETTER, EDGE, 0, Map.of(), Map.of(), Map.of());

    public List<Layer> part(String name) {
        return parts.getOrDefault(name, List.of());
    }

    /** One layer; {@code in} is how far from the edge it begins, less than 0 goes over the edge. */
    public sealed interface Layer {
        int in();

        /** From one colour above to another below; {@code low} units at the lower edge only, 0 for all. */
        record Fill(int in, Paint up, Paint down, int low) implements Layer {}

        /** A texture side by side, from the middle to all sides. */
        record Tile(int in, Texture of, float alpha) implements Layer {}

        /** Darker towards the edge, in steps. */
        record Shade(int in, int steps) implements Layer {}

        /** Rows {@code from} to {@code from + thick} of a texture along all four sides. */
        record Strip(int in, Texture of, int from, int thick) implements Layer {}

        /** Corners that keep their size, a middle that repeats. */
        record Nine(int in, String sprite, int border, boolean hollow) implements Layer {}

        /** A line one unit wide without its corners. */
        record Frame(int in, Paint color) implements Layer {}

        /** Small pictures along the sides; {@code keep} free at the corners, {@code top} free in the middle above. */
        record Row(int in, String sprite, int step, int at, int keep, int top) implements Layer {}

        /** One picture; {@code x, y}: -1 at the left or above, 0 in the middle, 1 at the right or below; not on what is less than {@code least} wide. */
        record Pic(int in, String sprite, Texture of, int x, int y, int dx, int dy, int least) implements Layer {}
    }

    /** A colour, or a tone of the look when {@code tone} is there. */
    public record Paint(Look.Tone tone, int color) {}

    /**
     * A texture of the game or of a pack.
     *
     * @param size how many units it takes
     * @param frames below each other in the picture, each shown for {@code ticks}
     */
    public record Texture(String file, int size, int tint, int frames, int ticks) {}
}
