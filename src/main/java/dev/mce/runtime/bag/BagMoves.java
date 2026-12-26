package dev.mce.runtime.bag;

import com.google.gson.JsonObject;
import dev.mce.data.model.Bag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * What the player does with things in the window of the bag (D102). Nothing is ever in the hand of the pointer here: a
 * thing stays where it is until it has a new place, so none is lost when the window closes.
 *
 * <p>A place is a letter and a number: {@code s} slot of the game (hotbar, armour, second hand), {@code p} slot that lies
 * in the pockets, {@code b} which thing of the backpack, {@code w} the backpack itself, {@code g} the belt, {@code c} crafting, {@code r} its
 * result, {@code m} slot of the open chest.
 */
public final class BagMoves {
    private final ServerPlayer p;
    private final Carried c;
    private Shelf pockets, back;

    private BagMoves(ServerPlayer p) {
        this.p = p;
        c = Carried.of(p);
        load();
    }

    private void load() {
        pockets = c.pockets(p.getInventory());
        back = c.inside();
    }

    public static void on(ServerPlayer p, JsonObject o) {
        if (Carried.of(p).rules() == null) return;
        BagMoves m = new BagMoves(p);
        String from = o.has("from") ? o.get("from").getAsString() : "";
        switch (o.get("do").getAsString()) {
            case "move" -> m.move(o, from);
            case "quick" -> m.quick(from, o);
            case "sort" -> m.sort(from);
            case "drop" -> m.drop(from, o);
            case "touch" -> m.touch(from, o);
            default -> {
                return;
            }
        }
        p.syncData(Bags.CARRIED);
        p.inventoryMenu.broadcastChanges();
        p.containerMenu.broadcastChanges();
    }

    private void store() {
        c.store(p.getInventory(), pockets);
        if (back != null) c.store(back);
    }

    /** The world has gone on since the player looked: another thing is there now. */
    private static boolean other(ItemStack s, JsonObject o) {
        return s.isEmpty()
                || !BuiltInRegistries.ITEM
                        .getKey(s.getItem())
                        .toString()
                        .equals(o.get("item").getAsString());
    }

    // --- places ---

    private Shelf shelf(String at) {
        return at.startsWith("p") ? pockets : at.startsWith("b") ? back : null;
    }

    private Shelf.Thing thing(String at) {
        int n = Integer.parseInt(at.substring(1));
        if (at.startsWith("b")) return back == null || n >= back.all.size() + back.loose.size() ? null : nth(back, n);
        for (Shelf.Thing t : pockets.all) if (t.slot == n) return t;
        for (Shelf.Thing t : pockets.loose) if (t.slot == n) return t;
        return null;
    }

    private static Shelf.Thing nth(Shelf s, int n) {
        return n < s.all.size() ? s.all.get(n) : s.loose.get(n - s.all.size());
    }

    private Spot spot(String at) {
        int n = at.length() > 1 ? Integer.parseInt(at.substring(1)) : 0;
        return switch (at.charAt(0)) {
            case 's' -> hand(n);
            case 'w' -> worn();
            case 'g' -> belt();
            case 'c' -> Spot.slot(p, p.inventoryMenu.getSlot(1 + Math.floorMod(n, 4)));
            case 'r' -> Spot.slot(p, p.inventoryMenu.getSlot(0));
            case 'm' -> Spot.slot(p, menu(n));
            case 'h' -> Spot.carried(p);
            default -> lying(shelf(at), thing(at));
        };
    }

    private Slot menu(int n) {
        Slot s = p.containerMenu.getSlot(n);
        if (s.container == p.getInventory()) throw new IllegalArgumentException("not of the chest");
        return s;
    }

    private Spot hand(int n) {
        if (n >= Carried.FIRST && n <= Carried.LAST) throw new IllegalArgumentException("in the pockets");
        var bag = p.getInventory();
        return new Spot() {
            ItemStack get() {
                return bag.getItem(n);
            }

            void set(ItemStack s) {
                if (n > Carried.LAST && !s.isEmpty() && n < 40) p.onEquipItem(Spot.armour(n), bag.getItem(n), s);
                bag.setItem(n, s);
            }

            @Override
            boolean takes(ItemStack s) {
                return n > Carried.LAST && n < 40 ? s.canEquip(Spot.armour(n), p) : c.takes(bag, n, s);
            }

            @Override
            int most(ItemStack s) {
                return n > Carried.LAST && n < 40 ? 1 : s.getMaxStackSize();
            }
        };
    }

    private Spot worn() {
        return Spot.worn(
                c::back,
                s -> {
                    if (back != null) c.store(back);
                    c.back(s);
                    back = c.inside();
                },
                s -> c.pack(s).isPresent());
    }

    private Spot belt() {
        return Spot.worn(c::belt, c::belt, s -> c.girdle(s).isPresent());
    }

