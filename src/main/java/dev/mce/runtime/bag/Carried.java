package dev.mce.runtime.bag;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.model.Bag;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * What a player has of the bag (D102), on both sides: the rules, the backpack they wear and where the stacks in the
 * slots of the game lie. The slots stay the truth, so what other mods do with them goes on.
 */
public final class Carried {
    /** The slots of the game that lie in the pockets. */
    public static final int FIRST = 9, LAST = 35;
    /** The first places at hand take things of any size; the others take none that is longer than this. */
    public static final int LONG = 2, SHORT = 2;
    /** So many slots the game has at hand. */
    public static final int HAND = 9;

    record Place(int x, int y, boolean turned) {
        static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.INT.fieldOf("x").forGetter(Place::x),
                        Codec.INT.fieldOf("y").forGetter(Place::y),
                        Codec.BOOL.optionalFieldOf("turned", false).forGetter(Place::turned))
                .apply(i, Place::new));
    }

    public static final Codec<Carried> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Bag.CODEC.optionalFieldOf("rules").forGetter(c -> Optional.ofNullable(c.rules)),
                    ItemStack.OPTIONAL_CODEC
                            .optionalFieldOf("back", ItemStack.EMPTY)
                            .forGetter(c -> c.back),
                    Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Place.CODEC)
                            .optionalFieldOf("at", Map.of())
                            .forGetter(c -> c.at),
                    ItemStack.OPTIONAL_CODEC
                            .optionalFieldOf("belt", ItemStack.EMPTY)
                            .forGetter(c -> c.belt),
                    Codec.INT.optionalFieldOf("sewn", 0).forGetter(c -> c.sewn),
                    ItemStack.CODEC.listOf().optionalFieldOf("hidden", List.of()).forGetter(c -> c.hidden),
                    ItemStack.CODEC.listOf().optionalFieldOf("hung", List.of()).forGetter(c -> c.hung))
            .apply(i, Carried::new));

    private Bag rules;
    private ItemStack back = ItemStack.EMPTY;
    private Map<Integer, Place> at = new HashMap<>();
    private ItemStack belt = ItemStack.EMPTY;
    /** Slots at hand that straps have added. */
    int sewn;
    /** What was in hidden slots when the player died; it waits for them. */
    List<ItemStack> hidden = List.of();
    /** What others see hanging on the belt. */
    private List<ItemStack> hung = List.of();
    /** The slot that was in the hand, and for how many ticks more it is ready at once. */
    int hand, ready;

    public Carried() {}

    private Carried(
            Optional<Bag> rules,
            ItemStack back,
            Map<Integer, Place> at,
            ItemStack belt,
            int sewn,
            List<ItemStack> hidden,
            List<ItemStack> hung) {
        this.belt = belt;
        this.sewn = sewn;
        this.hidden = hidden;
        this.hung = hung;
        this.rules = rules.orElse(null);
        this.back = back;
        this.at = new HashMap<>(at);
    }

    public static Carried of(Player p) {
        return p.getData(Bags.CARRIED);
    }

    /** Null while the bag is as the game has it. */
    public Bag rules() {
        return rules;
    }

    void rules(Bag now) {
        rules = now;
    }

    public ItemStack back() {
        return back;
    }

    void back(ItemStack now) {
        back = now;
    }

    /** What this is as a backpack, or nothing. */
    public Optional<Bag.Pack> pack(ItemStack s) {
        if (s.isEmpty()) return Optional.empty();
        if (rules != null) {
            var id = BuiltInRegistries.ITEM.getKey(s.getItem());
            for (Bag.Pack k : rules.packs()) if (k.item().equals(id)) return Optional.of(k);
        }
        return s.getItem() instanceof PackItem i ? Optional.of(i.pack) : Optional.empty();
    }

    // --- at hand (D154) ---

    public ItemStack belt() {
        return belt;
    }

    void belt(ItemStack now) {
        belt = now;
    }

    /** What this is as a belt, or nothing. */
    public Optional<Bag.Belt> girdle(ItemStack s) {
        if (s.isEmpty()) return Optional.empty();
        if (rules != null) {
            var id = BuiltInRegistries.ITEM.getKey(s.getItem());
            for (Bag.Belt k : rules.belts()) if (k.item().equals(id)) return Optional.of(k);
        }
        return s.getItem() instanceof BeltItem i && !i.belt.loops().isEmpty() ? Optional.of(i.belt) : Optional.empty();
    }

    private int plain() {
        int own = girdle(belt).map(k -> k.loops().size()).orElse(0);
        return Math.max(0, Math.min(rules.slots() + sewn, Bag.HAND - own));
    }

    /** How many small slots are the player's own, without the belt. */
    public int small() {
        return rules == null ? Bag.HAND : plain();
    }

    /** There is still room for a strap. */
    boolean sews() {
        return rules != null && plain() + girdle(belt).map(k -> k.loops().size()).orElse(0) < Bag.HAND;
    }

    void sew() {
        sewn++;
    }

    /** What this slot at hand is for; null: the player has no such slot. */
    public Bag.Loop loop(int slot) {
        if (rules == null || slot < LONG || slot < LONG + plain()) return Bag.Loop.PLAIN;
        List<Bag.Loop> own = girdle(belt).map(Bag.Belt::loops).orElse(List.of());
        int n = slot - LONG - plain();
        return n < own.size() ? own.get(n) : null;
    }

    public boolean open(int slot) {
        return loop(slot) != null;
    }

    /** It is seen and can be chosen: what got into a slot the player does not have is not lost. */
    public boolean there(Inventory of, int slot) {
        return open(slot) || !of.getItem(slot).isEmpty();
    }

    /** Whether it may stay there, whatever its size. */
    boolean stays(int slot, ItemStack s) {
        Bag.Loop k = loop(slot);
        return k != null && (rules == null || Loops.takes(k, s));
    }

    /** What is in the loops for lights. */
    public List<ItemStack> lights(Inventory of) {
        List<ItemStack> out = new ArrayList<>();
        if (rules == null || belt.isEmpty()) return out;
        for (int i = LONG; i < HAND; i++)
            if (loop(i) == Bag.Loop.LIGHT && !of.getItem(i).isEmpty()) out.add(of.getItem(i));
        return out;
    }

    /** What others see on the belt: lights and weapons, not the one in the hand. */
    public List<ItemStack> hung() {
        return hung;
    }

    /** @return whether something else hangs there than before */
    boolean hang(Inventory of) {
        List<ItemStack> now = new ArrayList<>();
        for (int i = LONG; rules != null && !belt.isEmpty() && i < HAND; i++) {
            Bag.Loop k = loop(i);
            if ((k == Bag.Loop.LIGHT || k == Bag.Loop.QUICK) && i != of.selected && !of.getItem(i).isEmpty())
                now.add(of.getItem(i).copyWithCount(1));
        }
        if (ItemStack.listMatches(now, hung)) return false;
        hung = now;
        return true;
    }

    // --- the pockets ---

    private Size size(ItemStack s) {
        return Size.of(s, rules);
    }

    /** What lies in the slots of the game, {@code but} not that one. */
    Shelf pockets(Inventory of, int but) {
        Shelf out = new Shelf(rules.width(), rules.height(), this::size);
        List<Shelf.Thing> homeless = new ArrayList<>();
        for (int i = FIRST; i <= LAST; i++) {
            ItemStack s = of.getItem(i);
            if (s.isEmpty() || i == but) continue;
            Place p = at.get(i);
            Shelf.Thing t = p == null ? out.thing(s, 0, 0, false) : out.thing(s, p.x, p.y, p.turned);
            t.slot = i;
            if (p == null || !out.keep(t)) homeless.add(t);
        }
        out.settle(homeless);
        return out;
    }

    public Shelf pockets(Inventory of) {
        return pockets(of, -1);
    }

    /** @return whether something lies elsewhere than before */
    boolean settle(Inventory of) {
        Map<Integer, Place> now = new HashMap<>();
        for (Shelf.Thing t : pockets(of).all) now.put(t.slot, new Place(t.x, t.y, t.turned));
        if (now.equals(at)) return false;
        at = now;
        return true;
    }

    /** Writes the shelf into the slots. */
    void store(Inventory of, Shelf s) {
        List<Shelf.Thing> things = new ArrayList<>(s.all);
        things.addAll(s.loose);
        boolean[] kept = new boolean[LAST + 1];
        for (Shelf.Thing t : things) if (t.slot >= 0 && !t.stack.isEmpty()) kept[t.slot] = true;
        for (int i = FIRST; i <= LAST; i++) if (!kept[i]) of.setItem(i, ItemStack.EMPTY);
        at = new HashMap<>();
        for (Shelf.Thing t : things) {
            if (t.stack.isEmpty()) continue;
            for (int i = FIRST; t.slot < 0 && i <= LAST; i++) if (!kept[i]) t.slot = i;
            kept[t.slot] = true;
            of.setItem(t.slot, t.stack);
            if (s.all.contains(t)) at.put(t.slot, new Place(t.x, t.y, t.turned));
        }
    }

    /** Whether this slot of the game may take it. */
    public boolean takes(Inventory of, int slot, ItemStack s) {
        if (rules == null || s.isEmpty() || slot > LAST) return true;
        if (slot >= FIRST) return pockets(of, slot).fits(s);
        Bag.Loop k = loop(slot);
        if (k == null) return of.player.hasInfiniteMaterials(); // who builds a story takes what they like
        if (k != Bag.Loop.PLAIN && !Loops.takes(k, s)) return false;
        if (k == Bag.Loop.LIGHT || k == Bag.Loop.QUICK) return true;
        Size z = size(s);
        return slot < LONG || z.width() <= SHORT && z.height() <= SHORT;
    }

    // --- the backpack ---

    /** What is in the backpack on the back, or null without one. */
    public Shelf inside() {
        return pack(back)
                .map(k -> {
                    Shelf out = new Shelf(k.width(), k.height(), this::size);
                    List<Shelf.Thing> homeless = new ArrayList<>();
                    for (Packed p : back.getOrDefault(Bags.PACKED.get(), List.<Packed>of())) {
                        Shelf.Thing t = out.thing(p.stack().copy(), p.x(), p.y(), p.turned());
                        if (!out.keep(t)) homeless.add(t);
                    }
                    out.settle(homeless);
                    return out;
                })
                .orElse(null);
    }

    void store(Shelf inside) {
        List<Packed> all = new ArrayList<>();
        for (Shelf.Thing t : inside.all)
            if (!t.stack.isEmpty()) all.add(new Packed(t.x, t.y, t.turned, t.stack.copy()));
        for (Shelf.Thing t : inside.loose) if (!t.stack.isEmpty()) all.add(new Packed(-1, -1, false, t.stack.copy()));
        ItemStack now = back.copy();
        if (all.isEmpty()) now.remove(Bags.PACKED.get());
        else now.set(Bags.PACKED.get(), List.copyOf(all));
        back = now;
    }

    /** A bag in a bag would have no end. */
    public boolean packs(ItemStack s) {
        return s.getItem().canFitInsideContainerItems() && pack(s).isEmpty();
    }

    /** What the pockets had no room for goes into the backpack; the rest stays in {@code s}. */
    boolean stow(ItemStack s) {
        if (rules == null || s.isEmpty() || !packs(s)) return false;
        Shelf in = inside();
        if (in == null) return false;
        int was = s.getCount();
        in.put(s);
        if (s.getCount() == was) return false;
        store(in);
        return true;
    }
}
