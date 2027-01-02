package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mce.client.play.BoardStage.Card;
import dev.mce.client.ui.Cuboids;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** What hangs on the wall of {@link BoardStage}: things on string, photos, sheets, scraps, and the wool between them. */
final class BoardArt {
    private static final ResourceLocation PAPER = ResourceLocation.withDefaultNamespace("textures/map/map_background.png");
    private static final ResourceLocation FLAME = ResourceLocation.withDefaultNamespace("textures/particle/flame.png");
    static final ResourceLocation WOOL = ResourceLocation.withDefaultNamespace("textures/block/white_wool.png");

    private BoardArt() {}

    static VertexConsumer of(MultiBufferSource to, ResourceLocation what) {
        return to.getBuffer(RenderType.entityCutoutNoCull(what));
    }

    static void card(PoseStack pose, MultiBufferSource to, Card c, ClueBook book, double w, double h, float clock) {
        ClueBook.Clue clue = book.all.get(c.id);
        int light = LightTexture.pack(IsleLook.DIM + 1 + Math.round(c.lift * 2), 0);
        pose.pushPose();
        pose.translate(c.x, c.y + h / 2 - 0.1, BoardStage.WALL);
        iron(pose, to, c);
        pose.translate(0, 0, 0.03 + c.lift * 0.22);
        // it hangs on its nail and swings a little when it is touched
        pose.mulPose(Axis.ZP.rotationDegrees(c.tilt * (clue == null ? 1.6f : 0.4f) + c.lift * 3 * Mth.sin(clock * 3.4f)));
        ResourceLocation photo = clue == null ? null : book.photos.of(c.id);
        if (clue == null) sheet(pose, of(to, PAPER), -0.12f, -0.17f, 0.24f, 0.2f, 0, light, 0xFFB0A898, 1); // a scrap of what was here
        else if (photo != null) {
            float pw = (float) Math.min(1.02, w * 0.86), ph = pw * 0.62f;
            sheet(pose, of(to, PAPER), -pw / 2, -ph + 0.05f, pw, ph, 0, light, 0xFFFFFFFF, 1);
            VertexConsumer v = of(to, photo);
            float x = pw / 2 - 0.05f, top = -0.01f, low = -ph + 0.1f;
            float u = 384f / PhotoStore.WIDE, k = 220f / PhotoStore.TALL;
            flat(pose, v, new float[] {-x, low, x, top}, 0.024f, new float[] {0, 24f / PhotoStore.TALL, u, 24f / PhotoStore.TALL + k * 0.9f}, light);
        } else if (!clue.item().isEmpty()) thing(pose, to, clue, light);
        else {
            float pw = (float) (w * 0.93), ph = (float) (h * 0.93);
            sheet(pose, of(to, PAPER), -pw / 2, -ph + 0.07f, pw, ph, 0.06f, light, 0xFFFFFFFF, 0.8f);
        }
        pose.popPose();
    }

    /** The thing itself on a piece of string. */
    private static void thing(PoseStack pose, MultiBufferSource to, ClueBook.Clue clue, int light) {
        Minecraft mc = Minecraft.getInstance();
        var model = mc.getItemRenderer().getModel(clue.item(), mc.level, null, 0);
        float size = 0.66f;
        for (int s = -1; s <= 1; s += 2)
            rope(pose, of(to, WOOL), new Vec3(0, 0, 0.06), new Vec3(s * 0.14, -0.2, 0.05), 0.008f, light, -1);
        pose.pushPose();
        pose.translate(0, -0.36, model.isGui3d() ? 0.18 : 0.06);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(size, size, size);
        mc.getItemRenderer()
                .renderStatic(
                        clue.item(), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, to, mc.level, 0);
        pose.popPose();
    }

    private static void iron(PoseStack pose, MultiBufferSource to, Card c) {
        pose.pushPose();
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        new Cuboids(to.getBuffer(Cuboids.world()), pose)
                .light(LightTexture.pack(IsleLook.DIM + 2 + Math.round(c.hot * 8), 0))
                .box("iron_block", -0.3f, -0.3f, 0, 0.6f, 0.6f, 2.3f)
                .box("iron_block", -0.75f, -0.75f, 2.3f + c.hot * 0.4f, 1.5f, 1.5f, 0.6f);
        pose.popPose();
    }

