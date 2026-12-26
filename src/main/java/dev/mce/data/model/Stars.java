package dev.mce.data.model;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * The constellation of a character (D104): as they get closer to the player, its stars light up in the order they are
 * written in. Written as a name, or as stars and lines: {@code 8,9 2,3 1,9|0-1 1-2}.
 */
public record Stars(List<Star> stars, List<Line> lines) {
    /** Stars are on a grid of this size, from the upper left corner. */
    public static final int GRID = 17;

    public static final int MOST = 16;

    public record Star(int x, int y) {}

    /** Between two stars, by their numbers. */
    public record Line(int a, int b) {}

    private static final Map<String, String> KNOWN = new LinkedHashMap<>();

    static {
        KNOWN.put("wolf", "1,3 4,6 5,2 3,9 7,11 8,16 11,10 15,9 16,15|0-1 0-2 2-1 1-3 3-4 4-5 4-6 6-7 7-8");
        KNOWN.put(
                "moth", "8,13 8,8 2,3 14,3 1,9 15,9 5,12 11,12 3,16 13,16|0-1 1-2 1-3 2-4 3-5 4-6 5-7 6-1 7-1 6-8 7-9");
        KNOWN.put("sword", "14,1 11,4 8,7 5,10 3,8 7,12 2,13|0-1 1-2 2-3 4-3 3-5 3-6");
        KNOWN.put("stag", "8,15 8,11 11,8 5,8 13,5 3,5 12,1 4,1 16,4 0,4|0-1 1-2 1-3 2-4 3-5 4-6 5-7 4-8 5-9");
        KNOWN.put("ship", "8,1 8,6 13,8 8,11 2,11 5,15 12,15 15,11|0-1 1-3 0-2 2-3 4-3 3-7 4-5 5-6 6-7");
        KNOWN.put("crown", "3,14 1,5 5,9 8,3 11,9 15,5 13,14|0-1 1-2 2-3 3-4 4-5 5-6 6-0");
        KNOWN.put("owl", "8,9 5,6 11,6 2,2 14,2 3,11 13,11 8,16|0-1 0-2 1-3 2-4 1-5 2-6 5-7 6-7");
        KNOWN.put("key", "4,1 1,4 4,7 7,4 9,9 12,12 15,15 14,10 16,13|0-1 1-2 2-3 3-0 3-4 4-5 5-6 5-7 6-8");
        KNOWN.put("flower", "8,16 8,11 5,8 11,8 3,3 8,5 13,3 4,14|0-1 1-2 1-3 2-4 4-5 5-6 6-3 0-7");
        KNOWN.put("fish", "15,8 11,4 6,5 3,8 6,11 11,12 0,4 0,12|0-1 1-2 2-3 3-4 4-5 5-0 3-6 3-7 6-7");
        KNOWN.put("tower", "4,16 5,10 5,5 3,1 8,3 13,1 11,5 11,10 12,16|0-1 1-2 2-3 3-4 4-5 5-6 6-7 7-8 1-7");
        KNOWN.put("hand", "6,16 5,11 1,8 4,3 8,1 11,3 14,6 12,11 11,16|0-1 1-2 1-3 1-4 7-5 7-6 1-7 7-8");
    }

    public static final List<String> NAMES = List.copyOf(KNOWN.keySet());

    /** In a file it stays as it was written. */
    public static final Codec<String> CODEC = Codec.STRING.validate(s -> parse(s) == null
            ? DataResult.error(() -> "neither a constellation nor stars: " + s)
            : DataResult.success(s));

    /** @return null when it is not a constellation */
    public static Stars parse(String s) {
        String[] parts = KNOWN.getOrDefault(s, s).split("\\|", -1);
        if (parts.length > 2) return null;
        try {
            List<Star> stars = new ArrayList<>();
            List<Line> lines = new ArrayList<>();
            for (String p : parts[0].strip().split(" +")) {
                int[] n = two(p, ",");
                if (n[0] >= GRID || n[1] >= GRID) return null;
                stars.add(new Star(n[0], n[1]));
            }
            if (parts.length == 2 && !parts[1].isBlank())
                for (String p : parts[1].strip().split(" +")) {
                    int[] n = two(p, "-");
                    if (n[0] == n[1] || n[0] >= stars.size() || n[1] >= stars.size()) return null;
                    lines.add(new Line(n[0], n[1]));
                }
            return stars.size() > MOST ? null : new Stars(List.copyOf(stars), List.copyOf(lines));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int[] two(String s, String by) {
        String[] n = s.split(by, -1);
        if (n.length != 2) throw new NumberFormatException(s);
        int a = Integer.parseUnsignedInt(n[0]), b = Integer.parseUnsignedInt(n[1]);
        return new int[] {a, b};
    }

    /** Which one somebody has when nobody chose it: always the same. */
    public static String usual(ResourceLocation npc) {
        return NAMES.get(Math.floorMod(npc.toString().hashCode(), NAMES.size()));
    }

    public String written() {
        StringBuilder b = new StringBuilder();
        for (Star s : stars)
            b.append(b.isEmpty() ? "" : " ").append(s.x).append(',').append(s.y);
        for (int i = 0; i < lines.size(); i++)
            b.append(i == 0 ? "|" : " ").append(lines.get(i).a).append('-').append(lines.get(i).b);
        return b.toString();
    }

    /** How many stars shine when somebody is so close, 0 to 100; the first one with the first step. */
    public int lit(double bond) {
        return bond <= 0
                ? 0
                : Math.max(1, (int) Math.floor(stars.size() * Math.min(bond, Camp.CLOSE) / Camp.CLOSE + 1e-6));
    }
}
