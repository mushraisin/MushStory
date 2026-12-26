package dev.mce.client.anim;

import dev.mce.data.model.Figure;
import dev.mce.runtime.anim.BodyPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * A copy of the player that only exists in a picture (D23): same skin, posed from outside. Scenes
 * and the pose editor use it; it is never added to the world, so nothing can touch it.
 */
public class Mannequin extends AbstractClientPlayer {
    protected final LocalPlayer real;
    private BodyPose pose = new BodyPose();

    public Mannequin(LocalPlayer real) {
        super(real.clientLevel, real.getGameProfile());
        this.real = real;
        dress();
    }

    /** Still a copy of this player in this world. */
    public boolean of(LocalPlayer player) {
        return real == player && clientLevel == player.clientLevel;
    }

    public void pose(BodyPose pose) {
        this.pose = pose;
    }

    BodyPose pose() {
        return pose;
    }

    /** Whether it is the player as they are, whatever character they play now. */
    public boolean themselves() {
        return false;
    }

    /** Whether it closes its eyes now and then like somebody alive. */
    protected boolean blinks() {
        return false;
    }

    /** What its face can do, or null for a face like that of the player. */
    protected FaceLook look() {
        return null;
    }

    /** The form of its body, or null for one like that of the player. */
    protected Figure figure() {
        return null;
    }

    /** How much taller than a player it is, if it has a form of its own. */
    protected float grown() {
        return 1;
    }

    protected ItemStack wears(EquipmentSlot slot) {
        return real.getItemBySlot(slot);
    }

    /** Takes over clothes, held items and skin layers. */
    public void dress() {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack item = wears(slot);
            if (getItemBySlot(slot) != item) setItemSlot(slot, item);
        }
        getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, real.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION));
        setMainArm(real.getMainArm());
    }

    @Override
    public PlayerSkin getSkin() {
        return real.getSkin();
    }

    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public boolean isCreative() {
        return false;
    }
}
