package dev.mce.client.npc;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.Folds;
import dev.mce.runtime.anim.Build;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;

/** The armour of a character: it bends with the body and is as large as it. */
final class NpcArmor
        extends HumanoidArmorLayer<NpcEntity, PlayerModel<NpcEntity>, HumanoidArmorModel<NpcEntity>> {
    private final ClientNpcs npcs;
    private final ClientAnims anims;

    NpcArmor(
            RenderLayerParent<NpcEntity, PlayerModel<NpcEntity>> of,
            EntityRendererProvider.Context ctx,
            boolean slim,
            ClientNpcs npcs,
            ClientAnims anims) {
        super(
                of,
                new HumanoidArmorModel<>(
                        ctx.bakeLayer(slim ? ModelLayers.PLAYER_SLIM_INNER_ARMOR : ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(
                        ctx.bakeLayer(slim ? ModelLayers.PLAYER_SLIM_OUTER_ARMOR : ModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager());
        this.npcs = npcs;
        this.anims = anims;
    }

    @Override
    public void render(
            PoseStack pose, MultiBufferSource buffers, int light, NpcEntity npc, float limb, float limbAmount, float partial, float age,
            float headYaw, float headPitch) {
        Build build = Build.of(npcs.grown(npc));
        var bent = anims.pose(npc, partial);
        bent.build(build);
        for (var m : java.util.List.of(innerModel, outerModel)) {
            Folds.form(m, npcs.figure(npc), build);
            Folds.apply(m, bent);
        }
        super.render(pose, buffers, light, npc, limb, limbAmount, partial, age, headYaw, headPitch);
    }
}
