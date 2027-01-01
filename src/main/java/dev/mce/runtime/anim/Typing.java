package dev.mce.runtime.anim;

import java.util.ArrayList;
import java.util.List;

/**
 * When which letter of a line is there, with what happens on the way (D147). Only the text, the pace and the
 * remarks go in, so the window, the mouth and the picture of the editor agree.
 */
public final class Typing {
    /** Letters a second at most for a line with remarks: they have to be seen. */
    public static final int WITH_REMARKS = 24;

    /** A pause of a length nobody knows yet: until {@link #goOn}. */
    public static final int UNTIL = -1;

    /** Before which word, and how many ticks the line stops there. */
    public record Mark(int word, int pause) {}

    private final int length;
    private final double pace;
    private final int[] at;
    private final double[] pause;

    /** @param pace letters a tick */
    public Typing(String text, double pace, List<Mark> marks) {
        this.length = text.length();
        this.pace = Math.max(0.01, pace);
        List<Integer> words = words(text);
        at = new int[marks.size()];
        pause = new double[marks.size()];
        for (int i = 0; i < at.length; i++) {
            int w = marks.get(i).word();
            at[i] = w < words.size() ? words.get(w) : length;
            int p = marks.get(i).pause();
            pause[i] = p == UNTIL ? Double.POSITIVE_INFINITY : p;
        }
    }

    /** What the line stopped for is done: the pause is over, or never was when it had not come so far. */
    public void goOn(int mark, double ticks) {
        if (mark < 0 || mark >= pause.length || !Double.isInfinite(pause[mark])) return;
        pause[mark] = Math.max(0, ticks - when(mark));
    }

    /** When it stops for something that is not done yet, or is over. */
    public double stops() {
        for (int i = 0; i < pause.length; i++) if (Double.isInfinite(pause[i])) return when(i);
        return end();
    }

    /** Something is still waited for. */
    public boolean holds() {
        return Double.isInfinite(end());
    }

    /** Where every word begins. */
    public static List<Integer> words(String text) {
        List<Integer> out = new ArrayList<>();
        boolean gap = true;
        for (int i = 0; i < text.length(); i++) {
            boolean space = Character.isWhitespace(text.charAt(i));
            if (gap && !space) out.add(i);
            gap = space;
        }
        return out;
    }

    /** How many letters a tick a line is typed with. */
    public static double pace(int perSecond, double faster, boolean remarks) {
        return (remarks ? Math.min(perSecond, WITH_REMARKS) : perSecond) * faster / 20;
    }

    /** How many letters are there. */
    public int letters(double ticks) {
        double t = ticks;
        for (int i = 0; i < at.length; i++) {
            double here = at[i] / pace;
            if (t < here) break;
            if (t < here + pause[i]) return at[i];
            t -= pause[i];
        }
        return (int) Math.min(length, Math.max(0, t * pace));
    }

    /** How many of the remarks have come. */
    public int passed(double ticks) {
        double t = ticks;
        for (int i = 0; i < at.length; i++) {
            if (t < at[i] / pace) return i;
            if (t < at[i] / pace + pause[i]) return i + 1;
            t -= pause[i];
        }
        return at.length;
    }

    /** Letters a tick. */
    public double pace() {
        return pace;
    }

    /** How long it was really spoken until then, without the pauses. */
    public double voice(double ticks) {
        double t = ticks;
        for (int i = 0; i < at.length; i++) {
            double here = at[i] / pace;
            if (t < here) break;
            if (t < here + pause[i]) return here;
            t -= pause[i];
        }
        return t;
    }

    /** In the middle of a pause. */
    public boolean silent(double ticks) {
        double t = ticks;
        for (int i = 0; i < at.length; i++) {
            if (t < at[i] / pace) return false;
            if (t < at[i] / pace + pause[i]) return true;
            t -= pause[i];
        }
        return false;
    }

    /** When a remark comes, in ticks. */
    public double when(int mark) {
        double t = at[mark] / pace;
        for (int i = 0; i < mark; i++) t += pause[i];
        return t;
    }

    /** When all is said and done. */
    public double end() {
        double t = length / pace;
        for (double p : pause) t += p;
        return t;
    }
}
