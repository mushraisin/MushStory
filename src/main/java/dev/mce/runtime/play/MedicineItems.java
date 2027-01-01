package dev.mce.runtime.play;

import dev.mce.data.model.Medicines;
import dev.mce.data.model.Wounds.Cure;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The items of {@link Medicines} and their page in the creative inventory (D98). */
public final class MedicineItems {
    /** A first-aid kit is enough for so many wounds. */
    private static final int USES = 4;

    private MedicineItems() {}

    public static void register(String modId, IEventBus modBus) {
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        DeferredRegister<CreativeModeTab> tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, modId);
        List<Supplier<Item>> all = Medicines.KIT.stream()
                .<Supplier<Item>>map(c -> items.register(c.item().getPath(), () -> new Medicine(c)))
                .toList();
        if (dev.mce.core.Ready.here()) tabs.register(
                "medicines",
                () -> CreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.mce.medicines"))
                        .icon(() -> new ItemStack(all.get(all.size() - 6).get()))
                        .displayItems((params, out) -> all.forEach(i -> out.accept(i.get())))
                        .build());
        items.register(modBus);
        tabs.register(modBus);
    }

    /** The recipes of all medicines are in the book from now on. */
    static void teach(ServerPlayer p) {
        p.awardRecipesByKey(Medicines.KIT.stream()
                .map(Cure::item)
                .filter(i -> !p.getRecipeBook().contains(i))
                .toList());
    }

    private static final class Medicine extends Item {
        private final Cure cure;

        Medicine(Cure cure) {
            super(
                    cure.item().getPath().equals("first_aid_kit")
                            ? new Properties().durability(USES)
                            : new Properties().stacksTo(16));
            this.cure = cure;
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity who) {
            return cure.taken() ? (int) (cure.seconds() * 20) : 0;
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return cure.taken() ? UseAnim.DRINK : UseAnim.NONE;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player who, InteractionHand hand) {
            if (!cure.taken()) return super.use(level, who, hand);
            who.startUsingItem(hand);
            return InteractionResultHolder.consume(who.getItemInHand(hand));
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
            if (who instanceof ServerPlayer p) Doctor.taken(p, BuiltInRegistries.ITEM.getKey(this));
            stack.consume(1, who);
            return stack;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable(getDescriptionId() + ".about").withStyle(ChatFormatting.GRAY));
        }
    }
}
