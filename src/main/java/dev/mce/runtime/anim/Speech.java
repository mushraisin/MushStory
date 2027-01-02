package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.Enums.Mood;
import org.joml.Vector3f;

/**
 * What a face does while its owner says a line (D29): the mouth follows the letters, the brows and
 * the eyes follow the mood. Only the text and the time go in, so every client sees the same.
 */
public final class Speech {
    /** Letters a person says in a tick: about fifteen a second. */
    public static final double PACE = 0.75;
    /** Ticks a mouth keeps its shape. */
    static final int BEAT = 3;
    /** Ticks a mood needs to appear. */
    private static final double TURN = 5;

    private static final String OPEN = "aаяáàâä", ROUND = "oоуuюwóôöúü", MIDDLE = "eеєэёéèê", WIDE = "iиіїыyíî";
    private static final String SHUT = "mмбпbp", TEETH = "fvвф";

    private Speech() {}

    /** A pace at which the text ends a little before its time is over, never slower than usual. */
    public static double pace(String text, double ticks) {
        return Math.max(PACE, text.length() / Math.max(1, ticks * 0.85));
    }

    /** How long words are read, in ticks. */
    public static int reads(String words) {
        return Math.clamp(26 + Math.round(words.length() * 1.3), 40, 160);
    }

    /**
     * Puts a line on a face.
     *
     * @param ticks how long ago the line began
     * @param weight 0..1, less than one while the line goes away
     */
    public static void apply(BodyPose out, String text, Mood mood, double ticks, double pace, float weight) {
        if (ticks < 0 || weight <= 0) return;
        float in = weight * (float) Math.min(1, ticks / TURN);
        Look look = look(mood == Mood.NEUTRAL ? heard(text) : mood);
        if (look != null) {
            out.face(Face.BROWS, look.brows, in);
            out.face(Face.LIDS, look.lids, in);
            if (look.eyes != null) out.face(Face.LOOK, look.eyes, in);
            if (look.signs != null) for (int i = 0; i < SIGNS.length; i++) out.face(SIGNS[i], look.signs[i], in);
        }
        float smile = look == null ? 0 : look.mouth.y;
        Vector3f m = moving(text, ticks, pace);
        boolean silent = m == null;
        Vector3f shape = silent ? new Vector3f(look == null ? new Vector3f() : look.mouth) : m;
        if (!silent) shape.y = smile;
        out.face(Face.MOUTH, shape, in);
    }

    /** Keeps the lips together, whatever a gesture of talking does with them. */
    public static void close(BodyPose out) {
        out.face(Face.MOUTH, new Vector3f(), 1);
    }

    /**
     * The mouth at a moment; null once the text is over. It keeps one shape for {@link #BEAT} ticks, that of
     * the loudest letter said in this time: following every letter it would only tremble.
     */
    static Vector3f mouth(String text, double ticks, double pace) {
        if (ticks * pace >= text.length()) return null;
        return shape(text, (int) (ticks / BEAT), pace);
    }

    /** The mouth on its way from one shape to the next: the lips need a little time. */
    private static Vector3f moving(String text, double ticks, double pace) {
        Vector3f now = mouth(text, ticks, pace);
        int beat = (int) (ticks / BEAT);
        if (now == null) return null;
        float way = (float) Math.min(1, (ticks / BEAT - beat) * 1.8);
        Vector3f last = beat == 0 ? new Vector3f() : shape(text, beat - 1, pace);
        return last.lerp(now, way * way * (3 - 2 * way));
    }

    private static Vector3f shape(String text, int beat, double pace) {
        Vector3f now = loudest(text, beat, pace);
        // two open sounds in a row: the lips meet a little between them
        if (beat % 2 == 1 && now.x > 0.2f && loudest(text, beat - 1, pace).x > 0.2f) now.x *= 0.5f;
        return now;
    }

    private static Vector3f loudest(String text, int beat, double pace) {
        int from = (int) (beat * BEAT * pace), to = Math.max(from + 1, (int) ((beat + 1) * BEAT * pace));
        Vector3f best = new Vector3f();
        for (int i = from; i < Math.min(to, text.length()); i++) {
            Vector3f l = letter(text.charAt(i));
            if (l.x > best.x) best = l;
        }
        return best;
    }

