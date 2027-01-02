package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Terrain;
import dev.mce.runtime.terrain.RiftPlan;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The ground opens (D280): the server takes the blocks, here it roars, shakes and smokes; the author sees it in the picture. */
final class RiftView extends PlayView {
    /** Ticks it stands open in the picture. */
    private static final int RESTS = 50;

    private final BuildView blocks;
    private final Jolts jolts = new Jolts();
    private final RandomSource random = RandomSource.create();
    private final SeenGround ground = new SeenGround();
    private JsonObject shown;
    private Terrain.Rift look;
    private List<RiftPlan.Cell> cells = List.of();
    private int open, age;

    RiftView(BuildView blocks) {
        this.blocks = blocks;
    }

    @Override
    void on(JsonObject o) {
        if (o.has("look")) {
            if (!o.equals(shown)) show(o);
            return;
        }
        for (String part : new String[] {"begins", "head", "over"}) {
            if (!o.has(part)) continue;
            Vec3 at = vec(o.getAsJsonArray(part));
            jolts.hit(at, part.equals("head") ? 1.1f : 2.2f);
            smoke(at);
            Minecraft.getInstance().level.playLocalSound(
                    at.x, at.y, at.z,
                    part.equals("head") ? SoundEvents.DEEPSLATE_BREAK : SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.BLOCKS, part.equals("head") ? 3 : 4, part.equals("head") ? 0.5f + random.nextFloat() * 0.2f : 0.5f, false);
        }
    }

    private void smoke(Vec3 at) {
        for (int i = 0; i < 6; i++)
            Minecraft.getInstance().level.addParticle(
                    ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                    at.x + random.triangle(0, 1.5), at.y + random.nextDouble(), at.z + random.triangle(0, 1.5), 0, 0.05 + 0.05 * random.nextDouble(), 0);
    }

    // --- in the picture of the editor ---

    private void show(JsonObject o) {
        ends();
        if (!(action(o, "way", "look") instanceof Terrain.Rift r)) return;
        shown = o;
        look = r;
        cells = RiftPlan.of(Minecraft.getInstance().level, points(o, "way"), r.width(), r.depth(), r.fill());
        open = age = 0;
    }

    private void ends() {
        ground.back();
        shown = null;
        look = null;
        cells = List.of();
    }

    private void step() {
        int ticks = Math.max(1, (int) Math.round(look.seconds() * 20));
        float now = ++age / (float) ticks;
        BlockState floor = look.inside().flatMap(BuiltInRegistries.BLOCK::getOptional).map(Block::defaultBlockState).orElse(Blocks.AIR.defaultBlockState());
        int from = open;
        while (open < cells.size() && cells.get(open).when() <= now) open++;
        int every = Math.max(1, (open - from) / 45);
        for (int i = from; i < open; i++) {
            BlockPos at = cells.get(i).at();
            if (i % every == 0) blocks.leaves(at, Minecraft.getInstance().level.getBlockState(at), "sink");
            ground.put(at, cells.get(i).floor() ? floor : Blocks.AIR.defaultBlockState());
        }
        if (age < ticks + RESTS) return;
        ground.back();
        open = age = 0;
    }

    @Override
    void off(JsonObject o) {
        if (o != null && o.has("look")) ends();
    }

    @Override
    void reset() {
        ends();
        jolts.reset();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        jolts.tick();
        if (look != null && !cells.isEmpty()) step();
    }

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        jolts.angles(e);
    }
}
