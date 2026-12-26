package dev.mce.runtime.bag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;

/** Cells and the things in them. What has no place among them is {@link #loose}. */
public final class Shelf {
    /** One stack here. */
    public static final class Thing {
        public ItemStack stack;
        public final Size size;
        public int x, y;
        public boolean turned;
        /** The slot of the game that holds it, -1: none yet. */
        public int slot = -1;

        Thing(ItemStack stack, Size size, int x, int y, boolean turned) {
            this.stack = stack;
            this.size = size;
            this.x = x;
            this.y = y;
            this.turned = turned;
        }

        public int width() {
            return turned ? size.height() : size.width();
        }

        public int height() {
            return turned ? size.width() : size.height();
        }

        void at(Thing o) {
            x = o.x;
            y = o.y;
            turned = o.turned;
        }
    }

    public final int width, height;
    public final List<Thing> all = new ArrayList<>();
    /** They do not fit, or somebody has put them here without asking. */
    public final List<Thing> loose = new ArrayList<>();

    private final Function<ItemStack, Size> sizes;

    public Shelf(int width, int height, Function<ItemStack, Size> sizes) {
        this.width = width;
        this.height = height;
        this.sizes = sizes;
    }

    public Thing thing(ItemStack s, int x, int y, boolean turned) {
        return new Thing(s, sizes.apply(s), x, y, turned);
    }

    /** Puts it where it was; without room there it is laid somewhere else by {@link #settle}. */
    boolean keep(Thing t) {
        if (!free(t.x, t.y, t.width(), t.height(), null)) return false;
        all.add(t);
        return true;
    }

    /** Finds a place for things that have none. */
    void settle(List<Thing> homeless) {
        homeless.sort(Comparator.comparingInt((Thing t) -> -t.size.area()));
        for (Thing t : homeless) (room(t) ? all : loose).add(t);
    }

    public boolean free(int x, int y, int w, int h, Thing except) {
        if (x < 0 || y < 0 || x + w > width || y + h > height) return false;
        List<Thing> in = under(x, y, w, h);
        in.remove(except);
        return in.isEmpty();
    }

    public List<Thing> under(int x, int y, int w, int h) {
        List<Thing> out = new ArrayList<>();
        for (Thing t : all) if (t.x < x + w && x < t.x + t.width() && t.y < y + h && y < t.y + t.height()) out.add(t);
        return out;
    }

    public Thing at(int x, int y) {
        List<Thing> in = under(x, y, 1, 1);
        return in.isEmpty() ? null : in.getFirst();
    }

    /** Takes the first free place, upright when that is possible. */
    boolean room(Thing t) {
        for (boolean turned : new boolean[] {t.turned, !t.turned}) {
            t.turned = turned;
            for (int y = 0; y <= height - t.height(); y++)
                for (int x = 0; x <= width - t.width(); x++)
                    if (free(x, y, t.width(), t.height(), t)) {
                        t.x = x;
                        t.y = y;
                        return true;
                    }
        }
        return false;
    }

    public boolean fits(ItemStack s) {
        return room(thing(s, 0, 0, false));
    }

    /** Adds to what is there, then takes a free place; what is left stays in {@code s}. */
    void put(ItemStack s) {
        for (Thing t : all) merge(s, t.stack);
        while (!s.isEmpty()) {
            Thing t = thing(s.copyWithCount(Math.min(s.getCount(), s.getMaxStackSize())), 0, 0, false);
            if (!room(t)) return;
            s.shrink(t.stack.getCount());
            all.add(t);
        }
    }

    static boolean merge(ItemStack from, ItemStack to) {
        if (!ItemStack.isSameItemSameComponents(from, to)) return false;
        int n = Math.min(from.getCount(), to.getMaxStackSize() - to.getCount());
        if (n <= 0) return false;
        from.shrink(n);
        to.grow(n);
        return true;
    }

    /** Lays all anew, the largest first, the same beside each other. */
    void sort() {
        List<Thing> things = new ArrayList<>(all);
        things.addAll(loose);
        for (Thing a : things) for (Thing b : things) if (a != b && !a.stack.isEmpty()) merge(b.stack, a.stack);
        things.removeIf(t -> t.stack.isEmpty());
        things.sort(Comparator.comparingInt((Thing t) -> -t.size.area())
                .thenComparing(t -> t.stack.getItem().getDescriptionId())
                .thenComparingInt(t -> -t.stack.getCount()));
        List<Thing> before = things.stream()
                .map(t -> {
                    Thing o = new Thing(t.stack, t.size, t.x, t.y, t.turned);
                    return o;
                })
                .toList();
        int lay = all.size();
        List<Thing> wasAll = new ArrayList<>(all), wasLoose = new ArrayList<>(loose);
        all.clear();
        loose.clear();
        for (Thing t : things) {
            t.turned = false;
            (room(t) ? all : loose).add(t);
        }
        if (all.size() >= Math.min(lay, things.size())) return;
        for (int i = 0; i < things.size(); i++) things.get(i).at(before.get(i)); // it was better before
        wasAll.removeIf(t -> t.stack.isEmpty());
        wasLoose.removeIf(t -> t.stack.isEmpty());
        all.clear();
        all.addAll(wasAll);
        loose.clear();
        loose.addAll(wasLoose);
    }

    void remove(Thing t) {
        all.remove(t);
        loose.remove(t);
    }
}
