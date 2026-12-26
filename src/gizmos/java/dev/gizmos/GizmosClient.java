package dev.gizmos;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** How the things of {@link Gizmos} look: tinted by their own data, so lost data is seen at once. */
@Mod(value = Gizmos.ID, dist = Dist.CLIENT)
public final class GizmosClient {
    public GizmosClient(IEventBus bus) {
        bus.addListener(
                RegisterColorHandlersEvent.Item.class,
                e -> e.register(
                        (stack, layer) -> 0xFF000000 | stack.getOrDefault(Gizmos.COLOR.get(), 0xFFFFFF),
                        Gizmos.GAUGE.get()));
        bus.addListener(RegisterMenuScreensEvent.class, e -> e.register(Gizmos.PRESS.get(), PressScreen::new));
        bus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> {
            e.registerBlockEntityRenderer(Gizmos.ORB_DATA.get(), c -> new OrbRenderer());
            e.registerEntityRenderer(Gizmos.DRONE.get(), DroneRenderer::new);
        });
    }

    private static final class PressScreen extends AbstractContainerScreen<Gizmos.Press> {
        private static final ResourceLocation PICTURE =
                ResourceLocation.fromNamespaceAndPath(Gizmos.ID, "textures/gui/press.png");

        PressScreen(Gizmos.Press menu, Inventory inv, Component title) {
            super(menu, inv, title);
            imageWidth = 200;
            imageHeight = 186;
            inventoryLabelY = 92;
            inventoryLabelX = 20;
        }

        @Override
        protected void init() {
            super.init();
            addRenderableWidget(
                    Button.builder(Component.literal("Mode"), b -> b.setMessage(Component.literal("Mode 2")))
                            .bounds(leftPos + 74, topPos + 64, 60, 20)
                            .build());
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            super.render(g, mx, my, partial);
            renderTooltip(g, mx, my);
        }

        @Override
        protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
            g.blit(PICTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        }
    }

    /** A small cube of white wool in a colour. */
    private static void cube(PoseStack pose, MultiBufferSource buffers, int color, float size, int light) {
        var mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(Blocks.WHITE_CONCRETE.defaultBlockState());
        pose.pushPose();
        pose.scale(size, size, size);
        pose.translate(-0.5, 0, -0.5);
        var out = buffers.getBuffer(RenderType.entitySolid(TextureAtlas.LOCATION_BLOCKS));
        var random = net.minecraft.util.RandomSource.create(1);
        for (var side : net.minecraft.core.Direction.values())
            for (var quad : model.getQuads(null, side, random))
                out.putBulkData(
                        pose.last(),
                        quad,
                        (color >> 16 & 255) / 255f,
                        (color >> 8 & 255) / 255f,
                        (color & 255) / 255f,
                        1,
                        light,
                        OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static final class OrbRenderer implements BlockEntityRenderer<Gizmos.OrbData> {
        @Override
        public void render(
                Gizmos.OrbData o, float partial, PoseStack pose, MultiBufferSource buffers, int light, int over) {
            pose.pushPose();
            pose.translate(0.5, 0.2, 0.5);
            cube(pose, buffers, o.color, 0.6f, light);
            pose.popPose();
        }
    }

    private static final class DroneRenderer extends EntityRenderer<Gizmos.Drone> {
        DroneRenderer(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        public void render(
                Gizmos.Drone d, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            cube(pose, buffers, d.color(), 0.5f, light);
            pose.pushPose();
            pose.translate(0, 0.5, 0);
            cube(pose, buffers, 0x222222, 0.25f, light);
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(Gizmos.Drone d) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
