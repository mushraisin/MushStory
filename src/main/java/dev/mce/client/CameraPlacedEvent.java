package dev.mce.client;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;

/** The camera stands where the game wants it; it may be put elsewhere for this frame (D69). */
public final class CameraPlacedEvent extends Event {
    /** Moves the camera. */
    @FunctionalInterface
    public interface Place {
        void put(Vec3 pos, float yaw, float pitch);
    }

    private final Camera camera;
    private final float partial;
    private final Place place;

    public CameraPlacedEvent(Camera camera, float partial, Place place) {
        this.camera = camera;
        this.partial = partial;
        this.place = place;
    }

    public Camera camera() {
        return camera;
    }

    public float partial() {
        return partial;
    }

    public void put(Vec3 pos, float yaw, float pitch) {
        place.put(pos, yaw, pitch);
    }
}
