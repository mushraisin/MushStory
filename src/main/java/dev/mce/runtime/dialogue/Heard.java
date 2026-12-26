package dev.mce.runtime.dialogue;

import java.util.UUID;

/** Is told what is said in the talks of a player (D105). */
@FunctionalInterface
public interface Heard {
    /**
     * @param me the player said it
     * @param key the text
     */
    void said(UUID player, boolean me, String key);
}
