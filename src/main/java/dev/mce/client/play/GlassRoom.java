package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A box of the world with its light, drawn somewhere else: what is seen in a mirror or behind a window (D113). */
final class GlassRoom implements BlockAndTintGetter, AutoCloseable {
    private final ClientLevel level = Minecraft.getInstance().level;
    private final Map<RenderType, VertexBuffer> meshes = new LinkedHashMap<>();
    private final List<BlockPos> bodies = new ArrayList<>();
    final BlockPos min;
    final int wide, tall, deep;
    private final BlockState[] states;
    private final byte[] light;
    /** The vertices count from here. */
    final Vec3 from;

    private GlassRoom(BlockPos min, BlockPos max) {
        this.min = min;
        wide = max.getX() - min.getX() + 1;
        tall = max.getY() - min.getY() + 1;
        deep = max.getZ() - min.getZ() + 1;
        states = new BlockState[wide * tall * deep];
        light = new byte[states.length];
        from = Vec3.atLowerCornerOf(min);
    }

    /** As it is in the world now; not made yet, see {@link #made}. */
    static GlassRoom here(AABB box) {
        GlassRoom r = new GlassRoom(
                BlockPos.containing(box.minX + 0.01, box.minY + 0.01, box.minZ + 0.01),
                BlockPos.containing(box.maxX - 0.01, box.maxY - 0.01, box.maxZ - 0.01));
        int i = 0;
        for (BlockPos b : BlockPos.betweenClosed(r.min, r.min.offset(r.wide - 1, r.tall - 1, r.deep - 1))) {
            BlockState s = r.level.getBlockState(b);
            r.states[i] = s;
            r.light[i++] = (byte)
                    (s.isSolidRender(r.level, b)
                            ? 0
                            : r.level.getBrightness(LightLayer.SKY, b) << 4
                                    | r.level.getBrightness(LightLayer.BLOCK, b));
        }
        return r;
    }

    /** As the server has cut it out. */
    static GlassRoom of(JsonObject o) {
        GlassRoom r = new GlassRoom(
                BlockPos.containing(PlayView.vec(o.getAsJsonArray("min"))),
                BlockPos.containing(PlayView.vec(o.getAsJsonArray("max"))));
        List<BlockState> kinds = new ArrayList<>();
        o.getAsJsonArray("kinds").forEach(k -> kinds.add(IsleLook.state(k.getAsString())));
        JsonArray runs = o.getAsJsonArray("runs");
        int at = 0;
        for (int i = 0; i + 2 < runs.size() && at < r.states.length; i += 3) {
            int to = Math.min(r.states.length, at + runs.get(i).getAsInt());
            Arrays.fill(r.states, at, to, kinds.get(runs.get(i + 1).getAsInt()));
            Arrays.fill(r.light, at, to, (byte) runs.get(i + 2).getAsInt());
            at = to;
        }
        for (; at < r.states.length; at++) r.states[at] = Blocks.AIR.defaultBlockState();
        return r;
    }

    /** The light at a place in it, as the game packs it. */
    int light(Vec3 at) {
        BlockPos b = BlockPos.containing(at);
        return net.minecraft.client.renderer.LightTexture.pack(getBrightness(LightLayer.BLOCK, b), getBrightness(LightLayer.SKY, b));
    }

    /** The sky is over some of it. */
    boolean open() {
        for (int i = 0; i < light.length; i++) if ((light[i] >> 4 & 15) == 15 && states[i].isAir()) return true;
        return false;
    }

    boolean same(GlassRoom o) {
        return o != null && min.equals(o.min) && Arrays.equals(states, o.states) && Arrays.equals(light, o.light);
    }

    // --- making it ---

