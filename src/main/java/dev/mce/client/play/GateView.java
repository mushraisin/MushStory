package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.stage.GateBlock;
import dev.mce.runtime.stage.GateEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The still water in a gate (D231): it stands like a wall, rings go over it, sparks rise before it. */
final class GateView implements BlockEntityRenderer<GateEntity> {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    /** One dot of the water is a sixteenth of a block, as in every texture. */
    private static final int LEFT = -5, RIGHT = 21, FOOT = 3, TOP = 42;

    private static final double SEEN = 64, NEAR = 7;
    private static final Lamp SHINE = Moth.lamp(0xFFFFFF, 0.9, 8, 0.6);

    private final PlayTools tools;

    GateView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    public int getViewDistance() {
        return (int) SEEN;
    }

    @Override
    public AABB getRenderBoundingBox(GateEntity g) {
        return new AABB(g.getBlockPos()).inflate(1.2, 0, 1.2).expandTowards(0, 2, 0);
    }

    @Override
    public void render(GateEntity g, float partial, PoseStack pose, MultiBufferSource to, int light, int overlay) {
        if (!g.leads()) return; // an empty arch
        Minecraft mc = Minecraft.getInstance();
        BlockPos b = g.getBlockPos();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition(), middle = Vec3.atLowerCornerOf(b).add(0.5, 1.35, 0.5);
        double t = HeroFigure.ticks() / 20 + (b.hashCode() & 63), far = middle.distanceTo(eye);
        float near = mc.player == null ? 0 : (float) Mth.clamp((NEAR - mc.player.getPosition(partial).distanceTo(middle)) / NEAR, 0, 1);
        Direction faces = g.getBlockState().getValue(GateBlock.FACING);
        Vector3f at = middle.subtract(eye).toVector3f();
        tools.lights().add(g, at, new Vector3f(0, 1, 0), SHINE.with(SHINE.power() * (0.75 + 0.25 * near + 0.06 * Math.sin(t * 1.3)), g.color()));
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-faces.toYRot()));
        pose.translate(-0.5, 0, 0);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        water(pose.last(), to.getBuffer(RenderType.entityTranslucentEmissive(WHITE)), g.color(), t, near, far > 28 ? 2 : 1);
        pose.popPose();
    }

    /** @param dot how many dots are drawn as one; far away nobody sees the single ones */
    private static void water(PoseStack.Pose pose, VertexConsumer to, int color, double t, float near, int dot) {
        double ring = t * 0.55 % 1;
        for (int y = FOOT; y < TOP; y += dot)
            for (int x = LEFT; x < RIGHT; ) {
                int c = dot(x, y, color, t, near, ring), from = x;
                x += dot;
                while (x < RIGHT && dot(x, y, color, t, near, ring) == c) x += dot; // equal ones are one strip
                quad(pose, to, from, y, x, y + dot, c);
            }
    }

    private static int dot(int x, int y, int color, double t, float near, double ring) {
        double dx = (x - 7.5) / 12, dy = (y - 22) / 19.0, far = Math.sqrt(dx * dx + dy * dy);
        double wave = Math.sin(x * 0.55 + t * 0.9 + Math.sin(y * 0.21 - t * 0.6) * 2.2)
                + Math.sin(y * 0.42 - t * 1.25 + Math.sin(x * 0.33 + t * 0.4) * 1.6);
        double light = 0.20 + 0.075 * wave + 0.10 * near;
        double edge = Math.abs(far - ring * 1.35);
        if (edge < 0.07) light += 0.22 * (1 - ring);
        light += 0.30 * Mth.clamp(far - 0.72, 0, 0.6); // brighter along the stone
        int spark = Math.floorMod(x * 73856093 ^ (y - (int) (t * (3 + Math.floorMod(x * 31, 4)))) * 19349663, 211);
        if (spark == 7) light += 0.75;
        double step = Math.clamp(Math.round(light * 12) / 12.0, 0, 1); // few shades, like in a texture
        int r = tone(color >> 16 & 255, step), g = tone(color >> 8 & 255, step), b = tone(color & 255, step);
        int alpha = (int) (252 - 44 * near + 30 * step);
        return Math.min(255, alpha) << 24 | r << 16 | g << 8 | b;
    }

    /** From night through the colour itself to almost white. */
    private static int tone(int of, double step) {
        double c = of / 255.0;
        return (int) (255 * (step < 0.6 ? c * (0.10 + step * 1.35) : Mth.lerp((step - 0.6) / 0.4 * 0.7, c * 0.91, 1)));
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer to, int x0, int y0, int x1, int y1, int color) {
        corner(pose, to, x0, y0, color);
        corner(pose, to, x1, y0, color);
        corner(pose, to, x1, y1, color);
        corner(pose, to, x0, y1, color);
    }

    private static void corner(PoseStack.Pose pose, VertexConsumer to, int x, int y, int color) {
        to.addVertex(pose, x, y, 0)
                .setColor(color)
                .setUv(0.5f, 0.5f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0, 0, 1);
    }
}
