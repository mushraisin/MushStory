package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** What is around the rooms of {@link HouseStage}: the roof over them, and the piece of land the house stands on. */
final class HouseYard {
    private final List<String> kinds = new ArrayList<>();
    private final JsonArray blocks = new JsonArray();

    private HouseYard() {}

    private void put(int x, int y, int z, String block) {
        String name = "minecraft:" + block;
        if (!kinds.contains(name)) kinds.add(name);
        blocks.add(x);
        blocks.add(y);
        blocks.add(z);
        blocks.add(kinds.indexOf(name));
    }

    private JsonObject isle() {
        JsonObject o = new JsonObject();
        JsonArray names = new JsonArray(), stands = new JsonArray();
        kinds.forEach(names::add);
        for (int i = 0; i < 3; i++) stands.add(0);
        o.add("kinds", names);
        o.add("blocks", blocks);
        o.add("stands", stands);
        o.addProperty("yaw", 0);
        return o;
    }

    /**
     * A roof with its eaves to the front; the lowest row lies at height 0.
     *
     * @param left, right the outer blocks of the walls
     * @param open where the rooms of the last floor end; from there on it is a terrace
     */
    static JsonObject roof(int left, int right, int open) {
        HouseYard y = new HouseYard();
        if (open <= right) terrace(y, open, right);
        for (int x = left - 1; x <= right + 1; x++) {
            for (int i = 0; i < 4; i++) {
                y.put(x, i, 3 - i, "dark_oak_stairs[facing=north]");
                y.put(x, i, -4 + i, "dark_oak_stairs[facing=south]");
            }
            if (x == left || x == right) for (int i = 0; i < 4; i++) for (int z = -3 + i; z < 3 - i; z++) y.put(x, i, z, "spruce_planks");
        }
        // a small window of the attic over every second room, and a chimney
        for (int x = left + 4; x <= right - 4; x += 9) {
            for (int s = -1; s <= 1; s += 2) y.put(x + s, 1, 3, "stripped_dark_oak_log[axis=y]");
            y.put(x, 1, 3, "glass");
            y.put(x, 1, 2, "lantern");
            y.put(x - 1, 2, 3, "dark_oak_stairs[facing=east]");
            y.put(x + 1, 2, 3, "dark_oak_stairs[facing=west]");
            y.put(x, 2, 3, "dark_oak_planks");
            y.put(x, 3, 3, "dark_oak_slab");
        }
        for (int i = 2; i < 6; i++) for (int k = 0; k < 2; k++) y.put(right - 2 + k, i, -1, i == 5 ? "stone_brick_wall" : "bricks");
        return y.isle();
    }

    /** Posts, a railing and a place to sit, where no room is under the roof. */
    private static void terrace(HouseYard y, int from, int to) {
        for (int x = from; x <= to; x++) {
            boolean post = x == from || x == to || (x - from) % 9 == 0;
            for (int z = -2; z <= 2; z++) y.put(x, -6, z, z == 2 ? "stripped_spruce_log[axis=x]" : "spruce_planks");
            for (int z = -2; z <= 2; z += 4) {
                y.put(x, -1, z, "stripped_dark_oak_log[axis=x]");
                if (post) for (int i = -5; i < -1; i++) y.put(x, i, z, "stripped_dark_oak_log[axis=y]");
                else y.put(x, -5, z, "spruce_fence[east=true,west=true]");
            }
            if (!post && (x - from) % 9 == 4) {
                y.put(x, -2, 0, "lantern[hanging=true]");
                y.put(x, -1, 0, "dark_oak_planks");
                y.put(x - 1, -5, -1, "spruce_stairs[facing=west]");
                y.put(x, -5, -1, "barrel[facing=up]");
                y.put(x + 1, -5, -1, "spruce_stairs[facing=east]");
                y.put(x - 3, -5, -1, "potted_fern");
                y.put(x + 3, -5, -1, "potted_azalea_bush");
            }
        }
    }

    /** The land: it hangs in the night as the worlds do; higher at its sides, with a path to the house. */
    static JsonObject land(int left, int right) {
        HouseYard y = new HouseYard();
        Random random = new Random(7);
        int wide = right - left + 1, a = left - 7, b = right + 7;
        for (int x = a; x <= b; x++) {
            double edge = Math.min(x - a, b - x), side = Math.min(1, edge / 5.0);
            int front = (int) Math.round(3 + 5 * Math.sqrt(side) + Math.sin(x * 1.3) * 0.7), back = -3 - (int) Math.round(2 * side);
            for (int z = back; z <= front; z++) {
                boolean under = x >= left && x <= right && z < 3;
                double in = Math.min(side, Math.min((front - z) / 5.0, (z - back) / 3.0));
                int deep = 1 + (int) Math.round(3.4 * Math.sqrt(Math.max(0, in)) + Math.sin(x * 0.9 + z * 1.7) * 0.6);
                boolean path = Math.abs(x - (left + right) / 2.0) < 1.6 + 0.5 * Math.sin(z * 2.1) && z >= 3;
                if (!under) y.put(x, -1, z, path ? (random.nextInt(3) == 0 ? "gravel" : "dirt_path") : "grass_block");
                for (int d = 1; d <= deep; d++) y.put(x, -1 - d, z, d < 2 ? "dirt" : d == deep && random.nextInt(4) == 0 ? "mossy_cobblestone" : random.nextInt(5) == 0 ? "andesite" : "stone");
                if (under || path || x >= left && x <= right && z < 7 || z < 3 && Math.abs(x - (left + right) / 2.0) < wide / 2.0) continue;
                int grows = random.nextInt(12);
                if (grows < 4) y.put(x, 0, z, "short_grass");
                else if (grows == 4) y.put(x, 0, z, random.nextBoolean() ? "blue_orchid" : "azure_bluet");
                else if (grows == 5) y.put(x, 0, z, "fern");
            }
        }
        tree(y, left - 4, 1, 7);
        tree(y, right + 4, 0, 6);
        int middle = Math.floorDiv(left + right, 2);
        post(y, middle - 3, 5);
        post(y, middle + 4, 5);
        for (int s = -1; s <= 1; s += 2) y.put(s < 0 ? left + 1 : right - 1, 0, 4, "flowering_azalea");
        return y.isle();
    }

    private static void post(HouseYard y, int x, int z) {
        y.put(x, 0, z, "cobblestone_wall[up=true]");
        y.put(x, 1, z, "spruce_fence");
        y.put(x, 2, z, "lantern");
    }

    private static void tree(HouseYard y, int x, int z, int high) {
        for (int i = 0; i < high; i++) y.put(x, i, z, "spruce_log[axis=y]");
        for (int i = 2; i <= high + 1; i++) {
            int r = i > high ? 0 : i == high ? 1 : (high - i) % 2 == 1 ? 2 : 1;
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++)
                    if ((Math.abs(dx) + Math.abs(dz) < 2 * r || r == 0) && (dx != 0 || dz != 0 || i >= high)) y.put(x + dx, i, z + dz, "spruce_leaves[distance=1,persistent=true]");
        }
    }
}
