package dev.mce.client.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.sky.OwnPaint;
import dev.mce.data.model.Prop;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/**
 * The blocks of a piece of the world for the graphics card (D186): built once with the light they had, so a
 * whole house moves, or goes to pieces, without any work in a frame.
 */
final class PieceMesh implements AutoCloseable {
    /**
     * @param apart 0 whole, 1 gone
     * @param time for what hangs in the air
     * @param turn degrees from straight ahead in the scene to the east, for the wind
     */
    record Way(float apart, float time, float turn) {}

    private static ShaderInstance shader;

    private final VertexBuffer buffer;
    private final BlockPos low, size;

    private PieceMesh(VertexBuffer buffer, BlockPos low, BlockPos size) {
        this.buffer = buffer;
        this.low = low;
        this.size = size;
    }

    static void register(RegisterShadersEvent e) {
        try {
            var id = ResourceLocation.fromNamespaceAndPath("mce", "piece");
            e.registerShader(
                    new ShaderInstance(e.getResourceProvider(), id, DefaultVertexFormat.NEW_ENTITY), s -> shader = s);
        } catch (IOException x) {
            throw new IllegalStateException("The shader of pieces is missing", x);
        }
    }

    static PieceMesh of(ClientLevel level, List<TakenBlocks.Cell> cells, BlockPos low, BlockPos high) {
        BlockPos size = high.subtract(low).offset(1, 1, 1);
        if (cells.isEmpty()) return new PieceMesh(null, low, size);
        try (ByteBufferBuilder memory = new ByteBufferBuilder(Math.max(1 << 16, cells.size() * 512))) {
            var b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            for (TakenBlocks.Cell c : cells) block(b, level, c, low);
            var made = b.build();
            if (made == null) return new PieceMesh(null, low, size);
            VertexBuffer out = new VertexBuffer(VertexBuffer.Usage.STATIC);
            out.bind();
            out.upload(made);
            VertexBuffer.unbind();
            return new PieceMesh(out, low, size);
        }
    }

    private static void block(BufferBuilder to, ClientLevel level, TakenBlocks.Cell c, BlockPos low) {
        BlockState s = c.state();
        if (s.getRenderShape() != RenderShape.MODEL) return;
        Minecraft mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(s);
        ModelData data = c.data() == null ? ModelData.EMPTY : c.data().getModelData();
        data = model.getModelData(level, c.pos(), s, data);
        RandomSource random = RandomSource.create(s.getSeed(c.pos()));
        BlockPos at = c.pos().subtract(low);
        Vec3 moved = s.getOffset(level, c.pos());
        int own = (int) (Mth.getSeed(c.pos()) >>> 9 & 255);
        int u1 = at.getX() | at.getY() << 8, v1 = at.getZ() | own << 8;
        // inside the piece it is dark; what is uncovered later has the light of the brightest side
        int most = 0;
        int[] light = new int[6];
        for (Direction d : Direction.values()) {
            light[d.ordinal()] = LevelRenderer.getLightColor(level, c.pos().relative(d));
            most = LightTexture.pack(
                    Math.max(LightTexture.block(most), LightTexture.block(light[d.ordinal()])),
                    Math.max(LightTexture.sky(most), LightTexture.sky(light[d.ordinal()])));
        }
        if (most == 0) most = LightTexture.pack(0, 10);
        int self = s.getLightEmission(level, c.pos());
        for (int i = 0; i <= 6; i++) {
            Direction side = i < 6 ? Direction.from3DDataValue(i) : null;
            for (BakedQuad q : model.getQuads(s, side, random, data, null)) {
                int tint = q.isTinted() ? mc.getBlockColors().getColor(s, level, c.pos(), q.getTintIndex()) : -1;
                int seen = light[(side == null ? q.getDirection() : side).ordinal()];
                if (seen == 0) seen = most;
                if (self > 0) seen = LightTexture.pack(Math.max(self, LightTexture.block(seen)), LightTexture.sky(seen));
                quad(to, q, at, moved, tint, u1, v1, seen);
            }
        }
    }

    private static void quad(
            BufferBuilder to, BakedQuad q, BlockPos at, Vec3 moved, int tint, int u1, int v1, int light) {
        int[] v = q.getVertices();
        Direction d = q.getDirection();
        for (int k = 0; k < 4; k++) {
            int o = k * 8;
            to.addVertex(
                            (float) (Float.intBitsToFloat(v[o]) + at.getX() + moved.x),
                            (float) (Float.intBitsToFloat(v[o + 1]) + at.getY() + moved.y),
                            (float) (Float.intBitsToFloat(v[o + 2]) + at.getZ() + moved.z))
                    .setColor(0xFF000000 | tint)
                    .setUv(Float.intBitsToFloat(v[o + 4]), Float.intBitsToFloat(v[o + 5]))
                    .setUv1(u1, v1)
                    .setLight(light)
                    .setNormal(d.getStepX(), d.getStepY(), d.getStepZ());
        }
    }

    /** @param from the place in the world the pose stands at when nothing has moved */
    void draw(Prop.Breaks breaks, Way way, Vec3 from, PoseStack pose) {
        if (buffer == null || shader == null || way.apart >= 1 && breaks != Prop.Breaks.FALL) return;
        pose.pushPose();
        pose.translate(low.getX() - from.x, low.getY() - from.y, low.getZ() - from.z);
        Matrix4f seen = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        pose.popPose();
        ShaderInstance s = shader;
        float turn = way.turn * Mth.DEG_TO_RAD;
        s.safeGetUniform("Size").set((float) size.getX(), size.getY(), size.getZ());
        s.safeGetUniform("Wind").set(0.8f * Mth.cos(turn) + 0.5f * Mth.sin(turn), 0, -0.8f * Mth.sin(turn) + 0.5f * Mth.cos(turn));
        s.safeGetUniform("Apart").set(way.apart);
        s.safeGetUniform("Time").set(way.time);
        s.safeGetUniform("Kind").set((float) breaks.ordinal());
        OwnPaint.draw(s, () -> paint(s, seen));
    }

    /** With a shader that moves its blocks in another way. */
    void draw(ShaderInstance s, Runnable numbers, Vec3 from, PoseStack pose) {
        if (buffer == null || s == null) return;
        pose.pushPose();
        pose.translate(low.getX() - from.x, low.getY() - from.y, low.getZ() - from.z);
        Matrix4f seen = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        pose.popPose();
        OwnPaint.draw(s, () -> {
            numbers.run(); // it may be drawn later than others with the same shader
            paint(s, seen);
        });
    }

    BlockPos low() {
        return low;
    }

    private void paint(ShaderInstance s, Matrix4f seen) {
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        GameRenderer game = Minecraft.getInstance().gameRenderer;
        game.lightTexture().turnOnLightLayer();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull(); // blocks turn, and some have only one side
        buffer.bind();
        buffer.drawWithShader(seen, RenderSystem.getProjectionMatrix(), s);
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        game.lightTexture().turnOffLightLayer();
    }

    @Override
    public void close() {
        if (buffer != null) buffer.close();
    }
}
