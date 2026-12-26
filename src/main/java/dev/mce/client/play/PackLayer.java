package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.data.model.Bag;
import dev.mce.runtime.bag.Carried;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** The backpack on the back of a player, seen by everybody (D102). */
public final class PackLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private final Map<Bag.Look, ModelPart> models = new EnumMap<>(Bag.Look.class);

    public PackLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> of) {
        super(of);
        for (Bag.Look l : Bag.Look.values()) models.put(l, model(l));
    }

    /** The boxes lie in the pictures as {@code tools/make_bags.py} unfolds them. */
    private static ModelPart model(Bag.Look look) {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        if (look == Bag.Look.CLOTH) {
            root.addOrReplaceChild(
                    "sack",
                    CubeListBuilder.create().texOffs(0, 0).addBox(0, 0, -3, 2, 6, 6),
                    PartPose.offsetAndRotation(2, 7.5f, 2.05f, 0, (float) -Math.PI / 2, 0));
            for (float z : new float[] {-2.9f, 1.9f})
                root.addOrReplaceChild(
                        "strap" + z,
                        CubeListBuilder.create().texOffs(0, 14).addBox(-0.5f, 0, 0, 1, 14, 1),
                        PartPose.offsetAndRotation(-4, -0.2f, z, 0, 0, -0.72f));
            return LayerDefinition.create(mesh, 64, 48).bakeRoot();
        }
        CubeListBuilder all = CubeListBuilder.create()
                .texOffs(0, 0)
                .addBox(-4, 1, 2.1f, 8, 10, 4)
                .texOffs(0, 14)
                .addBox(-4.5f, 0, 1.7f, 9, 4, 5)
                .texOffs(24, 0)
                .addBox(-3, 6, 5.6f, 6, 4, 2);
        if (look != Bag.Look.LEATHER)
            all.texOffs(40, 0).addBox(-5.8f, 5, 2.8f, 2, 5, 3).texOffs(40, 0).addBox(3.8f, 5, 2.8f, 2, 5, 3);
        if (look == Bag.Look.TRAVELLER) all.texOffs(28, 14).addBox(-5, -3, 2.6f, 10, 3, 3);
        root.addOrReplaceChild("pack", all, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 48).bakeRoot();
    }

    @Override
    public void render(
            PoseStack pose,
            MultiBufferSource to,
            int light,
            AbstractClientPlayer p,
            float swing,
            float much,
            float partial,
            float age,
            float yaw,
            float pitch) {
        if (p.isInvisible()) return;
        Carried c = Carried.of(p);
        c.pack(c.back()).ifPresent(k -> {
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            var file = ResourceLocation.fromNamespaceAndPath("mce", "textures/entity/bag/" + k.look().id + ".png");
            models.get(k.look())
                    .render(
                            pose,
                            to.getBuffer(RenderType.entityCutoutNoCull(file)),
                            light,
                            LivingEntityRenderer.getOverlayCoords(p, 0));
            pose.popPose();
        });
    }
}
