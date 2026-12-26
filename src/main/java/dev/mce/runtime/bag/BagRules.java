package dev.mce.runtime.bag;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.data.model.Bag;
import dev.mce.runtime.mixin.HandReady;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The rules of the bag for one player on the server: begin, every tick, end. */
public final class BagRules {
    private static final ResourceLocation MOD = ResourceLocation.fromNamespaceAndPath("mce", "bag");

    private BagRules() {}

    public static void begin(ServerPlayer p, Bag rules) {
        Carried c = Carried.of(p);
        if (rules.equals(c.rules())) return;
        c.rules(rules);
        c.settle(p.getInventory());
        p.syncData(Bags.CARRIED);
    }

    public static void tick(ServerPlayer p) {
        Carried c = Carried.of(p);
        if (c.rules() == null) return;
        boolean other = p.tickCount % 5 == 0 && tidy(p, c);
        if (c.settle(p.getInventory()) | c.hang(p.getInventory()) | other) p.syncData(Bags.CARRIED);
        draws(p, c);
        if (p.tickCount % 10 != 0) return;
        var a = p.getAttribute(Attributes.MOVEMENT_SPEED);
        boolean heavy = !c.pockets(p.getInventory()).loose.isEmpty();
        if (a == null || a.hasModifier(MOD) == heavy) return;
        if (heavy)
            a.addTransientModifier(new AttributeModifier(MOD, -0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else a.removeModifier(MOD);
    }

    /**
     * What is in a slot at hand that has gone or is for other things goes where there is room; without room it stays.
     *
     * @return whether the backpack has changed
     */
    private static boolean tidy(ServerPlayer p, Carried c) {
        var of = p.getInventory();
        boolean other = !c.hidden.isEmpty() && p.isAlive();
        if (other) {
            var back = c.hidden;
            c.hidden = List.of();
            back.forEach(of::placeItemBackInInventory);
        }
        if (p.hasInfiniteMaterials()) return other;
        for (int i = Carried.LONG; i < Carried.HAND; i++) {
            ItemStack s = of.getItem(i);
            if (s.isEmpty() || c.stays(i, s)) continue;
            int to = 0;
            while (to <= Carried.LAST && !(of.getItem(to).isEmpty() && c.takes(of, to, s))) to++;
            if (to <= Carried.LAST) {
                of.setItem(i, ItemStack.EMPTY);
                of.setItem(to, s);
            } else if (c.stow(s)) {
                other = true;
                if (s.isEmpty()) of.setItem(i, ItemStack.EMPTY);
            }
        }
        return other;
    }

    /** A weapon from a loop for it is ready at once; the game would let it wait. */
    public static void draws(Player p, Carried c) {
        int now = p.getInventory().selected;
        if (now != c.hand) c.ready = c.loop(now) == Bag.Loop.QUICK ? 3 : 0;
        c.hand = now;
        if (c.ready > 0) {
            c.ready--;
            ((HandReady) p).mce$ready(100);
        }
    }

    /** The backpack and the belt come off with all that is in them. */
    public static void end(ServerPlayer p) {
        Carried c = Carried.of(p);
        c.rules(null);
        ItemStack back = c.back(), belt = c.belt();
        c.back(ItemStack.EMPTY);
        c.belt(ItemStack.EMPTY);
        c.hang(p.getInventory());
        p.syncData(Bags.CARRIED);
        var a = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (a != null) a.removeModifier(MOD);
        if (!back.isEmpty()) p.getInventory().placeItemBackInInventory(back);
        if (!belt.isEmpty()) p.getInventory().placeItemBackInInventory(belt);
    }

    /** What this player wears and how the things lie, for {@link #wear}. */
    public static String keep(ServerPlayer p) {
        return Carried.CODEC
                .encodeStart(p.registryAccess().createSerializationContext(NbtOps.INSTANCE), Carried.of(p))
                .getOrThrow()
                .toString();
    }

    /**
     * Somebody else is played: their backpack and belt come in place of these.
     *
     * @param was null: they have none
     */
    public static void wear(ServerPlayer p, String was) {
        Bag rules = Carried.of(p).rules();
        Carried now = new Carried();
        if (was != null)
            try {
                now = Carried.CODEC
                        .parse(
                                p.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                                TagParser.parseTag(was))
                        .getOrThrow();
            } catch (CommandSyntaxException e) {
                throw new IllegalStateException("The saved bag cannot be read: " + was, e);
            }
        now.rules(rules);
        p.setData(Bags.CARRIED, now);
        p.syncData(Bags.CARRIED);
    }

    /** What is in a backpack, worn or not. */
    public static List<ItemStack> within(ItemStack pack) {
        return pack.getOrDefault(Bags.PACKED.get(), List.<Packed>of()).stream()
                .map(Packed::stack)
                .toList();
    }

    /** Whether the player has something like this in the backpack; {@code Inventory} does not know of it. */
    public static List<ItemStack> inBack(Player p) {
        Shelf in = Carried.of(p).inside();
        return in == null ? List.of() : in.all.stream().map(t -> t.stack).toList();
    }
}
