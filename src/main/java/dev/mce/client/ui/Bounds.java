package dev.mce.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Looks after a self-test whether words stay in their frame and everything stays on the screen: what is drawn in one
 * frame is written down by {@code GuiGraphicsMixin}, only while a self-test runs.
 */
public final class Bounds {
    /** What a {@link GuiGraphics} of a self-test can do besides. */
    public interface Drawn {
        void mce$box(String what, float x0, float y0, float x1, float y1);

        List<Box> mce$boxes();
    }

    /** @param words the words, or null for a frame; {@code what} is the kind of the frame then */
    public record Box(String what, String words, float x0, float y0, float x1, float y1) {
        boolean holds(float x, float y) {
            return x >= x0 && x <= x1 && y >= y0 && y <= y1;
        }

        boolean over(Box b) {
            return x0 < b.x1 - 0.5f && b.x0 < x1 - 0.5f && y0 < b.y1 - 0.5f && b.y0 < y1 - 0.5f;
        }
    }

    /** What sits on the edge of a window; no words may lie there. */
    public static final String CREST = "crest";

    public static final boolean ON = System.getenv("MCE_SELFTEST") != null;

    /** How often windows sent something to the video card, for {@code frames}. */
    public static long sent;

    /** How thick the edges of a frame are: words keep away from them. */
    private static final Map<String, Integer> EDGE =
            Map.of("window", 7, "panel", 5, "book", 7, "page", 5, "plate", 3, "ribbon", 4, "ui", 2, "key", 3);

    /** A frame for one line: it has to be in its middle, half a dot is not seen. */
    private static final float SMALL = 24;

    /** Letters that reach below the line. */
    private static final String TAILS = "gjpqy,;_()[]{}|/уруцщфдЦЩДҐґ";

    private Bounds() {}

    public static void box(GuiGraphics g, String what, float x0, float y0, float x1, float y1) {
        if (ON) ((Drawn) g).mce$box(what, x0, y0, x1, y1);
    }

    /** How high the ink of these words is. */
    public static int high(String s) {
        return s.chars().anyMatch(c -> TAILS.indexOf(c) >= 0) ? 8 : 7;
    }

    /** What is wrong in a frame, in the order it was drawn; nothing when all is well. */
    public static List<String> wrong(List<Box> all, int width, int height) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Box b = all.get(i);
            float off = Math.max(Math.max(-b.x0, -b.y0), Math.max(b.x1 - width, b.y1 - height));
            if (off > 0.5f) add(out, name(b) + " leaves the screen by " + number(off));
            if (b.words == null) continue;
            float cx = (b.x0 + b.x1) / 2, cy = (b.y0 + b.y1) / 2;
            boolean framed = false;
            for (int k = i - 1; k >= 0; k--) {
                Box a = all.get(k);
                if (a.what.equals(CREST)) {
                    if (a.over(b)) add(out, name(b) + " lies over " + name(a));
                } else if (a.words != null) {
                    boolean letters = a.words.length() == 1 && b.words.length() == 1; // words that move apart
                    if (!framed && !letters && !a.words.equals(b.words) && a.over(b))
                        add(out, name(b) + " lies over " + name(a));
                } else if (!framed && a.holds(cx, cy)) {
                    framed = true;
                    float edge = EDGE.getOrDefault(a.what, 2);
                    float past = Math.max(
                            Math.max(a.x0 + edge - b.x0, a.y0 + edge - b.y0),
                            Math.max(b.x1 - a.x1 + edge, b.y1 - a.y1 + edge));
                    float dot = (b.y1 - b.y0) / high(b.words), wide = a.y1 - a.y0;
                    float low = (b.y0 - a.y0) - (a.y1 - b.y0 - 7 * dot);
                    if (wide > 7 * dot && wide <= SMALL * dot && Math.abs(low) > 2.1f * dot)
                        add(out, name(b) + " is not in the middle of " + name(a) + ": " + number(low / 2));
                    if (past > 0.5f) add(out, name(b) + " is " + number(past) + " into the edge of " + name(a));
                }
            }
        }
        return out;
    }

    private static void add(List<String> out, String s) {
        if (!out.contains(s)) out.add(s);
    }

    private static String name(Box b) {
        return b.words != null ? "\"" + b.words + "\"" : b.what + at(b);
    }

    private static String at(Box b) {
        return " " + Math.round(b.x0) + "," + Math.round(b.y0) + " " + Math.round(b.x1 - b.x0) + "x"
                + Math.round(b.y1 - b.y0);
    }

    private static String number(float f) {
        return String.format(Locale.ROOT, "%.1f", f);
    }
}
