package dev.mce.runtime.anim;

import dev.mce.data.model.Mien;
import dev.mce.data.model.ProjectDef;
import dev.mce.runtime.story.StoryProgress;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * What moves in the face of each player (D156): what the story they play allows and what they want for themselves.
 * Everybody who sees them knows it. A character of the story they play has a face of its own. Without a word of the story
 * nothing moves: skins of players are of every kind, and with many of them it looks wrong (the user, 2026-12-25).
 */
public final class Miens {
    private static final DeferredRegister<AttachmentType<?>> ATTACHED =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "mce");

    public static final Supplier<AttachmentType<Mien>> OF = ATTACHED.register(
            "mien",
            () -> AttachmentType.builder(() -> Mien.NONE)
                    .sync(
                            (of, to) -> to.connection != null && to.connection.hasChannel(SyncAttachmentsPayload.TYPE),
                            ByteBufCodecs.fromCodecWithRegistries(Mien.CODEC))
                    .build());
    /** What the settings of the player say; they send it anew with every login. */
    private static final Supplier<AttachmentType<Mien>> WANTED =
            ATTACHED.register("mien_wanted", () -> AttachmentType.builder(() -> Mien.ALL)
                    .serialize(Mien.CODEC)
                    .copyOnDeath()
                    .build());

    private Miens() {}

    public static void register(IEventBus modBus) {
        ATTACHED.register(modBus);
    }

    public static void want(ServerPlayer p, Mien own) {
        p.setData(WANTED, own);
    }

    public static void tick(MinecraftServer server, StoryProgress progress) {
        if (server.getTickCount() % 20 != 13) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            settle(
                    p,
                    progress.plays(p.getUUID())
                            .map(ProjectDef::rules)
                            .flatMap(r -> r.face())
                            .orElse(Mien.NONE));
    }

    /** @param story what the story allows */
    public static void settle(ServerPlayer p, Mien story) {
        Mien now = story.and(p.getData(WANTED));
        if (!now.equals(p.getData(OF))) p.setData(OF, now);
    }
}