    private Spot lying(Shelf on, Shelf.Thing t) {
        return new Spot() {
            ItemStack get() {
                return t == null ? ItemStack.EMPTY : t.stack;
            }

            void set(ItemStack s) {
                if (s.isEmpty()) on.remove(t);
                t.stack = s;
            }

            @Override
            boolean takes(ItemStack s) {
                return on != back || c.packs(s);
            }
        };
    }

    // --- moves ---

    private void move(JsonObject o, String from) {
        Spot a = spot(from);
        if (other(a.get(), o)) return;
        boolean made = from.equals("r");
        if (made) { // taken as a whole; what is left of it may come into the slots
            a = Spot.held(p.inventoryMenu.getSlot(0).safeTake(64, 64, p));
            from = "h";
            load();
        }
        ItemStack is = a.get();
        int n = made ? is.getCount() : Math.clamp(o.get("count").getAsInt(), 1, is.getCount());
        String to = o.get("to").getAsString();
        boolean done;
        if (to.equals("p") || to.equals("b")) {
            Shelf on = shelf(to);
            if (on == null || to.equals("b") && !c.packs(is)) {
                if (made) p.getInventory().placeItemBackInInventory(is);
                return;
            }
            boolean here = shelf(from) == on;
            done = lay(a, here ? thing(from) : null, is, n, on, shelf(from), o);
        } else done = place(a, is, n, spot(to), shelf(from), from);
        if (done) store();
        if (made && !a.get().isEmpty()) p.getInventory().placeItemBackInInventory(a.get());
    }

    /** Onto cells. */
    private boolean lay(Spot a, Shelf.Thing own, ItemStack is, int n, Shelf on, Shelf source, JsonObject o) {
        boolean whole = n == is.getCount();
        Shelf.Thing t = on.thing(
                is.copyWithCount(n),
                o.get("x").getAsInt(),
                o.get("y").getAsInt(),
                o.get("turned").getAsBoolean());
        if (t.x < 0 || t.y < 0 || t.x + t.width() > on.width || t.y + t.height() > on.height) return false;
        var in = on.under(t.x, t.y, t.width(), t.height());
        if (whole) in.remove(own);
        if (in.isEmpty()) {
            if (own != null && whole) {
                on.remove(own);
                own.at(t);
                on.all.add(own);
                return true;
            }
            if (on == pockets && !(own != null && whole) && pockets.all.size() + pockets.loose.size() >= Bag.MOST)
                return false; // no slot of the game is left for it
            a.set(less(is, n));
            on.all.add(t);
            return true;
        }
        if (in.size() > 1) return false;
        Shelf.Thing there = in.getFirst();
        if (there == own) return false;
        if (ItemStack.isSameItemSameComponents(there.stack, is)) {
            int room = Math.min(n, there.stack.getMaxStackSize() - there.stack.getCount());
            if (room <= 0) return false;
            a.set(less(is, room));
            there.stack.grow(room);
            return true;
        }
        if (!whole) return false;
        // the two change places
        ItemStack coming = is.copy();
        if (source == null) {
            if (!a.takes(there.stack) || there.stack.getCount() > a.most(there.stack)) return false;
            ItemStack going = there.stack.copy();
            on.remove(there);
            a.set(ItemStack.EMPTY);
            a.set(going);
            t.stack = coming;
            on.all.add(t);
            return true;
        }
        Shelf.Thing mine = own;
        if (mine == null) for (Shelf.Thing s : source.all) if (s.stack == is) mine = s;
        if (source == back && !c.packs(there.stack)) return false;
        on.remove(there);
        if (mine != null) source.remove(mine);
        on.all.add(t);
        Shelf.Thing moved =
                source.thing(there.stack, mine == null ? 0 : mine.x, mine == null ? 0 : mine.y, there.turned);
        if (mine != null && source.free(moved.x, moved.y, moved.width(), moved.height(), null) || source.room(moved)) {
            source.all.add(moved);
            return true;
        }
        return false; // nothing has been stored yet: all stays as it was
    }

    private static ItemStack less(ItemStack s, int n) {
        return n >= s.getCount() ? ItemStack.EMPTY : s.copyWithCount(s.getCount() - n);
    }

    /** Onto a place for one stack. */
    private boolean place(Spot a, ItemStack is, int n, Spot to, Shelf source, String from) {
        ItemStack there = to.get();
        if (there == is || !to.takes(is)) return false;
        if (there.isEmpty()) {
            int k = Math.min(n, to.most(is));
            ItemStack coming = is.copyWithCount(k);
            a.set(less(is, k));
            to.set(coming);
            return true;
        }
        if (ItemStack.isSameItemSameComponents(there, is)) {
            int k = Math.min(n, to.most(there) - there.getCount());
            if (k <= 0) return false;
            a.set(less(is, k));
            to.set(there.copyWithCount(there.getCount() + k));
            return true;
        }
        if (n < is.getCount() || is.getCount() > to.most(is) || !a.takes(there)) return false;
        ItemStack going = there.copy(), coming = is.copy();
        if (source != null) {
            Shelf.Thing mine = thing(from), t = source.thing(going, mine.x, mine.y, false);
            source.remove(mine);
            if (!source.free(t.x, t.y, t.width(), t.height(), null) && !source.room(t)) {
                (mine.x < 0 ? source.loose : source.all).add(mine);
                return false;
            }
            source.all.add(t);
        } else {
            if (going.getCount() > a.most(going)) return false;
            a.set(ItemStack.EMPTY);
            a.set(going);
        }
        to.set(ItemStack.EMPTY);
        to.set(coming);
        return true;
    }

