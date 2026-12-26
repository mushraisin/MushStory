package dev.mce.runtime.bag;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** One place that holds one stack. */
abstract class Spot {
    abstract ItemStack get();

    abstract void set(ItemStack s);

    boolean takes(ItemStack s) {
        return true;
    }

    int most(ItemStack s) {
        return s.getMaxStackSize();
    }

    /** A place for one thing that is worn. */
    static Spot worn(Supplier<ItemStack> now, Consumer<ItemStack> wear, Predicate<ItemStack> fits) {
        return new Spot() {
            ItemStack get() {
                return now.get();
            }

            void set(ItemStack s) {
                wear.accept(s);
            }

            @Override
            boolean takes(ItemStack s) {
                return fits.test(s);
            }

            @Override
            int most(ItemStack s) {
                return 1;
            }
        };
    }

    /** What is between two places. */
    static Spot held(ItemStack is) {
        ItemStack[] in = {is};
        return new Spot() {
            ItemStack get() {
                return in[0];
            }

            void set(ItemStack s) {
                in[0] = s;
            }

            @Override
            boolean takes(ItemStack s) {
                return s.isEmpty();
            }
        };
    }

    /** What a window of another mod has given the pointer. */
    static Spot carried(ServerPlayer p) {
        return new Spot() {
            ItemStack get() {
                return p.containerMenu.getCarried();
            }

            void set(ItemStack s) {
                p.containerMenu.setCarried(s);
            }
        };
    }

    /** A slot of a window of the game. */
    static Spot slot(ServerPlayer p, Slot s) {
        return new Spot() {
            ItemStack get() {
                return s.mayPickup(p) ? s.getItem() : ItemStack.EMPTY;
            }

            void set(ItemStack now) {
                ItemStack was = s.getItem().copy();
                if (now.isEmpty() || now.getCount() < was.getCount() && ItemStack.isSameItemSameComponents(now, was))
                    s.safeTake(was.getCount() - now.getCount(), Integer.MAX_VALUE, p);
                else s.setByPlayer(now);
            }

            @Override
            boolean takes(ItemStack i) {
                return s.mayPlace(i);
            }

            @Override
            int most(ItemStack i) {
                return s.getMaxStackSize(i);
            }
        };
    }

    static EquipmentSlot armour(int n) {
        return new EquipmentSlot[] {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD}
                [n - 36];
    }
}
