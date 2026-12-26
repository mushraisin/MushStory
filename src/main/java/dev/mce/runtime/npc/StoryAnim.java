package dev.mce.runtime.npc;

/** A story animation set on this NPC; {@code serial} restarts it when set again. */
public record StoryAnim(String name, boolean loop, double speed, int serial, long start) {
    /** GeckoLib animation name. */
    public String path() {
        return name.substring(name.indexOf(':') + 1);
    }
}
