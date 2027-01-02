package dev.mce.data.model;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * What a shadow shows (D272): 16 rows of 16 points, each row four hexadecimal digits, or the name of a known picture. Of one
 * or two of them comes a thing of blocks: nobody sees what it is, but its shadow from the right side is the picture.
 */
public final class Shade {
    public static final int SIZE = 16;
    /** Blocks that are left for each point of the larger picture. */
    private static final double THICK = 1.7;

    private static final Map<String, String> ALL = new LinkedHashMap<>();

    static { // written by tools/make_shades.py
        // pictures
        ALL.put("key", "07e00ff01c38181818181c380ff007e001800180018001f001f0018001f801f8");
        ALL.put("moth", "042002406186f99ffdbfffffffff7ffe3ffc1ff83ffc7e7e7dbe3dbc19980180");
        ALL.put("skull", "0ff03ffc7ffeffffffffc7e383c183c1c663fc3f7dbe3ffc1ff8166816681ff8");
        ALL.put("heart", "3c3c7e7effffffffffffffffffff7ffe7ffe3ffc1ff80ff007e003c001800180");
        ALL.put("tree", "018003c007e00ff003c007e00ff01ff807e00ff03ffc7ffe03c003c003c00ff0");
        ALL.put("house", "0018019803d807f80ffc1ffe3fffffff3ffc33cc33cc3ffc3e7c3e7c3e7c3e7c");
        ALL.put("cat", "210033003f003f003f031e011f011fc11fe31ff21ffa1ffe1ffc1df81df83dfc");
        ALL.put("sword", "018003c003c003c003c003c003c003c003c003c03ffc3ffc03c0018003c003c0");
        ALL.put("ship", "018001f001800ff01ff81ff81ffc0ff03ffc3ffe3ffe0180ffff7ffe3ffc1ff8");
        ALL.put("bird", "007800fc00f700fc80f8c1f0f7f0fff07ff87ff83ff81ff007e00180018007f0");
        ALL.put("rabbit", "33003300330033003f007f806f807f803f801ff81ffc1fff1fff1ffc3cfc3dfe");
        ALL.put("star", "0180018003c003c007e0ffff7ffe3ffc1ff80ff00ff01ff81e783c3c300c6006");
        ALL.put("moon", "03e00f801e003c007c007800f800f800f800f801fc037f0e7ffe3ffc0ff003c0");
        ALL.put("hand", "01800db00db00db60db60db60db6cffeeffe7ffe7ffe3ffe1ffc0ff807f007f0");
        ALL.put("crown", "018003c08181c183c3c3e3c7e7e7f7efffffffffffffddbbffffffff7ffe7ffe");
        ALL.put("man", "03c007e007e007e003c00ff01ff83ffc37ec37ec37ec07e00660066006600e70");
        // end
    }

    private Shade() {}

    public static Collection<String> known() {
        return Collections.unmodifiableCollection(ALL.keySet());
    }

    /** Whether it is a picture at all. */
    public static boolean is(String s) {
        return ALL.containsKey(s) || s.matches("[0-9a-f]{64}") && !s.matches("0+");
    }

    /** By row from the top and point from the left. */
    public static boolean[][] points(String s) {
        String bits = ALL.getOrDefault(s, s);
        boolean[][] out = new boolean[SIZE][SIZE];
        if (bits.length() != 4 * SIZE) return out;
        for (int y = 0; y < SIZE; y++) {
            int row = Integer.parseInt(bits.substring(4 * y, 4 * y + 4), 16);
            for (int x = 0; x < SIZE; x++) out[y][x] = (row >> (SIZE - 1 - x) & 1) == 1;
        }
        return out;
    }

    public static String write(boolean[][] points) {
        StringBuilder out = new StringBuilder();
        for (boolean[] row : points) {
            int bits = 0;
            for (boolean b : row) bits = bits << 1 | (b ? 1 : 0);
            out.append(String.format(java.util.Locale.ROOT, "%04x", bits));
        }
        return out.toString();
    }

    /** From the first row to the last: what is drawn smaller becomes as tall as the others, and no row of it is empty. */
    static boolean[][] whole(boolean[][] in) {
        int top = 0, low = SIZE - 1;
        while (top < SIZE && empty(in[top])) top++;
        while (low > top && empty(in[low])) low--;
        boolean[][] out = new boolean[SIZE][SIZE];
        if (top == SIZE) return out;
        int tall = low - top + 1, last = SIZE / 2;
        for (int y = 0; y < SIZE; y++) {
            out[y] = in[top + y * tall / SIZE].clone();
            if (empty(out[y])) out[y][last] = true; // a thread, or what is over it would hang in the air
            else for (int x = 0; x < SIZE; x++) if (out[y][x] && (!out[y][last] || Math.abs(x - SIZE / 2) < Math.abs(last - SIZE / 2))) last = x;
        }
        return out;
    }

    /** As its shadow is when the thing is turned right. */
    public static boolean[][] shown(String s) {
        return whole(points(s));
    }

    private static boolean empty(boolean[] row) {
        for (boolean b : row) if (b) return false;
        return true;
    }

    /**
     * The blocks of the thing, by row from the top, point from the left and how far to the back. Seen from the front it is
     * the first picture, seen from its right side the second.
     *
     * @param side may be null: from there it is nothing
     */
    public static boolean[][][] thing(String front, String side) {
        boolean[][] a = whole(points(front)), b = side == null ? cloud(front) : whole(points(side));
        boolean[][][] out = new boolean[SIZE][SIZE][SIZE];
        int[][] inA = new int[SIZE][SIZE], inB = new int[SIZE][SIZE];
        java.util.List<int[]> all = new java.util.ArrayList<>();
        int pa = 0, pb = 0;
        for (int y = 0; y < SIZE; y++)
            for (int i = 0; i < SIZE; i++) {
                if (a[y][i]) pa++;
                if (b[y][i]) pb++;
                for (int z = 0; z < SIZE; z++)
                    if (a[y][i] && b[y][z]) {
                        out[y][i][z] = true;
                        inA[y][i]++;
                        inB[y][z]++;
                        all.add(new int[] {y, i, z});
                    }
            }
        // blocks nobody misses are taken out, until the form says nothing any more
        Collections.shuffle(all, new Random((front + side).hashCode()));
        int left = all.size(), wanted = (int) (Math.max(pa, side == null ? 0 : pb) * THICK);
        for (int[] v : all) {
            if (left <= wanted) break;
            if (inA[v[0]][v[1]] < 2 || side != null && inB[v[0]][v[2]] < 2) continue;
            out[v[0]][v[1]][v[2]] = false;
            inA[v[0]][v[1]]--;
            inB[v[0]][v[2]]--;
            left--;
        }
        return out;
    }

    /** As deep as a ball. */
    private static boolean[][] cloud(String seed) {
        boolean[][] out = new boolean[SIZE][SIZE];
        for (int y = 0; y < SIZE; y++)
            for (int z = 0; z < SIZE; z++) out[y][z] = Math.hypot(y - 7.5, z - 7.5) < 8.4;
        return out;
    }
}
