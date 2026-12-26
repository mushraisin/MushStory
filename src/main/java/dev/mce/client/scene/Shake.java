package dev.mce.client.scene;

import net.neoforged.neoforge.client.event.ViewportEvent;

/** A short shake of the camera outside scenes (D12), from a step of a giant or an explosion. */
final class Shake {
    private float power;
    private int ticks, age;

    void start(float power, int ticks) {
        this.power = Math.max(0, Math.min(2, power));
        this.ticks = Math.max(1, ticks);
        this.age = 0;
    }

    void tick() {
        if (age < ticks) age++;
    }

    void apply(ViewportEvent.ComputeCameraAngles e) {
        if (age >= ticks) return;
        double t = age + e.getPartialTick();
        double amp = power * (1 - t / ticks) * 4;
        e.setPitch(e.getPitch() + (float) (amp * Math.sin(t * 1.9)));
        e.setYaw(e.getYaw() + (float) (amp * Math.sin(t * 3.7 + 1)));
    }
}