    /** Paper from its left lower corner; {@code curl} is how far its foot comes off the wall. */
    private static void sheet(
            PoseStack pose, VertexConsumer v, float x, float y, float w, float h, float curl, int light, int color, float part) {
        int n = curl > 0 ? 6 : 1;
        float in = 4 / 64f, all = 1 - 2 * in; // the edge of the map is not part of the paper
        for (int i = 0; i < n; i++) {
            float a = i / (float) n, b = (i + 1) / (float) n; // from the foot up
            float za = 0.02f + curl * (1 - a) * (1 - a), zb = 0.02f + curl * (1 - b) * (1 - b);
            float va = 1 - in - all * a * part, vb = 1 - in - all * b * part;
            corner(pose, v, x, y + h * a, za, in, va, light, color);
            corner(pose, v, x + w, y + h * a, za, 1 - in, va, light, color);
            corner(pose, v, x + w, y + h * b, zb, 1 - in, vb, light, color);
            corner(pose, v, x, y + h * b, zb, in, vb, light, color);
        }
    }

    static void flat(PoseStack pose, VertexConsumer v, float[] at, float z, float[] uv, int light) {
        corner(pose, v, at[0], at[1], z, uv[0], uv[3], light, -1);
        corner(pose, v, at[2], at[1], z, uv[2], uv[3], light, -1);
        corner(pose, v, at[2], at[3], z, uv[2], uv[1], light, -1);
        corner(pose, v, at[0], at[3], z, uv[0], uv[1], light, -1);
    }

    private static void corner(PoseStack pose, VertexConsumer v, float x, float y, float z, float u, float w, int light, int color) {
        v.addVertex(pose.last(), x, y, z)
                .setColor(color)
                .setUv(u, w)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose.last(), 0, 0, 1);
    }

    /** Wool that hangs a little between two places. */
    static void candle(PoseStack pose, MultiBufferSource to, Vec3 at, boolean burns, float tall, int i, double clock) {
        var s = net.minecraft.world.level.block.Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, burns);
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.scale(1.35f, tall, 1.35f);
        pose.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(s, pose, to, LightTexture.pack(burns ? 7 : IsleLook.DIM, 0), net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        pose.popPose();
        if (!burns) return;
        float beat = net.minecraft.util.Mth.sin((float) clock * 9 + i * 2.1f), size = 0.105f + 0.008f * beat;
        pose.pushPose();
        pose.translate(at.x, at.y + 0.5 * tall + 0.055, at.z);
        flat(pose, of(to, FLAME), new float[] {-size, -size, size, size * 1.15f}, 0, new float[] {0, 0, 1, 1}, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    static void rope(PoseStack pose, VertexConsumer v, Vec3 a, Vec3 b, float thick, int light, int color) {
        double far = a.distanceTo(b), sag = Math.min(0.3, far * 0.07);
        int n = Mth.clamp((int) (far * 9), 3, 40);
        Vec3 last = a, way = b.subtract(a), side = new Vec3(-way.y, way.x, 0).normalize().scale(thick);
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n;
            Vec3 next = a.lerp(b, t).add(0, -4 * t * (1 - t) * sag, 4 * t * (1 - t) * 0.05);
            float u = (i & 7) / 8f;
            band(pose, v, last, next, side, u, light, color);
            band(pose, v, last, next, new Vec3(0, 0, thick), u, light, color);
            last = next;
        }
    }

    private static void band(PoseStack pose, VertexConsumer v, Vec3 a, Vec3 b, Vec3 side, float u, int light, int color) {
        Vec3[] at = {a.subtract(side), b.subtract(side), b.add(side), a.add(side)};
        for (int i = 0; i < 4; i++)
            corner(
                    pose,
                    v,
                    (float) at[i].x,
                    (float) at[i].y,
                    (float) at[i].z,
                    i == 1 || i == 2 ? u + 0.125f : u,
                    i > 1 ? 0.2f : 0,
                    light,
                    color);
    }
}
