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

/** A belt gives slots at hand while it is worn (D154). One without loops is a strap: it is used up and gives one. */
public final class BeltItem extends Item {
    public final Bag.Belt belt;

    BeltItem(Bag.Belt belt) {
        super(new Properties().stacksTo(belt.loops().isEmpty() ? 16 : 1));
        this.belt = belt;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        Carried c = Carried.of(p);
        boolean strap = belt.loops().isEmpty();
        if (c.rules() == null || strap && !c.sews()) return InteractionResultHolder.pass(held);
        p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, strap ? 1.4f : 1.1f);
        if (!(p instanceof ServerPlayer s)) return InteractionResultHolder.consume(held);
        ItemStack out;
        if (strap) {
            c.sew();
            held.consume(1, p);
            out = held;
        } else {
            out = c.belt();
            c.belt(held.copy());
        }
        s.syncData(Bags.CARRIED);
        return InteractionResultHolder.consume(out);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext context, List<Component> out, TooltipFlag flag) {
        if (belt.loops().isEmpty())
            out.add(Component.translatable("mce.belt.strap").withStyle(ChatFormatting.GRAY));
        for (Bag.Loop k : belt.loops())
            out.add(Component.translatable("mce.belt.loop." + k.id).withStyle(ChatFormatting.GRAY));
    }
}
