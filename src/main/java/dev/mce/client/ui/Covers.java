package dev.mce.client.ui;

/** A window nothing of the world is seen behind (D143): while it says so, the game does not draw the world at all. */
public interface Covers {
    /** False as soon as the world begins to show again. */
    default boolean covers() {
        return true;
    }
}
