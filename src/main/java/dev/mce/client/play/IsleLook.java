package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Lamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/** A piece of the world cut out by the server, drawn anywhere (D91). Its middle is where the feet are. */
final class IsleLook implements BlockAndTintGetter, AutoCloseable {
    /** Liquids are drawn within one section, so everything is moved away from its edge. */
    private static final int IN = 8;
    /** As light as it is there by itself, of 15. */
    static final int DIM = 2;

    /** Something in it that shines. */
    record Glow(Vec3 at, Lamp lamp) {}

    private final ClientLevel level = Minecraft.getInstance().level;
    private final Map<BlockPos, BlockState> blocks = new HashMap<>();
    private final Map<RenderType, VertexBuffer> meshes = new LinkedHashMap<>();
    private final List<BlockPos> bodies = new ArrayList<>();
    final List<Glow> glows = new ArrayList<>();
    final Vec3 stands;
    /** Where they looked there. */
    final float yaw;

    private final Biome biome;

    IsleLook(JsonObject o) {
        List<BlockState> kinds = new ArrayList<>();
        o.getAsJsonArray("kinds").forEach(k -> kinds.add(state(k.getAsString())));
        JsonArray b = o.getAsJsonArray("blocks");
        for (int i = 0; i + 3 < b.size(); i += 4)
            blocks.put(
                    new BlockPos(
                            b.get(i).getAsInt() + IN,
                            b.get(i + 1).getAsInt() + IN,
                            b.get(i + 2).getAsInt() + IN),
                    kinds.get(b.get(i + 3).getAsInt()));
        stands = PlayView.vec(o.getAsJsonArray("stands"));
        yaw = o.get("yaw").getAsFloat();
        biome = Optional.ofNullable(o.get("biome"))
                .map(x -> ResourceKey.create(Registries.BIOME, ResourceLocation.parse(x.getAsString())))
                .map(k ->
                        level.registryAccess().registryOrThrow(Registries.BIOME).get(k))
                .orElseGet(() -> level.getBiome(Minecraft.getInstance().player.blockPosition())
                        .value());
        build();
    }

    /** How much stronger lamps have to be for it: 1 for grass, more for obsidian and the like. */
    float needs() {
        double light = blocks.values().stream()
                .mapToInt(s -> s.getMapColor(level, BlockPos.ZERO).col)
                .filter(c -> c != 0)
                .mapToDouble(c -> ((c >> 16 & 255) * 0.3 + (c >> 8 & 255) * 0.59 + (c & 255) * 0.11) / 255)
                .average()
                .orElse(0.4);
        return (float) Math.clamp(0.36 / Math.max(light, 0.05), 1, 2.6);
    }

