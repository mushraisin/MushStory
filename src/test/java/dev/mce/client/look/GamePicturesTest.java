package dev.mce.client.look;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * Looks for dots that have slipped in the pictures a player sees (tools/make_signs.py, tools/make_frames.py). It reads
 * the folders themselves, so a new picture is checked without being written down anywhere: a sign has to be the same
 * left and right, light included, unless it is named below.
 */
class GamePicturesTest {
    private static final Path SPRITES = Path.of("src/main/resources/assets/mce/textures/gui/sprites");
    private static final Path GAME = SPRITES.resolve("game");
    private static final Path SIGNS = SPRITES.resolve("sign");

    private static final int PLACE = 13;

    /** The folders of the styles, and what each of them has. */
    private static final List<String> STYLES =
            List.of("moth", "paper", "oak", "deepslate", "forest", "machine", "nether");
    /** The same dot by dot left and right, light included. */
    private static final Set<String> SMALL = Set.of("medal", "medal_small", "gem", "gem_lit", "bar_end");
    /** Pressed by hand. */
    private static final Set<String> CROOKED = Set.of("paper/bar_end");

    private static final String POINTER = "pointer_";

    /** Signs that are not the same left and right on purpose; all others have to be, light included. */
    private static final Set<String> ONE_SIDED =
            Set.of("check", "reach", "note", "quest", "lead", "back", "hand", "talk");
    /** Of these at least the outline is even: left and right, up and down, or over the line between two corners. */
    private static final Map<String, Turn> OUTLINE = Map.of(
            "clock", Turn.LEFT_RIGHT,
            "scene", Turn.LEFT_RIGHT,
            "mouse_left", Turn.LEFT_RIGHT,
            "mouse_right", Turn.LEFT_RIGHT,
            "next", Turn.UP_DOWN,
            "kill", Turn.CORNERS);

    private enum Turn {
        LEFT_RIGHT,
        UP_DOWN,
        CORNERS;

        Point of(int x, int y, int w, int h) {
            return switch (this) {
                case LEFT_RIGHT -> new Point(w - 1 - x, y);
                case UP_DOWN -> new Point(x, h - 1 - y);
                case CORNERS -> new Point(w - 1 - y, h - 1 - x);
            };
        }
    }

