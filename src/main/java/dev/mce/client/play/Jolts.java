package dev.mce.client.play;

import dev.mce.client.MceSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The ground shakes and roars (D280); both die away by themselves. */
final class Jolts {
    private float now, was, loud;
    private int age;
    private MceSounds.Loop loop;

    void hit(float power) {
        now = Math.max(now, power);
    }

    /** As strong as it is near. */
    void hit(Vec3 at, float power) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        float near = (float) Mth.clamp(1 - at.distanceTo(p.getEyePosition()) / 70, 0, 1);
        hit(power * near * near);
        roar(near);
    }

    void roar(float level) {
        loud = Math.max(loud, level);
    }

    void tick() {
        age++;
        was = now;
        now *= 0.84f;
        loud *= 0.93f;
        if (loop == null && loud > 0.05f) Minecraft.getInstance().getSoundManager().play(loop = new MceSounds.Loop("quake", 0.9f));
        if (loop == null) return;
        loop.level(loud);
        if (loud < 0.02f) {
            loop.end();
            loop = null;
        }
    }

    void angles(ViewportEvent.ComputeCameraAngles e) {
        float partial = (float) e.getPartialTick(), j = Mth.lerp(partial, was, now), t = age + partial;
        if (j < 0.01f) return;
        e.setPitch(e.getPitch() + j * (Mth.sin(t * 1.9f) + 0.6f * Mth.sin(t * 3.7f + 1)));
        e.setYaw(e.getYaw() + j * 0.6f * Mth.sin(t * 2.3f + 2));
        e.setRoll(e.getRoll() + j * 0.7f * Mth.sin(t * 1.4f + 4));
    }

    void reset() {
        now = was = loud = 0;
        if (loop != null) loop.end();
        loop = null;
    }
}
