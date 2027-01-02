package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.SkinEvent;
import dev.mce.client.Young;
import dev.mce.client.anim.FaceLook;
import dev.mce.client.anim.Mannequin;
import dev.mce.data.model.FaceDef;
import dev.mce.data.model.Figure;
import dev.mce.data.model.NpcDef;
import dev.mce.runtime.npc.Worn;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** Somebody with the skin and the face from a character document, for the pictures of the editor (D56). */
final class SkinDoll extends Mannequin {
    private PlayerSkin skin;
    private FaceLook face;
    private Figure figure = Figure.USUAL;
    private float grown = 1;
    private ItemStack hand, offhand; // null while it is being made
    private Map<EquipmentSlot, ItemStack> worn;

    SkinDoll(LocalPlayer real) {
        super(real);
    }

    /** Closes its eyes now and then; not while it is posed. */
    boolean alive = true;

    /** What the character always holds, by its document. */
    void holds(JsonObject npc) {
        hand = thing(Suggest.text(npc, "mainhand"));
        offhand = thing(Suggest.text(npc, "offhand"));
        List<ResourceLocation> on = new ArrayList<>();
        if (npc.get("wears") instanceof JsonArray all)
            for (JsonElement e : all) {
                ResourceLocation i = ResourceLocation.tryParse(e.getAsString());
                if (i != null && BuiltInRegistries.ITEM.containsKey(i)) on.add(i);
            }
        worn = Worn.of(on);
        dress();
    }

    private static ItemStack thing(String id) {
        ResourceLocation i = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        return i == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(i));
    }

    void wear(JsonObject model) {
        wear(texture(model), model.has("slim") && model.get("slim").getAsBoolean(), FaceEdit.read(model));
        form(
                Young.figure(Suggest.text(model, "skin"), Figure.named(Suggest.text(model, "bust"))),
                model.has("height") ? (float) (model.get("height").getAsDouble() / NpcDef.TALL) : 1);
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

    /** @param grown how much larger than a player */
    void form(Figure figure, float grown) {
        this.figure = figure;
        this.grown = grown;
    }

    @Override
    protected float grown() {
        return grown;
    }

    /** How tall it is, for the picture. */
    float tall() {
        return 1.9f * grown;
    }

    @Override
    protected Figure figure() {
        return figure;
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
        ItemStack s = slot == EquipmentSlot.MAINHAND ? hand : slot == EquipmentSlot.OFFHAND ? offhand : worn == null ? null : worn.get(slot);
        return s == null ? ItemStack.EMPTY : s;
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
