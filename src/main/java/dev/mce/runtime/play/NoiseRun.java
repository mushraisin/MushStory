package dev.mce.runtime.play;

import dev.mce.data.model.Hunted;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Travel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** A noise somewhere (D110): over as soon as it is made. */
final class NoiseRun extends OwnRun<Hunted.Noise> {
    NoiseRun(Hunted.Noise what) {
        super(what);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        var spot = what.pos().or(() -> what.anchor().map(a -> V3.ZERO)).flatMap(v -> Travel.spot(p, v, what.anchor()));
        ServerLevel level = spot.map(Travel.Spot::level).orElse(p.serverLevel());
        Vec3 at = spot.map(Travel.Spot::pos).orElse(p.position());
        var sound = what.sound()
                .flatMap(BuiltInRegistries.SOUND_EVENT::getOptional)
                .orElse(SoundEvents.DECORATED_POT_SHATTER);
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, (float) Math.max(1, what.loud() / 12), 0.8f);
        Hunts.noise(level, at, what.loud());
        return false;
    }
}
