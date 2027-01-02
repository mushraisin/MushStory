package dev.mce.client.scene;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.data.model.Terrain;
import dev.mce.runtime.terrain.Surface;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * One wave in the ground as it is seen (D280): the top of the land is built once for the graphics card, piece by piece
 * before the wave comes there, and only its shader moves it. The world under it stays as it is.
 */
public final class Swell implements AutoCloseable {
    /** Blocks from ring to ring of the pieces, and how far before the wave they are made. */
    private static final int RING = 4, AHEAD = 10;
    /** Farther away nobody sees it. */
    private static final double SEEN = 112;

    private static ShaderInstance shader;

    private final Terrain.Wave what;
    private final Vec3 middle;
    private final int which;
    /** By ring and quarter. */
    private final Map<Integer, PieceMesh> pieces = new HashMap<>();

    public Swell(Terrain.Wave what, Vec3 middle, int which) {
        this.what = what;
        this.middle = middle;
        this.which = which;
    }

    static void register(RegisterShadersEvent e) {
        try {
            var id = ResourceLocation.fromNamespaceAndPath("mce", "swell");
            e.registerShader(new ShaderInstance(e.getResourceProvider(), id, DefaultVertexFormat.NEW_ENTITY), s -> shader = s);
        } catch (IOException x) {
            throw new IllegalStateException("The shader of waves is missing", x);
        }
    }

    /** Makes what is needed soon, a little at a time, and throws away what is through. */
    public void tick(ClientLevel level, Vec3 eye, int age) {
        double front = what.front(which, age), wide = Terrain.Wave.WIDE;
        double from = what.inward() ? front - AHEAD : front - wide - 1, to = what.inward() ? front + wide + 1 : front + AHEAD;
        pieces.entrySet().removeIf(e -> {
            int ring = e.getKey() / 4 * RING;
            if (ring + RING > from && ring < to) return false;
            e.getValue().close();
            return true;
        });
        int left = Math.max(2, (int) Math.ceil(what.speed() / 20 / RING * 8));
        int first = Math.max(0, (int) Math.floor(from / RING)), last = (int) Math.min(to / RING, what.radius() / RING), size = last - first + 1;
        for (int i = 0; i < size * 4 && left > 0; i++) {
            int ring = what.inward() ? last - i / 4 : first + i / 4, key = ring * 4 + i % 4;
            if (pieces.containsKey(key)) continue;
            pieces.put(key, piece(level, eye, ring * RING, i % 4));
            left--;
        }
    }

    private PieceMesh piece(ClientLevel level, Vec3 eye, int ring, int quarter) {
        List<TakenBlocks.Cell> cells = new ArrayList<>();
        int sx = quarter % 2 == 0 ? 1 : -1, sz = quarter < 2 ? 1 : -1, deep = (int) Math.ceil(what.height() * 1.15);
        int mx = (int) Math.floor(middle.x), mz = (int) Math.floor(middle.z), my = (int) Math.floor(middle.y + 0.01) - 1;
        for (int i = sx > 0 ? 0 : 1; i <= ring + RING; i++)
            for (int j = sz > 0 ? 0 : 1; j <= ring + RING; j++) {
                int x = mx + sx * i, z = mz + sz * j;
                double far = Math.hypot(x + 0.5 - middle.x, z + 0.5 - middle.z);
                if (far < ring || far >= ring + RING || far > what.radius() || eye.distanceToSqr(x, eye.y, z) > SEEN * SEEN) continue;
                var top = Surface.top(level, x, z, my);
                if (top.isEmpty()) continue;
                for (int y = top.getAsInt() + 1; y > top.getAsInt() - deep; y--) {
                    BlockPos at = new BlockPos(x, y, z);
                    BlockState s = level.getBlockState(at);
                    if (!s.isAir()) cells.add(new TakenBlocks.Cell(at, s, null));
                }
            }
        BlockPos low = cells.stream().map(TakenBlocks.Cell::pos).reduce(BlockPos::min).orElse(BlockPos.ZERO);
        return PieceMesh.of(level, cells, low, cells.stream().map(TakenBlocks.Cell::pos).reduce(BlockPos::max).orElse(low));
    }

    /** @param eye where the pose stands in the world */
    public void draw(double age, Vec3 eye, PoseStack pose) {
        ShaderInstance s = shader;
        if (s == null || what.height() <= 0) return;
        for (PieceMesh m : pieces.values()) {
            BlockPos low = m.low();
            float x = (float) (middle.x - low.getX()), z = (float) (middle.z - low.getZ());
            Runnable numbers = () -> {
                s.safeGetUniform("Middle").set(x, 0, z);
                s.safeGetUniform("Front").set((float) what.front(which, age));
                s.safeGetUniform("Height").set((float) what.height());
                s.safeGetUniform("Radius").set((float) what.radius());
                s.safeGetUniform("Inward").set(what.inward() ? 1f : 0f);
            };
            m.draw(s, numbers, eye, pose);
        }
    }

    @Override
    public void close() {
        pieces.values().forEach(PieceMesh::close);
        pieces.clear();
    }
}