    /** To where it belongs, without saying where. */
    private void quick(String from, JsonObject o) {
        if (from.equals("r")) {
            p.inventoryMenu.clicked(0, 0, ClickType.QUICK_MOVE, p);
            return;
        }
        Spot a = spot(from);
        ItemStack is = a.get();
        if (other(is, o)) return;
        ItemStack left = is.copy();
        boolean lies = shelf(from) != null;
        if (lies && p.containerMenu != p.inventoryMenu) chest(left);
        else if (lies) {
            dress(left);
            for (int i = 0; i < 9 && !left.isEmpty(); i++) onto(hand(i), left, true);
            for (int i = 0; i < 9; i++) // first what is made for it
                if (c.loop(i) == Bag.Loop.LIGHT || c.loop(i) == Bag.Loop.QUICK) onto(hand(i), left, false);
            for (int i = 8; i >= 0; i--) {
                int n = (i + Carried.LONG) % 9;
                if (c.open(n) && !left.isEmpty()) onto(hand(n), left, false);
            }
        }
        if (!lies || from.startsWith("b")) if (!left.isEmpty() && left.getCount() == is.getCount()) pockets.put(left);
        if (!left.isEmpty() && !from.startsWith("b") && back != null && c.packs(left)) back.put(left);
        if (left.getCount() == is.getCount()) return;
        a.set(left);
        store();
    }

    private void chest(ItemStack left) {
        for (boolean merge : new boolean[] {true, false})
            for (Slot s : p.containerMenu.slots)
                if (s.container != p.getInventory() && !left.isEmpty()) onto(Spot.slot(p, s), left, merge);
    }

    private void dress(ItemStack left) {
        if (c.back().isEmpty() && c.pack(left).isPresent()) onto(worn(), left, false);
        if (c.belt().isEmpty() && c.girdle(left).isPresent()) onto(belt(), left, false);
        for (int n = 36; n < 40 && !left.isEmpty(); n++)
            if (left.canEquip(Spot.armour(n), p)) onto(hand(n), left, false);
    }

    /** @param merge only to the same, otherwise only where nothing is */
    private static void onto(Spot to, ItemStack left, boolean merge) {
        ItemStack there = to.get();
        if (there.isEmpty() == merge || !to.takes(left)) return;
        if (merge && !ItemStack.isSameItemSameComponents(there, left)) return;
        int k = Math.min(left.getCount(), to.most(left) - there.getCount());
        if (k <= 0) return;
        to.set(left.copyWithCount(there.getCount() + k));
        left.shrink(k);
    }

    private void sort(String which) {
        Shelf s = shelf(which);
        if (s == null) return;
        s.sort();
        store();
    }

    /**
     * A slot that takes nothing may still look at what is shown to it: filters of other mods do. It is clicked as the game
     * would, and what the pointer then still has goes back.
     */
    private void touch(String from, JsonObject o) {
        Spot a = spot(from);
        ItemStack is = a.get();
        if (other(is, o) || !p.containerMenu.getCarried().isEmpty()) return;
        int n = Math.clamp(o.get("count").getAsInt(), 1, is.getCount());
        Slot s = menu(Integer.parseInt(o.get("to").getAsString().substring(1)));
        ItemStack was = is.copy();
        p.containerMenu.setCarried(was.copyWithCount(n));
        p.containerMenu.clicked(s.index, 0, ClickType.PICKUP, p);
        ItemStack left = p.containerMenu.getCarried();
        p.containerMenu.setCarried(ItemStack.EMPTY);
        boolean same = ItemStack.isSameItemSameComponents(left, was) && left.getCount() <= n;
        int gone = same ? n - left.getCount() : n;
        if (gone > 0) {
            a.set(less(is, gone));
            store();
        }
        if (!same && !left.isEmpty()) p.getInventory().placeItemBackInInventory(left);
    }

    private void drop(String from, JsonObject o) {
        Spot a = spot(from);
        ItemStack is = a.get();
        if (other(is, o)) return;
        int n = Math.clamp(o.get("count").getAsInt(), 1, is.getCount());
        ItemStack out = is.copyWithCount(n);
        a.set(less(is, n));
        store();
        p.drop(out, true);
    }
}
