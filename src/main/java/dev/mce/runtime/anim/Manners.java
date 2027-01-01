package dev.mce.runtime.anim;

import dev.mce.data.model.Manner;
import dev.mce.data.model.ProjectDef;
import dev.mce.runtime.story.StoryProgress;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** How each player moves, as the story they play says; everybody who sees them knows it (D144). */
public final class Manners {
    private static final DeferredRegister<AttachmentType<?>> ATTACHED =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "mce");
    private static final Manner AS_THE_GAME = new Manner(
            false,
            Manner.USUAL.idle(),
            Manner.USUAL.walk(),
            Manner.USUAL.run(),
            Manner.USUAL.sneak(),
            Manner.USUAL.air(),
            Manner.USUAL.climb(),
            Manner.USUAL.water(),
            true,
            Manner.USUAL.mood());

    public static final Supplier<AttachmentType<Manner>> OF = ATTACHED.register(
            "manner",
            () -> AttachmentType.builder(() -> Manner.USUAL)
                    .sync(
                            (of, to) -> to.connection != null && to.connection.hasChannel(SyncAttachmentsPayload.TYPE),
                            ByteBufCodecs.fromCodecWithRegistries(Manner.CODEC))
                    .build());

    /** Made with the first look at it, which has to be before a world is. */
    private static final class Rule {
        private static final GameRules.Key<GameRules.BooleanValue> ON =
                GameRules.register("mceMoves", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));
    }

    private Manners() {}

    public static void register(IEventBus modBus) {
        ATTACHED.register(modBus);
        Rule.ON.getId();
    }

    public static void tick(MinecraftServer server, StoryProgress progress) {
        if (server.getTickCount() % 20 != 9) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Manner want = p.serverLevel().getGameRules().getBoolean(Rule.ON)
                    ? progress.plays(p.getUUID())
                            .map(ProjectDef::rules)
                            .flatMap(r -> r.moves())
                            .orElse(dev.mce.core.Ready.here() ? Manner.USUAL : AS_THE_GAME)
                    : AS_THE_GAME;
            if (!want.equals(p.getData(OF))) p.setData(OF, want);
        }
    }
}
