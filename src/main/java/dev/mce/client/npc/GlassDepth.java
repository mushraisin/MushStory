package dev.mce.client.npc;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.runtime.npc.NpcEntity;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Tells the world where a glass body is, after its colours are there. The type of the game for bodies that shine leaves
 * no depth behind, so water, drawn later, covered a moth that was in front of it (D140).
 */
final class GlassDepth extends GeoRenderLayer<NpcEntity> {
    private final Predicate<NpcEntity> glass;

    GlassDepth(GeoRenderer<NpcEntity> renderer, Predicate<NpcEntity> glass) {
        super(renderer);
        this.glass = glass;
    }

    @Override
    public void render(
            PoseStack pose,
            NpcEntity npc,
            BakedGeoModel model,
            RenderType type,
            MultiBufferSource buffers,
            VertexConsumer to,
            float partial,
            int light,
            int overlay) {
        if (type == null || !glass.test(npc)) return;
        RenderType depth = Types.DEPTH.apply(getTextureResource(npc));
        getRenderer().reRender(model, pose, buffers, npc, depth, buffers.getBuffer(depth), partial, light, overlay, -1);
    }

    private static final class Types extends RenderStateShard {
        static final Function<ResourceLocation, RenderType> DEPTH = Util.memoize(picture -> RenderType.create(
                "mce_glass_depth",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new TextureStateShard(picture, false, false))
                        .setCullState(NO_CULL)
                        .setWriteMaskState(DEPTH_WRITE)
                        .setOverlayState(OVERLAY)
                        .createCompositeState(false)));

        private Types() {
            super("", () -> {}, () -> {});
        }
    }
}
