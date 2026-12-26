package dev.mce.client.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;

/** The game zooms in on whoever is slow. When a story slows the player down the view stays as it is. */
public final class SteadyFov {
    private SteadyFov() {}

    public static void on(ComputeFovModifierEvent e) {
        AttributeInstance speed = e.getPlayer().getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double add = speed.getBaseValue(), part = 1, times = 1;
        boolean ours = false;
        for (AttributeModifier m : speed.getModifiers()) {
            if (m.id().getNamespace().equals("mce")) {
                ours = true;
                continue;
            }
            switch (m.operation()) {
                case ADD_VALUE -> add += m.amount();
                case ADD_MULTIPLIED_BASE -> part += m.amount();
                case ADD_MULTIPLIED_TOTAL -> times *= 1 + m.amount();
            }
        }
        double walk = e.getPlayer().getAbilities().getWalkingSpeed();
        if (!ours || walk <= 0) return;
        float k = (float) ((add * part * times / walk + 1) / (speed.getValue() / walk + 1));
        float much = Minecraft.getInstance().options.fovEffectScale().get().floatValue();
        e.setNewFovModifier(Mth.lerp(much, 1, e.getFovModifier() * k));
    }
}
