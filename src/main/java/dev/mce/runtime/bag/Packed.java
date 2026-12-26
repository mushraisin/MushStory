package dev.mce.runtime.bag;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;

/** A stack inside a backpack and where it lies there. Never changed: it is part of another item. */
public record Packed(int x, int y, boolean turned, ItemStack stack) {
    public static final Codec<Packed> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.INT.fieldOf("x").forGetter(Packed::x),
                    Codec.INT.fieldOf("y").forGetter(Packed::y),
                    Codec.BOOL.optionalFieldOf("turned", false).forGetter(Packed::turned),
                    ItemStack.CODEC.fieldOf("stack").forGetter(Packed::stack))
            .apply(i, Packed::new));

    @Override
    public boolean equals(Object o) {
        return o instanceof Packed p && p.x == x && p.y == y && p.turned == turned && ItemStack.matches(p.stack, stack);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * x + y) + ItemStack.hashItemAndComponents(stack);
    }
}
