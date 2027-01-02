package dev.mce.client.light;

import dev.mce.MceServices;
import dev.mce.client.look.Tint;
import dev.mce.data.model.Lamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Torches, lanterns, lava and all else that shines in the world, of other mods too, gives coloured light with shadows as
 * the lamps of the mod do (D198). Only the nearest ones: many together count as one.
 */
public final class WorldLamps {
    private static final int FAR = 64, HIGH = 32, MOST = 64, LEAST = 3;
    /** Up to here every four blocks have a lamp of their own, farther away every eight. */
    private static final int NEAR = 26;

    /** A shining block of the world, not a lamp of a story that stands on one. */
    record Of(BlockPos at) {}

    private static final class One {
        final BlockPos at;
        final Of key;
        final int color;
        final double power, range, flicker;
        /** How many stand together there. */
        int many = 1;
        float there;
        boolean wanted = true;

        One(BlockPos at, int color, double power, double range, double flicker) {
            this.range = range;
            this.at = at;
            key = new Of(at);
            this.color = color;
            this.power = power;
            this.flicker = flicker;
        }
    }

    private static WorldLamps shown;

    public WorldLamps() {
        shown = this;
    }

    /** What lamps give that go along with something that moves (D289), {@code many} of them as one; power 0 when the game lights alone. */
    public static Lamp carried(BlockState b, int many) {
        One o = one(BlockPos.ZERO, b, b.getLightEmission());
        o.many = many;
        o.there = 1;
        return shown.lamp(o);
    }

    private Lamp lamp(One o) {
        // in place of the light of the game they have to light a room alone
        double alone = 1 + 2.4 * now;
        return new Lamp(o.color, alone * o.power * much * o.there * Math.min(2, 1 + 0.2 * Math.log(o.many)), o.range, Optional.empty(), 0.2, 0.35, true, o.flicker);
    }

    private final Map<BlockPos, One> all = new HashMap<>();
    private double much, soft, now;
    private ClientLevel level;
    private long last;

    /** @param much how strong they are, 0: as the game has them */
    public void much(double much, double soft) {
        this.much = much;
        this.soft = much > 0 ? soft : 0;
    }

    /** How much of the flat light of the game is gone at this moment. */
    public float soft() {
        return (float) now;
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (level != mc.level) all.clear();
        level = mc.level;
        now += Math.clamp(soft - now, -0.05, 0.05);
        if (level == null || level.getGameTime() % 8 != 3) return;
        all.values().forEach(o -> o.wanted = false);
        if (much > 0) look(mc.gameRenderer.getMainCamera().getPosition());
    }

