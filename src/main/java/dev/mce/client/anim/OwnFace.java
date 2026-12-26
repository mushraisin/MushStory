package dev.mce.client.anim;

import dev.mce.data.model.Mien;
import dev.mce.runtime.net.AnimPayloads;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Tells the server what the player wants to move in their own face, so that the others see it too (D156). */
public final class OwnFace {
    private final Supplier<Mien> wanted;
    private Mien told;

    public OwnFace(Supplier<Mien> wanted) {
        this.wanted = wanted;
    }

    public void install(IEventBus game) {
        game.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) told = null;
        else if (mc.player.tickCount % 10 == 5 && !wanted.get().equals(told)) {
            if (!mc.player.connection.hasChannel(AnimPayloads.Mine.TYPE)) return;
            told = wanted.get();
            PacketDistributor.sendToServer(new AnimPayloads.Mine(told));
        }
    }
}
