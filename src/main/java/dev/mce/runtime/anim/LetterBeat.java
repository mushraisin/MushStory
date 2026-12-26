package dev.mce.runtime.anim;

/**
 * Which of the letters that come are heard (D216): never more than one in a tick, and nothing for
 * spaces and marks, so words, commas and pauses are heard as such.
 */
public final class LetterBeat {
    /** Small steps near each other: a murmur, not a melody. */
    private static final int[] STEPS = {0, 2, 0, -3, -5};

    private final String text;
    private int heard;
    private boolean first;

    public LetterBeat(String text) {
        this.text = text;
    }

    /**
     * Once a tick.
     *
     * @param letters how many are there now
     * @return the letter that is heard, or 0
     */
    public char tick(int letters) {
        int to = Math.min(letters, text.length());
        for (; heard < to; heard++) {
            char c = text.charAt(heard);
            if (!Character.isLetterOrDigit(c)) continue;
            first = begins(heard, to);
            heard = to;
            return c;
        }
        return 0;
    }

    /** A word begins with what was heard last; it is a little louder. */
    public boolean first() {
        return first;
    }

    private boolean begins(int from, int to) {
        for (int i = from; i < to; i++)
            if (Character.isLetterOrDigit(text.charAt(i)) && (i == 0 || Character.isWhitespace(text.charAt(i - 1))))
                return true;
        return false;
    }

    /** How high a letter is: nearly the same for all, so a line does not rattle. */
    public static float pitch(char letter) {
        return (float) Math.pow(2, STEPS[Character.toLowerCase(letter) % STEPS.length] / 20.0);
    }
}