    private void look(Vec3 eye) {
        BlockPos from = BlockPos.containing(eye.x - FAR, eye.y - HIGH, eye.z - FAR), to = BlockPos.containing(eye.x + FAR, eye.y + HIGH, eye.z + FAR);
        Map<BlockPos, Integer> many = new HashMap<>();
        Map<BlockPos, BlockPos> cells = new HashMap<>(); // of many that stand together the nearest one shines for all
        for (int cx = SectionPos.blockToSectionCoord(from.getX()); cx <= SectionPos.blockToSectionCoord(to.getX()); cx++)
            for (int cz = SectionPos.blockToSectionCoord(from.getZ()); cz <= SectionPos.blockToSectionCoord(to.getZ()); cz++) {
                LevelChunk c = level.getChunkSource().getChunkNow(cx, cz);
                if (c == null) continue;
                for (int sy = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(from.getY()));
                        sy <= Math.min(level.getMaxSection() - 1, SectionPos.blockToSectionCoord(to.getY()));
                        sy++) {
                    LevelChunkSection s = c.getSection(level.getSectionIndexFromSectionY(sy));
                    if (s.hasOnlyAir() || !s.maybeHas(b -> b.getLightEmission() >= LEAST || b.hasDynamicLightEmission())) continue;
                    section(s, cx << 4, sy << 4, cz << 4, eye, cells, many);
                }
            }
        Map<BlockPos, Integer> count = new HashMap<>();
        cells.forEach((c, p) -> count.put(p, many.get(c)));
        List<BlockPos> near = new ArrayList<>(cells.values());
        near.sort(java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(eye)));
        for (BlockPos p : near.subList(0, Math.min(MOST, near.size()))) {
            BlockState b = level.getBlockState(p);
            One o = all.computeIfAbsent(p, k -> one(k, b, b.getLightEmission(level, k)));
            o.wanted = true;
            o.many = count.get(p);
        }
    }

    private void section(LevelChunkSection s, int x0, int y0, int z0, Vec3 eye, Map<BlockPos, BlockPos> cells, Map<BlockPos, Integer> many) {
        for (int i = 0; i < 4096; i++) {
            int x = i & 15, y = i >> 8, z = i >> 4 & 15;
            BlockState b = s.getBlockState(x, y, z);
            boolean own = b.hasDynamicLightEmission(); // a block of another mod says itself how bright it is at this place
            if (!own && b.getLightEmission() < LEAST) continue;
            BlockPos p = new BlockPos(x0 + x, y0 + y, z0 + z);
            if (own && b.getLightEmission(level, p) < LEAST) continue;
            if (Math.abs(p.getX() - eye.x) > FAR || Math.abs(p.getZ() - eye.z) > FAR || Math.abs(p.getY() - eye.y) > HIGH) continue;
            if (hidden(p) || MceServices.lamps().dark(level, p)) continue;
            int part = p.distToCenterSqr(eye) < NEAR * NEAR ? 2 : 3;
            BlockPos cell = new BlockPos((p.getX() >> part) * 2 + part - 2, p.getY() >> part, p.getZ() >> part);
            many.merge(cell, 1, Integer::sum);
            cells.merge(
                    cell,
                    p,
                    (q, r) -> all.containsKey(q) || !all.containsKey(r) && q.distToCenterSqr(eye) <= r.distToCenterSqr(eye) ? q : r);
        }
    }

    /** Lava under lava, glowstone in a ceiling: nothing of it gets out. */
    private boolean hidden(BlockPos p) {
        for (var d : net.minecraft.core.Direction.values()) {
            BlockPos q = p.relative(d);
            BlockState b = level.getBlockState(q);
            if (b.getLightEmission() < LEAST && !b.isSolidRender(level, q)) return false;
        }
        return true;
    }

    private static One one(BlockPos at, BlockState b, int shines) {
        String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
        boolean fire = id.matches(".*(torch|fire|lantern|candle|lamp|jack).*") && !id.contains("sea_") && !id.contains("redstone");
        Tint t = id.contains("soul")
                ? Tint.LAMPS_SOUL
                : id.matches(".*(redstone|respawn).*")
                        ? Tint.LAMPS_RED
                        : id.matches(".*(lava|magma).*")
                                ? Tint.LAMPS_LAVA
                                : id.matches(".*(sea_|conduit|beacon|end_|verdant|warped).*")
                                        ? Tint.LAMPS_COLD
                                        : id.matches(".*(amethyst|portal|pearlescent|crying|chorus).*") ? Tint.LAMPS_MAGIC : Tint.LAMPS_FIRE;
        double much = shines / 15.0;
        return new One(at, t.now() & 0xFFFFFF, 0.25 + 0.75 * much, 5 + 13 * much, fire ? 0.10 : 0);
    }

    /** Before the lights are laid over the world. */
    public void render(RenderLevelStageEvent e, StoryLights lights) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || all.isEmpty()) return;
        long now = net.minecraft.Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        Vec3 eye = e.getCamera().getPosition();
        all.values().removeIf(o -> {
            o.there = Mth.clamp(o.there + (o.wanted ? dt : -dt) * 2.5f, 0, 1);
            if (o.there <= 0) return !o.wanted;
            Vec3 at = Vec3.atCenterOf(o.at).subtract(eye);
            lights.add(o.key, at.toVector3f(), new org.joml.Vector3f(0, 1, 0), lamp(o));
            return false;
        });
    }
}