    @Test
    void framesAreEven() throws IOException {
        List<String> wrong = new ArrayList<>();
        for (String style : STYLES) {
            for (String name : names(GAME.resolve(style))) {
                BufferedImage a = read(GAME.resolve(style), name);
                String called = style + "/" + name;
                if (!SMALL.contains(name) || CROOKED.contains(called)) {
                    continue;
                }
                even(wrong, called, a, Turn.LEFT_RIGHT, true);
                if (name.startsWith("medal")) {
                    edged(wrong, called, a);
                }
                if (a.getWidth() % 2 == 0) {
                    wrong.add(called + " has no dot in its middle: " + a.getWidth());
                }
            }
        }
        for (String key : List.of("key", "key_down")) {
            even(wrong, key, read(GAME, key), Turn.LEFT_RIGHT, false);
        }
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    @Test
    void signsAreEvenAndInTheMiddle() throws IOException {
        List<String> wrong = new ArrayList<>();
        for (String name : names(SIGNS)) {
            BufferedImage place = read(SIGNS, name);
            if (place.getWidth() != PLACE || place.getHeight() != PLACE) {
                wrong.add(name + " is " + place.getWidth() + "x" + place.getHeight());
                continue;
            }
            int[] box = box(place);
            int w = box[2] - box[0] + 1;
            int h = box[3] - box[1] + 1;
            if (box[0] != PLACE - 1 - box[2] || box[1] != PLACE - 1 - box[3]) {
                wrong.add(name + " is not in the middle of its place: " + w + "x" + h + " at " + box[0] + "," + box[1]);
                continue;
            }
            BufferedImage a = place.getSubimage(box[0], box[1], w, h);
            edged(wrong, name, a);
            if (OUTLINE.containsKey(name)) {
                even(wrong, name, a, OUTLINE.get(name), false);
            } else if (!ONE_SIDED.contains(name)) {
                even(wrong, name, a, Turn.LEFT_RIGHT, true);
            }
        }
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    @Test
    void theArrowIsTheSameInAllEightWays() throws IOException {
        List<String> wrong = new ArrayList<>();
        BufferedImage up = read(GAME, POINTER + 0);
        BufferedImage aside = read(GAME, POINTER + 1);
        edged(wrong, "the arrow up", up);
        edged(wrong, "the arrow aside", aside);
        even(wrong, "the arrow up", up, Turn.LEFT_RIGHT, true);
        even(wrong, "the arrow aside", aside, Turn.CORNERS, true);
        for (int i = 2; i < 8; i++) {
            BufferedImage a = read(GAME, POINTER + i);
            BufferedImage before = read(GAME, POINTER + (i - 2));
            same(wrong, "the arrow " + i, a, before, p -> new Point(p.y, PLACE - 1 - p.x));
        }
        // from its tip to the notch in its back: a straight one and one aside have to look like one arrow
        int middle = PLACE / 2;
        double straight = bodyAlong(up, middle, 0, 0, 1);
        double slanted = bodyAlong(aside, PLACE - 1, 0, -1, 1) * Math.sqrt(2);
        if (Math.abs(straight - slanted) > 1.5) {
            wrong.add("the arrow is " + straight + " dots long when it is straight and " + slanted + " when it is not");
        }
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    private static int bodyAlong(BufferedImage a, int x, int y, int dx, int dy) {
        int n = 0;
        for (; x >= 0 && x < a.getWidth() && y < a.getHeight(); x += dx, y += dy) {
            if (on(a, x, y) && !dark(a.getRGB(x, y))) {
                n++;
            }
        }
        return n;
    }

    private static void tell(List<String> wrong, String what, List<String> at) {
        if (!at.isEmpty()) {
            wrong.add(what + " at " + String.join(" ", at));
        }
    }

    /** All dots at the outside belong to the dark edge, or the sign gets lost on a light background. */
    private static void edged(List<String> wrong, String name, BufferedImage a) {
        List<String> at = new ArrayList<>();
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                boolean outside = !on(a, x - 1, y) || !on(a, x + 1, y) || !on(a, x, y - 1) || !on(a, x, y + 1);
                if (on(a, x, y) && outside && !dark(a.getRGB(x, y))) {
                    at.add(x + "," + y);
                }
            }
        }
        tell(wrong, name + " has no dark edge", at);
    }

    private static void even(List<String> wrong, String name, BufferedImage a, Turn turn, boolean light) {
        int w = a.getWidth();
        int h = a.getHeight();
        if (turn == Turn.CORNERS && w != h) {
            wrong.add(name + " is " + w + "x" + h + " and cannot be even over its corners");
            return;
        }
        List<String> at = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                Point p = turn.of(x, y, w, h);
                boolean off = light ? a.getRGB(x, y) != a.getRGB(p.x, p.y) : on(a, x, y) != on(a, p.x, p.y);
                if (off) {
                    at.add(x + "," + y);
                }
            }
        }
        tell(wrong, name + " is not even (" + turn + ")", at);
    }

    private static void same(
            List<String> wrong, String name, BufferedImage a, BufferedImage b, UnaryOperator<Point> from) {
        List<String> at = new ArrayList<>();
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                Point p = from.apply(new Point(x, y));
                if (a.getRGB(x, y) != b.getRGB(p.x, p.y)) {
                    at.add(x + "," + y);
                }
            }
        }
        tell(wrong, name + " is not the one before it turned", at);
    }

    private static boolean on(BufferedImage a, int x, int y) {
        return x >= 0 && y >= 0 && x < a.getWidth() && y < a.getHeight() && a.getRGB(x, y) >>> 24 != 0;
    }

    private static boolean dark(int color) {
        return Math.max(color >> 16 & 255, Math.max(color >> 8 & 255, color & 255)) < 48;
    }

    /** What is painted: left, up, right, down. */
    private static int[] box(BufferedImage a) {
        int[] box = {a.getWidth(), a.getHeight(), -1, -1};
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (on(a, x, y)) {
                    box[0] = Math.min(box[0], x);
                    box[1] = Math.min(box[1], y);
                    box[2] = Math.max(box[2], x);
                    box[3] = Math.max(box[3], y);
                }
            }
        }
        return box;
    }

    private static List<String> names(Path folder) throws IOException {
        try (var files = Files.list(folder)) {
            List<String> names = files.map(f -> f.getFileName().toString())
                    .filter(f -> f.endsWith(".png"))
                    .map(f -> f.substring(0, f.length() - 4))
                    .sorted()
                    .toList();
            assertFalse(names.isEmpty(), folder.toString());
            return names;
        }
    }

    private static BufferedImage read(Path folder, String name) throws IOException {
        return ImageIO.read(folder.resolve(name + ".png").toFile());
    }
}
