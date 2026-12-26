package dev.mce.client.play;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Somebody by the fire. */
final class CampGuest {
    /** @see dev.mce.data.model.Ties */
    String step;

    String npc, called;
    int entity;
    boolean talk, talked;
    /** How close they are, and how close the picture says they are. */
    double much, shown;

    CampSky.Sign sign;

    Entity body() {
        return Minecraft.getInstance().level.getEntity(entity);
    }
}