    static BlockState state(String s) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), s, false)
                    .blockState();
        } catch (CommandSyntaxException e) {
            return Blocks.STONE.defaultBlockState(); // of a mod only the server has
        }
    }

    // --- making it ---

    private void build() {
        var render = Minecraft.getInstance().getBlockRenderer();
        Map<RenderType, ByteBufferBuilder> bytes = new LinkedHashMap<>();
        Map<RenderType, BufferBuilder> into = new LinkedHashMap<>();
        for (RenderType t : RenderType.chunkBufferLayers()) {
            bytes.put(t, new ByteBufferBuilder(1 << 14));
            into.put(t, new BufferBuilder(bytes.get(t), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK));
        }
        RandomSource random = RandomSource.create();
        PoseStack pose = new PoseStack();
        blocks.forEach((at, state) -> {
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty())
                render.renderLiquid(
                        at,
                        this,
                        into.get(net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderLayer(fluid)),
                        state,
                        fluid);
            glow(at, state);
            if (state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED) bodies.add(at);
            if (state.getRenderShape() != RenderShape.MODEL) return;
            var model = render.getBlockModel(state);
            ModelData data = model.getModelData(this, at, state, ModelData.EMPTY);
            random.setSeed(state.getSeed(at));
            pose.pushPose();
            pose.translate(at.getX(), at.getY(), at.getZ());
            for (RenderType t : model.getRenderTypes(state, random, data))
                render.renderBatched(state, at, this, pose, into.get(t), true, random, data, t);
            pose.popPose();
        });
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
    }

    private void glow(BlockPos at, BlockState state) {
        int light = state.getLightEmission(this, at);
        if (light < 6 || glows.size() >= 3) return;
        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        boolean cold = name.contains("soul") || name.contains("sea_") || name.contains("beacon");
        int color = cold ? 0x58C8E8 : name.contains("redstone") ? 0xFF4A30 : 0xFFA048;
        double restless = name.contains("fire") || name.contains("torch") || name.contains("candle") ? 0.35 : 0.06;
        boolean fire = state.getBlock() instanceof CampfireBlock; // its flame is tall
        glows.add(new Glow(
                Vec3.atCenterOf(at).subtract(IN + 0.5, IN - (fire ? 0.35 : 0.1), IN + 0.5),
                new Lamp(color, light / 15.0 * (fire ? 2.4 : 1.6), fire ? 8 : 6.5, Optional.empty(), 0.35, 0.25, true, restless)));
    }

    // --- drawing it ---

    /** @param see from the piece to the screen; {@code clear} is water and glass, which go last */
    void draw(Matrix4f see, Matrix4f projection, boolean clear) {
        Matrix4f here = new Matrix4f(see).translate(-IN - 0.5f, -IN, -IN - 0.5f);
        meshes.forEach((type, mesh) -> {
            if (clear != (type == RenderType.translucent())) return;
            type.setupRenderState();
            var shader = RenderSystem.getShader();
            if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
            mesh.bind();
            mesh.drawWithShader(here, projection, shader);
            VertexBuffer.unbind();
            type.clearRenderState();
        });
    }

    /** Its blocks as what stops light. @param there from the piece to the camera, without its turn */
    StoryLights.Room room(Matrix4f there) {
        Matrix4f in = new Matrix4f(there).translate(-IN - 0.5f, -IN, -IN - 0.5f).invertAffine();
        return new StoryLights.Room(this, 2 * IN, in);
    }

    /** How high the blocks of a column reach, counted from the feet. */
    int top(int x, int z) {
        for (int y = 2 * IN - 1; y >= IN; y--) if (blocks.containsKey(new BlockPos(x + IN, y, z + IN))) return y - IN + 1;
        return 0;
    }

    /** Where one could stand in a column, or {@link Integer#MIN_VALUE} where there is nothing. */
    int ground(int x, int z) {
        for (int y = 2 * IN - 1; y >= 0; y--) {
            BlockPos at = new BlockPos(x + IN, y, z + IN);
            BlockState s = getBlockState(at);
            if (s.isCollisionShapeFullBlock(this, at) && !s.is(net.minecraft.tags.BlockTags.LEAVES) && !s.is(net.minecraft.tags.BlockTags.LOGS)) return y - IN + 1;
        }
        return Integer.MIN_VALUE;
    }

    /** Chests, beds and the like, which are no part of a mesh. */
    void bodies(PoseStack pose, MultiBufferSource to) {
        for (BlockPos at : bodies) {
            pose.pushPose();
            pose.translate(at.getX() - IN - 0.5, at.getY() - IN, at.getZ() - IN - 0.5);
            Minecraft.getInstance()
                    .getBlockRenderer()
                    .renderSingleBlock(blocks.get(at), pose, to, LightTexture.pack(DIM, 0), OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }

    @Override
    public void close() {
        meshes.values().forEach(VertexBuffer::close);
        meshes.clear();
    }

    // --- what the block renderer asks ---

    @Override
    public BlockState getBlockState(BlockPos at) {
        return blocks.getOrDefault(at, Blocks.AIR.defaultBlockState());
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
        return layer == LightLayer.BLOCK ? DIM : 0;
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }

    @Override
    public int getBlockTint(BlockPos at, ColorResolver resolver) {
        return resolver.getColor(biome, at.getX(), at.getZ());
    }

    @Override
    public int getHeight() {
        return 64;
    }

    @Override
    public int getMinBuildHeight() {
        return 0;
    }
}
