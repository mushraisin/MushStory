package dev.mce.runtime.play;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** What skills give through the attributes of the game (D109). */
final class GrowGifts {
    /** So are they called, besides the one of whom they come from. */
    static final String MOD = "grow/";
    /** Where a gift goes by the game itself: the attribute, and how much of it one is. */
    private record Way(Holder<Attribute> to, AttributeModifier.Operation how, double one) {}

    private static final Map<String, Way> WAYS = new HashMap<>();

    private static void way(String what, Holder<Attribute> to, double one) {
        WAYS.put(what, new Way(to, AttributeModifier.Operation.ADD_VALUE, one));
    }

    private static void part(String what, Holder<Attribute> to, double one) {
        WAYS.put(what, new Way(to, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, one));
    }

    static {
        way("health", Attributes.MAX_HEALTH, 2);
        way("armor", Attributes.ARMOR, 1);
        way("reach", Attributes.BLOCK_INTERACTION_RANGE, 1);
        way("far", Attributes.ENTITY_INTERACTION_RANGE, 1);
        way("fall", Attributes.SAFE_FALL_DISTANCE, 1);
        way("breath", Attributes.OXYGEN_BONUS, 1);
        way("knock", Attributes.KNOCKBACK_RESISTANCE, 0.01);
        way("push", Attributes.ATTACK_KNOCKBACK, 1);
        way("swim", Attributes.WATER_MOVEMENT_EFFICIENCY, 0.01);
        way("step", Attributes.STEP_HEIGHT, 1);
        way("luck", Attributes.LUCK, 1);
        part("speed", Attributes.MOVEMENT_SPEED, 0.01);
        part("jump", Attributes.JUMP_STRENGTH, 0.01);
        part("power", Attributes.ATTACK_DAMAGE, 0.01);
        part("strike", Attributes.ATTACK_SPEED, 0.01);
        part("mining", Attributes.BLOCK_BREAK_SPEED, 0.01);
        part("sneak", Attributes.SNEAKING_SPEED, 0.01);
        part("burn", Attributes.BURNING_TIME, -0.01);
    }

    private GrowGifts() {}

    private static Optional<Way> way(String what) {
        if (WAYS.containsKey(what)) return Optional.of(WAYS.get(what));
        ResourceLocation id = what.contains(":") ? ResourceLocation.tryParse(what) : null;
        return id == null
                ? Optional.empty()
                : BuiltInRegistries.ATTRIBUTE
                        .getHolder(id)
                        .map(h -> new Way(h, AttributeModifier.Operation.ADD_VALUE, 1));
    }

    private static ResourceLocation mod(String by, String what) {
        return ResourceLocation.fromNamespaceAndPath("mce", by + what.replace(':', '/'));
    }

    static void give(ServerPlayer p, String by, Map<String, Double> gives) {
        gives.forEach((what, much) -> way(what).map(w -> p.getAttribute(w.to)).ifPresent(a -> {
            Way w = way(what).orElseThrow();
            a.addOrUpdateTransientModifier(new AttributeModifier(mod(by, what), much * w.one, w.how));
        }));
    }

    /** Others instead of these; hearts that stay are not lost on the way. */
    static void change(ServerPlayer p, String by, Map<String, Double> gives, Map<String, Double> to) {
        clear(p, by, gives);
        gives.putAll(to);
        give(p, by, gives);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void clear(ServerPlayer p, String by, Map<String, Double> gives) {
        for (String what : gives.keySet())
            way(what).map(w -> p.getAttribute(w.to)).ifPresent(a -> a.removeModifier(mod(by, what)));
        gives.clear();
    }
}
