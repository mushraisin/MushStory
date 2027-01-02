package dev.mce.runtime.scene;

import dev.mce.data.model.Mover;
import dev.mce.data.model.V3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** How a building that moves is heard (D279): it gets going, goes, and stops. */
final class MoverSounds {
    private MoverSounds() {}

    static void starts(ServerLevel level, Mover.Sound of, Vec3 at) {
        switch (of) {
            case STONE -> play(level, at, SoundEvents.PISTON_EXTEND, 0.9f, 0.5f);
            case WOOD -> play(level, at, SoundEvents.WOODEN_TRAPDOOR_OPEN, 1, 0.6f);
            case IRON -> play(level, at, SoundEvents.IRON_DOOR_OPEN, 1, 0.6f);
            case WATER -> play(level, at, SoundEvents.BOAT_PADDLE_WATER, 1, 0.7f);
            default -> {}
        }
    }

    static void ends(ServerLevel level, Mover.Sound of, Vec3 at) {
        switch (of) {
            case STONE -> play(level, at, SoundEvents.DEEPSLATE_PLACE, 1.4f, 0.5f);
            case WOOD, WATER -> play(level, at, SoundEvents.BARREL_CLOSE, 1.1f, 0.6f);
            case IRON -> play(level, at, SoundEvents.IRON_DOOR_CLOSE, 1.1f, 0.5f);
            default -> {}
        }
    }

    static void goes(SceneInstance s, Mover.Sound of) {
        int t = s.clock.tick(), every = of == Mover.Sound.WATER ? 18 : of == Mover.Sound.STONE ? 5 : 8;
        if (of == Mover.Sound.NONE || t % every != every - 1 || t == s.heard) return;
        s.heard = t;
        var props = s.timeline.props();
        V3 in = props.middle("land", t, props.rough()).orElse(V3.ZERO), w = s.frame.toWorld(in);
        Vec3 at = new Vec3(w.x(), w.y(), w.z());
        float other = s.level.random.nextFloat() * 0.1f;
        switch (of) {
            case STONE -> play(s.level, at, SoundEvents.BASALT_STEP, 0.8f, 0.5f + other);
            case WOOD -> play(s.level, at, SoundEvents.WOOD_STEP, 0.6f, 0.55f + other);
            case IRON -> play(s.level, at, SoundEvents.CHAIN_STEP, 0.9f, 0.6f + other);
            default -> play(s.level, at, SoundEvents.BOAT_PADDLE_WATER, 0.7f, 0.8f + other);
        }
    }

    private static void play(ServerLevel level, Vec3 at, SoundEvent what, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, what, SoundSource.BLOCKS, volume, pitch);
    }
}
