package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.runtime.bag.Carried;
import dev.mce.runtime.bag.Loops;
import dev.mce.runtime.play.Handlights;
import java.util.function.BiPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** The belt of a player and what hangs on it, seen by everybody (D154). */
public final class BeltLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private final ModelPart model;
    private final BiPredicate<AbstractClientPlayer, ItemStack> burns;

    /** @param burns whether a light on the belt of this player gives light now */
    BeltLayer(
            RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> of,
            BiPredicate<AbstractClientPlayer, ItemStack> burns) {
        super(of);
        this.burns = burns;
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot()
                .addOrReplaceChild(
                        "belt",
                        CubeListBuilder.create()
                                .texOffs(0, 0)
                                .addBox(-4.5f, 9.6f, -2.5f, 9, 2, 5)
                                .texOffs(0, 8)
                                .addBox(-1.5f, 9.1f, -3.1f, 3, 3, 1),
                        PartPose.ZERO);
        model = LayerDefinition.create(mesh, 64, 48).bakeRoot();
    }

    /** Belts of other mods and of the author look like the one of leather. */
    private static ResourceLocation file(ItemStack belt) {
        var id = BuiltInRegistries.ITEM.getKey(belt.getItem());
        String of = id.getNamespace().equals("mce") && !id.getPath().equals("strap") ? id.getPath() : "leather_belt";
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/entity/bag/" + of + ".png");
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
        Carried c = Carried.of(p);
        if (p.isInvisible() || c.belt().isEmpty()) return;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        boolean wide = !p.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                || !p.getItemBySlot(EquipmentSlot.LEGS).isEmpty();
        pose.pushPose();
        if (wide) pose.scale(1.2f, 1, 1.32f); // over the armour
        model.render(
                pose,
                to.getBuffer(RenderType.entityCutoutNoCull(file(c.belt()))),
                light,
                LivingEntityRenderer.getOverlayCoords(p, 0));
        pose.popPose();
        int lights = 0, weapons = 0;
        for (ItemStack s : c.hung()) {
            boolean lamp = Loops.shines(s) > 0 || Handlights.own(s), shines = lamp && burns.test(p, s);
            hang(pose, to, light, p, shines ? s : Handlights.out(s), lamp, shines, lamp ? lights++ : weapons++, wide ? 0.9f : 0);
        }
        pose.popPose();
    }

    /** Lights at the right hip, weapons at the left with the point down and back; a second one further behind. */
    private static void hang(
            PoseStack pose,
            MultiBufferSource to,
            int light,
            AbstractClientPlayer p,
            ItemStack s,
            boolean lamp,
            boolean shines,
            int n,
            float out) {
        pose.pushPose();
        int side = lamp ? -1 : 1;
        pose.translate(side * (4.9f + out) / 16, (lamp ? 13.2f : 12.5f) / 16, (-0.6f + n * 2.6f) / 16);
        pose.mulPose(Axis.YP.rotationDegrees(90));
        pose.mulPose(Axis.ZP.rotationDegrees(lamp ? 180 : 100));
        float k = lamp ? 0.4f : 0.72f;
        pose.scale(k, k, k);
        Minecraft.getInstance()
                .getItemRenderer()
                .renderStatic(
                        p,
                        s,
                        ItemDisplayContext.FIXED,
                        false,
                        pose,
                        to,
                        p.level(),
                        shines ? LightTexture.FULL_BRIGHT : light,
                        OverlayTexture.NO_OVERLAY,
                        p.getId() + n);
        pose.popPose();
    }
}
