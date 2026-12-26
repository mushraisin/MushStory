package dev.mce.runtime.bag;

import dev.mce.data.model.Bag;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** A backpack: worn on the back, with cells of its own. What is in it goes where it goes. */
public final class PackItem extends Item {
    public final Bag.Pack pack;

    PackItem(Bag.Pack pack) {
        super(new Properties().stacksTo(1));
        this.pack = pack;
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    /** Puts it on; the one that was worn comes into the hand. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        Carried c = Carried.of(p);
        if (c.rules() == null) return InteractionResultHolder.pass(held);
        p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, 0.9f);
        if (!(p instanceof ServerPlayer s)) return InteractionResultHolder.consume(held);
        ItemStack was = c.back();
        c.back(held.copy());
        s.syncData(Bags.CARRIED);
        return InteractionResultHolder.consume(was);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext context, List<Component> out, TooltipFlag flag) {
        out.add(Component.translatable("mce.bag.cells", pack.width() * pack.height())
                .withStyle(ChatFormatting.GRAY));
        var in = s.getOrDefault(Bags.PACKED.get(), List.<Packed>of());
        for (int i = 0; i < Math.min(5, in.size()); i++) {
            ItemStack o = in.get(i).stack();
            out.add(Component.translatable("container.shulkerBox.itemCount", o.getHoverName(), o.getCount())
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (in.size() > 5)
            out.add(Component.translatable("container.shulkerBox.more", in.size() - 5)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
