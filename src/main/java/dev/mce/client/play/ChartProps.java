package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.phys.Vec3;

/** What lies on the table beside the map: candles, a compass, a book (D131). */
final class ChartProps {
    private static final ResourceLocation FLAME = ResourceLocation.withDefaultNamespace("textures/particle/flame.png");

    /** Where the candles stand, in parts of the map. */
    private static final double[][] CANDLES = {{-0.2, 0.3}, {1.2, 0.66}};

    private final float cells, size, table;

    ChartProps(int cells, String look) {
        this.cells = cells;
        size = cells * 0.17f;
        table = look.equals("paper") ? 0 : ChartMesh.TABLE;
    }

    private Vec3 on(double x, double z) {
        return new Vec3(x * cells, table, z * cells);
    }

    /** The flame. */
    Vec3 candle(int i) {
        return on(CANDLES[i][0], CANDLES[i][1]).add(0, size * 0.62, 0);
    }

    /** The flames are pictures: each is a dot of the game, with a glow around it. */
    void flames(GuiGraphics g, ChartStage stage, float alpha) {
        for (int i = 0; i < CANDLES.length; i++) {
            Vec3 at = stage.seen(candle(i));
            if (at.z <= 0) continue;
            float k = Math.max(5, stage.height() * size * 0.42f / (float) at.z);
            double beat =
                    1 + 0.06 * Math.sin(HeroFigure.ticks() / 3 + i * 2) + 0.04 * Math.sin(HeroFigure.ticks() / 1.7);
            FarLook.glow(g, (int) at.x, (int) at.y, (int) (k * 3.4 * beat), 0xFFFF9C3C, 0.42f * alpha);
            g.pose().pushPose();
            g.pose().translate(at.x - k / 2, at.y - k * 0.62 * beat, 0);
            g.pose().scale(k / 8, (float) (k / 8 * beat), 1);
            RenderSystem.enableBlend();
            g.setColor(1, 1, 1, alpha);
            g.blit(FLAME, 0, 0, 0, 0, 8, 8, 8, 8);
            g.setColor(1, 1, 1, 1);
            g.pose().popPose();
        }
    }

    void draw(PoseStack pose, MultiBufferSource to) {
        for (int i = 0; i < CANDLES.length; i++) {
            var candle = Blocks.CANDLE
                    .defaultBlockState()
                    .setValue(CandleBlock.CANDLES, 3 - i)
                    .setValue(CandleBlock.LIT, true);
            Vec3 at = on(CANDLES[i][0], CANDLES[i][1]);
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(Axis.YP.rotationDegrees(25 + 70 * i));
            pose.scale(size, size, size);
            pose.translate(-0.5, 0, -0.5);
            Minecraft.getInstance()
                    .getBlockRenderer()
                    .renderSingleBlock(candle, pose, to, LightTexture.pack(13, 0), OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        lies(Items.COMPASS, -0.24, 0.66, 24, pose, to);
        lies(Items.WRITABLE_BOOK, 1.22, 0.22, -18, pose, to);
        lies(Items.SPYGLASS, 1.24, 0.42, 40, pose, to);
    }

    private void lies(Item what, double x, double z, float turn, PoseStack pose, MultiBufferSource to) {
        var mc = Minecraft.getInstance();
        Vec3 at = on(x, z);
        pose.pushPose();
        pose.translate(at.x, at.y + size * 0.03, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(size * 0.85f, size * 0.85f, size * 0.85f);
        mc.getItemRenderer()
                .renderStatic(
                        new ItemStack(what),
                        ItemDisplayContext.FIXED,
                        LightTexture.pack(9, 0),
                        OverlayTexture.NO_OVERLAY,
                        pose,
                        to,
                        mc.level,
                        0);
        pose.popPose();
    }
}
