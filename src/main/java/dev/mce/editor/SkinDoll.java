package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.SkinEvent;
import dev.mce.client.anim.FaceLook;
import dev.mce.client.anim.Mannequin;
import dev.mce.data.model.FaceDef;
import net.minecraft.Util;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** Somebody with the skin and the face from a character document, for the pictures of the editor (D56). */
final class SkinDoll extends Mannequin {
    private PlayerSkin skin;
    private FaceLook face;

    SkinDoll(LocalPlayer real) {
        super(real);
    }

    /** Closes its eyes now and then; not while it is posed. */
    boolean alive = true;

    void wear(JsonObject model) {
        wear(texture(model), model.has("slim") && model.get("slim").getAsBoolean(), FaceEdit.read(model));
    }

    /** @param known null while the picture is on its way */
    void wear(ResourceLocation known, boolean slim, FaceDef has) {
        ResourceLocation texture = known != null ? known : DefaultPlayerSkin.getDefaultTexture();
        PlayerSkin.Model arms = slim ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE;
        if (skin == null || !skin.texture().equals(texture) || skin.model() != arms)
            skin = new PlayerSkin(texture, null, null, null, arms, true);
        face = new FaceLook(true, true, true, FaceDef.Marks.NONE, FaceDef.Colors.NONE).and(has);
        tickCount = (int) (Util.getMillis() / 50 % 1_000_000); // it stands in no world that would count for it
    }

    /** The picture of the skin; the usual one while it is on its way. */
    static ResourceLocation texture(JsonObject model) {
        String named = model.has("skin") ? model.get("skin").getAsString() : "default";
        ResourceLocation found = NeoForge.EVENT_BUS.post(new SkinEvent(named)).texture();
        return found != null ? found : DefaultPlayerSkin.getDefaultTexture();
    }

    @Override
    protected FaceLook look() {
        return face;
    }

    @Override
    protected boolean blinks() {
        return alive;
    }

    @Override
    protected ItemStack wears(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void dress() {
        super.dress();
        getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7F); // every layer of the skin
    }

    @Override
    public PlayerSkin getSkin() {
        return skin != null ? skin : super.getSkin();
    }
}
