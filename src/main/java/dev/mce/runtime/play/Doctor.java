package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Inner;
import dev.mce.data.model.Medicines;
import dev.mce.data.model.Wounds.Cure;
import dev.mce.runtime.story.Actions;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** What a medicine does to the whole of a player (D98); wounds are up to {@link WoundsRun}. */
final class Doctor {
    private Doctor() {}

    /** Somebody has drunk a medicine of the mod. It helps against fear without any wounds too. */
    static void taken(ServerPlayer p, ResourceLocation item) {
        if (MceServices.get().progress().own("wounds").of(p.getUUID(), "") instanceof WoundsRun r) {
            r.what.with(item).ifPresent(c -> r.give(p, c, null));
            return;
        }
        Medicines.KIT.stream()
                .filter(c -> c.item().equals(item))
                .findFirst()
                .ifPresent(c -> give(p, c, "mce:medicine"));
    }

    static void give(ServerPlayer p, Cure c, String where) {
        if (c.hearts() > 0) p.heal(c.hearts());
        c.potion()
                .flatMap(BuiltInRegistries.MOB_EFFECT::getHolder)
                .ifPresent(e -> p.addEffect(new MobEffectInstance(e, (int) (c.time() * 20), 0, false, false, true)));
        if (c.calm() > 0 && MceServices.get().progress().own("fear").of(p.getUUID(), "") != null)
            Actions.run(p, List.of(calmer(c.calm())), where);
        Actions.run(p, c.then(), where);
    }

    private static Inner.Fear calmer(int much) {
        return new Inner.Fear(true, -much, 60, 25, Optional.empty(), true, List.of(), false, List.of());
    }

    /** One of these is used up, wherever the player has it; a case lasts for several times. */
    static boolean spend(ServerPlayer p, ResourceLocation item) {
        ItemStack held = p.getMainHandItem();
        if (!is(held, item)) held = p.getOffhandItem();
        if (!is(held, item))
            held = p.getInventory().items.stream()
                    .filter(s -> is(s, item))
                    .findFirst()
                    .orElse(ItemStack.EMPTY);
        if (held.isEmpty()) return false;
        if (held.isDamageableItem()) held.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
        else held.consume(1, p);
        return true;
    }

    private static boolean is(ItemStack s, ResourceLocation item) {
        return !s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).equals(item);
    }
}
