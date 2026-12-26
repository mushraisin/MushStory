package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Lamps go out and on again (D95). */
final class LightsView extends PlayView {
    @Override
    void on(JsonObject o) {
        var level = Minecraft.getInstance().level;
        if (level == null || !o.has("lamps")) return;
        JsonArray all = o.getAsJsonArray("lamps");
        boolean off = o.get("off").getAsBoolean(), last = o.get("last").getAsBoolean();
        for (int i = 0; i + 2 < all.size(); i += 3) {
            BlockPos at = new BlockPos(
                    all.get(i).getAsInt(),
                    all.get(i + 1).getAsInt(),
                    all.get(i + 2).getAsInt());
            MceServices.lamps().put(level, at, off);
            if (i > 36) continue; // many at once are heard and seen as a few
            float pitch = 0.7f + level.random.nextFloat() * 0.3f;
            if (last) {
                level.playLocalSound(at, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.6f, pitch, false);
                level.addParticle(ParticleTypes.SMOKE, at.getX() + 0.5, at.getY() + 0.7, at.getZ() + 0.5, 0, 0.02, 0);
            } else if (off && i == 0)
                level.playLocalSound(at, SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.BLOCKS, 0.25f, 1.7f, false);
        }
    }

    @Override
    void off(JsonObject o) {}

    @Override
    void reset() {
        if (Minecraft.getInstance().level == null) MceServices.lamps().clear();
    }
}
