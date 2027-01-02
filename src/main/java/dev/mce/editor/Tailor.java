package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntBinaryOperator;

/**
 * Puts a skin together out of the pieces of tools/dress/wardrobe.py (D260). A piece does not hold colours but tones of a
 * colour, so the author gives it any, and folds and shadows stay as they were drawn.
 */
final class Tailor {
    static final int SIDE = 64;
    private static final int ACROSS = 8, GONE = 255, USUAL = 4;
    private static final double[] STEPS = {0.34, 0.5, 0.7, 0.86, 1.0, 1.13, 1.26, 1.4};
    private static final int DARK = 0x221842, WARM = 0xFFEEC4;
    /** Who comes over whom. */
    static final List<String> KINDS = List.of(
            "face", "top", "legs", "shoes", "skirt", "over", "belt", "hands", "neck", "cloak", "beard", "hair", "hat", "mask");
    private static final List<String> SEVERAL = List.of("over", "belt", "hands", "neck", "mask");

    /** @param paints how many colours of its own it has */
    record Piece(String id, String kind, int at, JsonArray colours, int paints) {}

    private final Map<String, Piece> pieces = new LinkedHashMap<>();
    private final IntBinaryOperator sheet;

    /** @param sheet the dots of all pieces, aarrggbb */
    Tailor(JsonArray catalogue, IntBinaryOperator sheet) {
        this.sheet = sheet;
        for (JsonElement e : catalogue) {
            JsonObject o = e.getAsJsonObject();
            String kind = o.get("kind").getAsString(), id = kind + "/" + o.get("id").getAsString();
            pieces.put(id, new Piece(id, kind, pieces.size(), o.getAsJsonArray("colours"), paints(o.getAsJsonArray("paints"))));
        }
    }

    private static int paints(JsonArray named) {
        int most = 0;
        for (JsonElement e : named) most = Math.max(most, List.of("main", "second", "third").indexOf(e.getAsString()) + 1);
        return most;
    }

    static boolean several(String kind) {
        return SEVERAL.contains(kind);
    }

    List<Piece> of(String kind) {
        return pieces.values().stream().filter(p -> p.kind.equals(kind)).toList();
    }

    Piece piece(String id) {
        return pieces.get(id);
    }

    // --- the picture ---

    /** @param base the dots of the skin below, aarrggbb; null for none @return 64x64, aarrggbb */
    int[] sew(Dress d, IntBinaryOperator base) {
        int n = SIDE * SIDE;
        int[][] tones = new int[n][];
        float[] tone = new float[n];
        Map<Integer, int[]> known = new java.util.HashMap<>();
        if (base != null)
            for (int i = 0; i < n; i++) {
                int c = base.applyAsInt(i % SIDE, i / SIDE);
                if (c >>> 24 < 128) continue;
                tones[i] = known.computeIfAbsent(c & 0xFFFFFF, x -> ramp(x, 1));
                tone[i] = USUAL;
            }
        List<Dress.Worn> worn = new ArrayList<>(d.worn());
        worn.sort(java.util.Comparator.comparingInt(w -> KINDS.indexOf(w.kind())));
        for (Dress.Worn w : worn) {
            Piece p = pieces.get(w.piece());
            if (p != null) put(d, w, p, tones, tone);
        }
        int[] out = new int[n];
        for (int i = 0; i < n; i++)
            if (tones[i] != null) out[i] = 0xFF000000 | tones[i][Math.clamp((int) Math.floor(tone[i] + 0.5), 0, STEPS.length - 1)];
        return out;
    }

    private void put(Dress d, Dress.Worn w, Piece p, int[][] tones, float[] tone) {
        int x0 = p.at % ACROSS * 2 * SIDE + (d.slim() ? 0 : SIDE), y0 = p.at / ACROSS * SIDE;
        int[][] colours = new int[p.colours.size()][];
        for (int i = 0; i < colours.length; i++) colours[i] = tones(d, w, p.colours.get(i));
        for (int i = 0; i < tones.length; i++) {
            int dot = sheet.applyAsInt(x0 + i % SIDE, y0 + i / SIDE);
            if (dot >>> 24 == 0) continue;
            int which = dot >> 16 & 255;
            float t = ((dot & 0xFFFF) - 32768) / 4096f;
            if (which == GONE) tones[i] = null;
            else if (which == 0) tone[i] += t;
            else {
                tones[i] = colours[which - 1];
                tone[i] = t;
            }
        }
    }

    // --- colours, as tools/dress/canvas.py mixes them ---

    private static int[] tones(Dress d, Dress.Worn w, JsonElement how) {
        JsonObject o = how.getAsJsonObject();
        int[] out = new int[STEPS.length];
        if (o.has("tones")) {
            for (int i = 0; i < out.length; i++) out[i] = colour(d, w, o.getAsJsonArray("tones").get(i));
            return out;
        }
        if (o.has("ramp")) return ramp(colour(d, w, o.get("ramp")), o.has("soft") ? o.get("soft").getAsDouble() : 1);
        java.util.Arrays.fill(out, colour(d, w, o.get("one")));
        return out;
    }

    private static int colour(Dress d, Dress.Worn w, JsonElement how) {
        if (how.isJsonArray()) return tones(d, w, how.getAsJsonArray().get(0))[how.getAsJsonArray().get(1).getAsInt()];
        if (how.isJsonObject()) {
            JsonArray m = how.getAsJsonObject().getAsJsonArray("mix");
            return mix(rgb(colour(d, w, m.get(0))), colour(d, w, m.get(1)), m.get(2).getAsDouble());
        }
        return switch (how.getAsString()) {
            case "skin" -> d.skin();
            case "hair" -> d.hair();
            case "eyes" -> d.eyes();
            case "main" -> own(w, 0);
            case "second" -> own(w, 1);
            case "third" -> own(w, 2);
            default -> Integer.parseInt(how.getAsString().substring(1), 16);
        };
    }

    private static int own(Dress.Worn w, int i) {
        return i < w.colours().size() ? w.colours().get(i) : 0x808080;
    }

    private static double[] rgb(int c) {
        return new double[] {c >> 16 & 255, c >> 8 & 255, c & 255};
    }

    private static int mix(double[] a, int b, double k) {
        double[] to = rgb(b);
        int out = 0;
        for (int i = 0; i < 3; i++) out = out << 8 | Math.clamp((int) Math.rint(a[i] + (to[i] - a[i]) * k), 0, 255);
        return out;
    }

    /** Eight tones: shadows go to violet, lights to yellow, and a dark colour still has its lights. */
    static int[] ramp(int rgb, double soft) {
        double[] c = rgb(rgb);
        double lift = Math.max(0, 90 - Math.max(c[0], Math.max(c[1], c[2]))) * 0.34;
        int[] out = new int[STEPS.length];
        for (int i = 0; i < out.length; i++) {
            int d = i - USUAL;
            double k = 1 + (STEPS[i] - 1) * soft;
            double[] t = new double[3];
            for (int j = 0; j < 3; j++) t[j] = Math.min(255, c[j] * k + (d > 0 ? lift * d * 0.45 : 0));
            out[i] = d < 0 ? mix(t, DARK, 0.085 * -d * soft) : mix(t, WARM, 0.07 * d * soft);
        }
        return out;
    }
}
