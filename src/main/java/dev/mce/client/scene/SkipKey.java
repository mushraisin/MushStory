package dev.mce.client.scene;

import dev.mce.runtime.net.ScenePayloads;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.network.PacketDistributor;

/** Leaving out a scene: the first press asks, the second one does it. */
final class SkipKey {
    private static final int WINDOW = 60;

    final KeyMapping key;
    private int armed;

    SkipKey(KeyMapping key) {
        this.key = key;
    }

    boolean armed() {
        return armed > 0;
    }

    void rest() {
        armed = 0;
    }

    void tick() {
        if (armed > 0) armed--;
    }

    void pressed(ScenePlayback in) {
        while (key.consumeClick()) {
            if (!in.skippable || in.control >= 0) continue;
            if (armed > 0) PacketDistributor.sendToServer(new ScenePayloads.Skip(in.instance));
            armed = armed > 0 ? 0 : WINDOW;
        }
    }
}
