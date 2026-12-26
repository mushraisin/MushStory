package dev.mce.client.anim;

/**
 * An animation from the file of a 3D model at a moment of a scene (D59). Each one covers those before it.
 *
 * @param time ticks from its start, or whole rounds of it when {@code rounds}
 */
public record OwnMove(String name, double time, boolean loop, boolean rounds, float weight) {}