    private static Vector3f letter(char c) {
        char l = Character.toLowerCase(c);
        if (OPEN.indexOf(l) >= 0) return new Vector3f(0.95f, 0, 0.1f);
        if (ROUND.indexOf(l) >= 0) return new Vector3f(0.6f, 0, -1);
        if (MIDDLE.indexOf(l) >= 0) return new Vector3f(0.55f, 0, 0.5f);
        if (WIDE.indexOf(l) >= 0) return new Vector3f(0.3f, 0, 0.9f);
        if (SHUT.indexOf(l) >= 0 || !Character.isLetterOrDigit(l)) return new Vector3f();
        if (TEETH.indexOf(l) >= 0) return new Vector3f(0.12f, 0, 0.2f);
        return new Vector3f(0.28f, 0, 0.2f);
    }

    private static Mood heard(String text) {
        String t = text.stripTrailing();
        if (t.endsWith("?")) return Mood.ASKING;
        return t.endsWith("!") ? Mood.LIVELY : Mood.NEUTRAL;
    }

    private static final Face[] SIGNS = {Face.TEARS, Face.SKIN, Face.DROPS};

    /** @param signs tears, skin and drops, null for a dry face */
    private record Look(Vector3f brows, Vector3f lids, Vector3f mouth, Vector3f eyes, Vector3f[] signs) {
        Look with(float wet, float runs, float blush, float shade, float rings, float sweat) {
            return new Look(brows, lids, mouth, eyes, new Vector3f[] {new Vector3f(wet, runs, runs * 0.9f), new Vector3f(blush, shade, rings), new Vector3f(sweat, 0, 0)});
        }
    }

    private static Look look(Mood mood) {
        return switch (mood) {
            case NEUTRAL -> null;
            case ASKING -> look(0.7f, 0.15f, 0, 0, 0, 0, 0, 0, null);
            case LIVELY -> look(0.45f, 0.45f, 0, 0, 0, 0, 0.15f, 0, null);
            case HAPPY -> look(0.35f, 0.35f, 0, 0.18f, 0.18f, 0, 0.9f, 0.2f, null);
            case SAD -> look(0.1f, 0.1f, -0.9f, 0.3f, 0.3f, 0, -0.7f, 0, new Vector3f(0, -0.5f, 0));
            case ANGRY -> look(-0.5f, -0.5f, 1, 0.15f, 0.15f, 0, -0.45f, 0.1f, null);
            case AFRAID -> look(0.8f, 0.8f, -0.6f, 0, 0, 0.35f, -0.3f, 0.4f, null);
            case SURPRISED -> look(1, 1, 0, 0, 0, 0.6f, 0, -0.6f, null);
            case SLY -> look(0.7f, -0.3f, 0.35f, 0.35f, 0.35f, 0, 0.5f, 0, new Vector3f(0.7f, 0, 0));
            case TIRED -> look(-0.1f, -0.1f, -0.3f, 0.5f, 0.5f, 0, -0.2f, 0, null);
            case TEARFUL -> look(0.35f, 0.35f, -0.95f, 0.12f, 0.12f, 0, -0.6f, 0, new Vector3f(0, -0.3f, 0)).with(1, 0.12f, 0.15f, 0, 0, 0);
            case CRYING -> look(0.3f, 0.3f, -1, 0.5f, 0.5f, 0.3f, -0.9f, 0.3f, null).with(1, 0.8f, 0.45f, 0, 0, 0);
            case TOUCHED -> look(0.45f, 0.45f, -0.6f, 0.2f, 0.2f, 0, 0.7f, 0, null).with(0.9f, 0.25f, 0.35f, 0, 0, 0);
            case EMBARRASSED -> look(0.35f, 0.35f, -0.45f, 0.3f, 0.3f, 0, 0.35f, -0.3f, new Vector3f(0.5f, -0.5f, 0)).with(0, 0, 1, 0, 0, 0);
            case NERVOUS -> look(0.5f, 0.3f, -0.4f, 0, 0, 0, -0.35f, 0.2f, new Vector3f(-0.4f, 0, 0)).with(0, 0, -0.3f, 0, 0, 0.8f);
            case HORRIFIED -> look(0.9f, 0.9f, -0.75f, 0, 0, 0.7f, -0.4f, 0.3f, null).with(0.3f, 0, -0.9f, 0.7f, 0.3f, 0.4f);
            case EXHAUSTED -> look(-0.05f, -0.05f, -0.45f, 0.55f, 0.55f, 0.25f, -0.35f, 0, new Vector3f(0, -0.3f, 0)).with(0, 0, -0.4f, 0.15f, 1, 0.3f);
        };
    }

    private static Look look(
            float right,
            float left,
            float frown,
            float lid,
            float lid2,
            float open,
            float smile,
            float wide,
            Vector3f eyes) {
        return new Look(
                new Vector3f(right, left, frown), new Vector3f(lid, lid2, 0), new Vector3f(open, smile, wide), eyes, null);
    }
}