    GlassRoom made() {
        var render = Minecraft.getInstance().getBlockRenderer();
        Map<RenderType, ByteBufferBuilder> bytes = new LinkedHashMap<>();
        Map<RenderType, BufferBuilder> into = new LinkedHashMap<>();
        for (RenderType t : RenderType.chunkBufferLayers()) {
            bytes.put(t, new ByteBufferBuilder(1 << 16));
            into.put(t, new BufferBuilder(bytes.get(t), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK));
        }
        RandomSource random = RandomSource.create();
        PoseStack pose = new PoseStack();
        for (BlockPos b : BlockPos.betweenClosed(min, min.offset(wide - 1, tall - 1, deep - 1))) {
            BlockState state = getBlockState(b);
            if (state.isAir()) continue;
            BlockPos at = b.immutable();
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty())
                render.renderLiquid(
                        at, this, new Moved(into.get(ItemBlockRenderTypes.getRenderLayer(fluid)), at), state, fluid);
            if (state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED) bodies.add(at);
            if (state.getRenderShape() != RenderShape.MODEL) continue;
            var model = render.getBlockModel(state);
            ModelData data = model.getModelData(this, at, state, ModelData.EMPTY);
            random.setSeed(state.getSeed(at));
            pose.pushPose();
            pose.translate(at.getX() - from.x, at.getY() - from.y, at.getZ() - from.z);
            for (RenderType t : model.getRenderTypes(state, random, data))
                render.renderBatched(state, at, this, pose, into.get(t), true, random, data, t);
            pose.popPose();
        }
        into.forEach((t, b) -> {
            MeshData mesh = b.build();
            if (mesh == null) return;
            VertexBuffer v = new VertexBuffer(VertexBuffer.Usage.STATIC);
            v.bind();
            v.upload(mesh);
            meshes.put(t, v);
        });
        VertexBuffer.unbind();
        bytes.values().forEach(ByteBufferBuilder::close);
        return this;
    }

    /** Liquids write where they are in their section, not where they are here. */
    private final class Moved implements VertexConsumer {
        private final VertexConsumer to;
        private final float x, y, z;

        Moved(VertexConsumer to, BlockPos at) {
            this.to = to;
            x = (float) ((at.getX() & ~15) - from.x);
            y = (float) ((at.getY() & ~15) - from.y);
            z = (float) ((at.getZ() & ~15) - from.z);
        }

        @Override
        public VertexConsumer addVertex(float a, float b, float c) {
            to.addVertex(a + x, b + y, c + z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float a, float b, float c) {
            to.setNormal(a, b, c);
            return this;
        }
    }

    // --- drawing it ---

    /**
     * @param shift the vertices are moved by it before they are turned: haze is measured from the eye
     * @param clear water and glass, which go last
     */
    void draw(Matrix4f turn, Vector3f shift, Matrix4f projection, boolean clear) {
        draw(turn, shift, projection, clear, GlassView.target());
    }

    void draw(Matrix4f turn, Vector3f shift, Matrix4f projection, boolean clear, RenderTarget into) {
        meshes.forEach((type, mesh) -> {
            if (clear != (type == RenderType.translucent() || type == RenderType.tripwire())) return;
            // not through setupRenderState of the clear ones: they would go to a target of their own
            type.setupRenderState();
            if (clear) into.bindWrite(false);
            var shader = RenderSystem.getShader();
            if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(shift);
            mesh.bind();
            mesh.drawWithShader(turn, projection, shader);
            VertexBuffer.unbind();
            type.clearRenderState();
            if (clear) into.bindWrite(false);
        });
    }

    /** Chests, beds and the like, which are no part of a mesh. */
    void bodies(PoseStack pose, MultiBufferSource to) {
        for (BlockPos at : bodies) {
            pose.pushPose();
            pose.translate(at.getX() - from.x, at.getY() - from.y, at.getZ() - from.z);
            Minecraft.getInstance()
                    .getBlockRenderer()
                    .renderSingleBlock(
                            getBlockState(at),
                            pose,
                            to,
                            net.minecraft.client.renderer.LevelRenderer.getLightColor(this, at),
                            OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }

    @Override
    public void close() {
        meshes.values().forEach(VertexBuffer::close);
        meshes.clear();
    }

    // --- what the block renderer asks ---

    /** In the order of {@link BlockPos#betweenClosed}: x, then y, then z. */
    private int index(BlockPos at) {
        int x = at.getX() - min.getX(), y = at.getY() - min.getY(), z = at.getZ() - min.getZ();
        return x < 0 || y < 0 || z < 0 || x >= wide || y >= tall || z >= deep ? -1 : x + wide * (y + tall * z);
    }

    @Override
    public BlockState getBlockState(BlockPos at) {
        int i = index(at);
        return i < 0 ? Blocks.AIR.defaultBlockState() : states[i];
    }

    @Override
    public FluidState getFluidState(BlockPos at) {
        return getBlockState(at).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos at) {
        return null;
    }

    @Override
    public float getShade(Direction side, boolean shaded) {
        return level.getShade(side, shaded);
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos at) {
        int i = index(at);
        return i < 0 ? 0 : layer == LightLayer.SKY ? light[i] >> 4 & 15 : light[i] & 15;
    }

    @Override
    public int getRawBrightness(BlockPos at, int darker) {
        return Math.max(getBrightness(LightLayer.BLOCK, at), getBrightness(LightLayer.SKY, at) - darker);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }

    @Override
    public int getBlockTint(BlockPos at, ColorResolver resolver) {
        return level.getBlockTint(at, resolver);
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return level.getMinBuildHeight();
    }
}
