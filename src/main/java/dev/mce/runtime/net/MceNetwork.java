package dev.mce.runtime.net;

import dev.mce.MceServices;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.story.CodeLocks;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers all MCE payloads. Handlers run on the main thread ({@link HandlerThread#MAIN}).
 * Client-bound payloads go to the {@link ClientBridge} if one is installed (physical client).
 */
public final class MceNetwork {
    /** Bump when any payload layout changes; {@link Handshake} refuses mismatched clients with a clear message. */
    public static final String PROTOCOL = "33";
    /** Channel version NeoForge negotiates; stays fixed so the handshake can explain mismatches (D15). */
    static final String WIRE = "1";

    private final Supplier<Optional<ClientBridge>> client;
    private final DialogueService dialogues;
    private final SceneDirector scenes;
    private final CodeLocks locks;

    private final Handshake handshake;
    private final Parts parts = new Parts();
    private final RateLimiter limiter = new RateLimiter(20);
    /** Nobody presses a key faster than this by hand. */
    private final RateLimiter presses = new RateLimiter(25);

    public MceNetwork(
            Supplier<Optional<ClientBridge>> client,
            DialogueService dialogues,
            SceneDirector scenes,
            CodeLocks locks,
            Handshake handshake) {
        this.handshake = handshake;
        this.client = client;
        this.dialogues = dialogues;
        this.scenes = scenes;
        this.locks = locks;
    }

    public void onRegister(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("mce").versioned(WIRE).executesOn(HandlerThread.MAIN);
        handshake.register(r);
        r.playToClient(
                Parts.Part.TYPE,
                Parts.Part.CODEC,
                (p, c) -> parts.join(p, c.player().registryAccess())
                        .ifPresent(whole -> client.get().ifPresent(b -> joined(whole, b))));
        r.playToClient(
                VotePayload.TYPE, VotePayload.CODEC, (p, c) -> client.get().ifPresent(b -> b.onVote(p)));
        r.playToClient(
                LangPayload.TYPE, LangPayload.CODEC, (p, c) -> client.get().ifPresent(b -> b.onLang(p)));
        r.playToClient(
                DialoguePayloads.Line.TYPE,
                DialoguePayloads.Line.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onLine(p)));
        r.playToClient(
                DialoguePayloads.Choice.TYPE,
                DialoguePayloads.Choice.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onChoice(p)));
        r.playToClient(
                DialoguePayloads.Close.TYPE,
                DialoguePayloads.Close.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onClose(p)));
        r.playToClient(
                DialoguePayloads.GoOn.TYPE,
                DialoguePayloads.GoOn.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onGoOn(p)));
        r.playToClient(
                DialoguePayloads.Shot.TYPE,
                DialoguePayloads.Shot.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onShot(p)));
        r.playToClient(
                ScenePayloads.Start.TYPE,
                ScenePayloads.Start.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onSceneStart(p)));
        r.playToClient(
                CarryPayloads.Land.TYPE,
                CarryPayloads.Land.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onLand(p)));
        r.playBidirectional(CarryPayloads.Aboard.TYPE, CarryPayloads.Aboard.CODEC, (p, c) -> {
            if (c.flow().isClientbound()) client.get().ifPresent(b -> b.onAboard(p));
            else server(c).ifPresent(sp -> scenes.aboard(sp, p));
        });
        r.playBidirectional(CarryPayloads.Struck.TYPE, CarryPayloads.Struck.CODEC, (p, c) -> {
            if (c.flow().isClientbound()) client.get().ifPresent(b -> b.onStruck(p));
            else server(c).ifPresent(sp -> scenes.strikes(sp, p));
        });
        r.playToClient(
                ScenePayloads.Clock.TYPE,
                ScenePayloads.Clock.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onSceneClock(p)));
        r.playToClient(
                ScenePayloads.Stop.TYPE,
                ScenePayloads.Stop.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onSceneStop(p)));
        r.playToClient(
                NpcPayloads.Table.TYPE,
                NpcPayloads.Table.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onNpcTable(p)));
        r.playToClient(
                QuestPayloads.Journal.TYPE,
                QuestPayloads.Journal.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onQuestJournal(p)));
        r.playToClient(
                QuestPayloads.Notify.TYPE,
                QuestPayloads.Notify.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onQuestNotify(p)));
        r.playToClient(
                NpcPayloads.Notice.TYPE,
                NpcPayloads.Notice.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onNpcNotice(p)));
        r.playToClient(
                NpcPayloads.Bark.TYPE,
                NpcPayloads.Bark.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onNpcBark(p)));
        r.playToClient(
                AnimPayloads.Table.TYPE,
                AnimPayloads.Table.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onAnimTable(p)));
        r.playToClient(
                EffectPayloads.Table.TYPE,
                EffectPayloads.Table.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onEffectTable(p)));
        r.playToClient(
                EffectPayloads.Show.TYPE,
                EffectPayloads.Show.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onEffect(p)));
        r.playToClient(
                AnimPayloads.Player.TYPE,
                AnimPayloads.Player.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onPlayerAnim(p)));
        r.playToServer(
                AnimPayloads.Mine.TYPE,
                AnimPayloads.Mine.CODEC,
                (p, c) -> server(c)
                        .filter(limiter::allow)
                        .ifPresent(sp -> dev.mce.runtime.anim.Miens.want(sp, p.face())));
        r.playToClient(
                EditorPayloads.Reply.TYPE,
                EditorPayloads.Reply.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onEditorReply(p)));
        r.playToServer(
                EditorPayloads.Request.TYPE,
                EditorPayloads.Request.CODEC,
                (p, c) -> server(c)
                        .filter(limiter::allow)
                        .ifPresent(sp ->
                                dev.mce.MceServices.get().authoring().editor().onRequest(sp, p)));
        r.playToServer(
                EditorPayloads.SavePart.TYPE,
                EditorPayloads.SavePart.CODEC,
                (p, c) -> server(c)
                        .ifPresent(sp ->
                                dev.mce.MceServices.get().authoring().editor().onSavePart(sp, p)));
        r.playToClient(
                AssetPayloads.Data.TYPE,
                AssetPayloads.Data.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onAsset(p)));
        r.playToServer(
                AssetPayloads.Ask.TYPE,
                AssetPayloads.Ask.CODEC,
                (p, c) -> server(c)
                        .filter(limiter::allow)
                        .ifPresent(sp -> dev.mce.runtime.story.StoryAssets.onAsk(sp, p)));
        r.playToClient(
                SoundPayloads.Table.TYPE,
                SoundPayloads.Table.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onSoundTable(p)));
        r.playToClient(
                SoundPayloads.Piece.TYPE,
                SoundPayloads.Piece.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onSoundPiece(p)));
        r.playToClient(
                SoundPayloads.Music.TYPE,
                SoundPayloads.Music.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onMusic(p)));
        // one is asked for after the other, so their number is limited by the way there and back
        r.playToServer(
                SoundPayloads.Ask.TYPE,
                SoundPayloads.Ask.CODEC,
                (p, c) -> server(c)
                        .filter(presses::allow)
                        .ifPresent(sp -> dev.mce.runtime.story.StorySounds.onAsk(sp, p)));
        r.playToClient(
                KitPayloads.Notes.TYPE,
                KitPayloads.Notes.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onNotes(p)));
        r.playToClient(
                KitPayloads.Stories.TYPE,
                KitPayloads.Stories.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onStories(p)));
        r.playToClient(
                KitPayloads.Title.TYPE,
                KitPayloads.Title.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onTitle(p)));
        r.playToClient(
                KitPayloads.Picture.TYPE,
                KitPayloads.Picture.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onPicture(p)));
        r.playToClient(
                KitPayloads.Values.TYPE,
                KitPayloads.Values.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onValues(p)));
        r.playToClient(
                KitPayloads.Lock.TYPE,
                KitPayloads.Lock.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onLock(p)));
        r.playToClient(
                KitPayloads.Examine.TYPE,
                KitPayloads.Examine.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onExamine(p)));
        r.playToServer(
                KitPayloads.Examined.TYPE,
                KitPayloads.Examined.CODEC,
                (p, c) -> server(c).filter(limiter::allow).ifPresent(sp -> locks.onExamined(sp, p)));
        r.playToClient(
                KitPayloads.Clocks.TYPE,
                KitPayloads.Clocks.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onClocks(p)));
        r.playToClient(
                FightPayloads.Bar.TYPE,
                FightPayloads.Bar.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onFight(p)));
        r.playToClient(
                FightPayloads.Skills.TYPE,
                FightPayloads.Skills.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onSkills(p)));
        r.playToClient(
                PlayPayloads.Told.TYPE,
                PlayPayloads.Told.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onPlay(p)));
        r.playToServer(
                PlayPayloads.Done.TYPE,
                PlayPayloads.Done.CODEC,
                (p, c) -> server(c).filter(sp -> p.part().equals("pause") || limiter.allow(sp)).ifPresent(sp -> {
                    if (p.part().equals("pause")) {
                        dev.mce.runtime.story.StoryPause.says(sp, p.what().contains("true"));
                        return;
                    }
                    var part = MceServices.get().progress().own(p.part());
                    if (part != null) part.onDone(sp, p.json());
                    else if (p.part().equals(dev.mce.runtime.power.Powers.PART)) dev.mce.runtime.power.Powers.told(sp, p.json());
                    else if (p.part().equals("roles_open")) dev.mce.runtime.play.RoleGifts.look(sp);
                    else if (p.part().equals(dev.mce.runtime.play.Panels.KEYS)) dev.mce.runtime.play.Panels.pressed(sp, p.json());
                }));
        r.playToClient(
                DuelPayloads.State.TYPE,
                DuelPayloads.State.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onDuel(p)));
        r.playToServer(
                DuelPayloads.Answer.TYPE,
                DuelPayloads.Answer.CODEC,
                (p, c) -> server(c)
                        .filter(limiter::allow)
                        .ifPresent(sp -> MceServices.get().progress().duels().onAnswer(sp, p)));
        r.playToClient(
                FightPayloads.Beside.TYPE,
                FightPayloads.Beside.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onBeside(p)));
        r.playToServer(
                FightPayloads.Give.TYPE,
                FightPayloads.Give.CODEC,
                (p, c) -> server(c)
                        .filter(limiter::allow)
                        .ifPresent(
                                sp -> MceServices.get().progress().companions().onOrder(sp, p)));
        r.playToClient(
                FightPayloads.Blocked.TYPE,
                FightPayloads.Blocked.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onBlocked(p)));
        r.playToServer(
                FightPayloads.Dodge.TYPE,
                FightPayloads.Dodge.CODEC,
                (p, c) -> server(c)
                        .filter(limiter::allow)
                        .ifPresent(sp -> MceServices.get().progress().defence().onDodge(sp, p)));
        // letting go must never be lost
        r.playToServer(
                FightPayloads.Guard.TYPE,
                FightPayloads.Guard.CODEC,
                (p, c) -> server(c)
                        .filter(sp -> !p.on() || presses.allow(sp))
                        .ifPresent(sp -> MceServices.get().progress().defence().onGuard(sp, p)));
        r.playToClient(
                FightPayloads.Chased.TYPE,
                FightPayloads.Chased.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onChased(p)));
        r.playToClient(
                FightPayloads.Mark.TYPE,
                FightPayloads.Mark.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onFightMark(p)));
        r.playToClient(
                KitPayloads.Move.TYPE,
                KitPayloads.Move.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onMove(p)));
        r.playToClient(
                KitPayloads.Heart.TYPE,
                KitPayloads.Heart.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onHeart(p)));
        r.playToClient(
                ShopPayloads.Shop.TYPE,
                ShopPayloads.Shop.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onShop(p)));
        r.playToServer(
                ShopPayloads.Buy.TYPE,
                ShopPayloads.Buy.CODEC,
                (p, c) -> server(c)
                        .filter(limiter::allow)
                        .ifPresent(sp -> MceServices.get().progress().shops().onBuy(sp, p)));
        r.playToClient(
                KitPayloads.LockResult.TYPE,
                KitPayloads.LockResult.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onLockResult(p)));
        r.playToClient(
                KitPayloads.Prompt.TYPE,
                KitPayloads.Prompt.CODEC,
                (p, c) -> client.get().ifPresent(b -> b.onPrompt(p)));
        r.playToServer(
                KitPayloads.LockTry.TYPE,
                KitPayloads.LockTry.CODEC,
                (p, c) -> server(c).filter(limiter::allow).ifPresent(sp -> locks.onTry(sp, p)));
        r.playToServer(
                ScenePayloads.Skip.TYPE,
                ScenePayloads.Skip.CODEC,
                (p, c) -> server(c).filter(limiter::allow).ifPresent(sp -> scenes.skip(sp, p.instance())));
        r.playToServer(
                ScenePayloads.Wind.TYPE,
                ScenePayloads.Wind.CODEC,
                (p, c) -> server(c).filter(limiter::allow).ifPresent(sp -> scenes.rewind.wind(sp, p.how())));
        // a key going up must never be lost, or a hold goes on for ever; the rest is cheap
        r.playToServer(
                ScenePayloads.Press.TYPE,
                ScenePayloads.Press.CODEC,
                (p, c) -> server(c).filter(sp -> !p.down() || presses.allow(sp)).ifPresent(sp -> scenes.press(sp, p)));
        r.playToServer(
                DialoguePayloads.Advance.TYPE,
                DialoguePayloads.Advance.CODEC,
                (p, c) -> server(c).filter(limiter::allow).ifPresent(sp -> dialogues.onAdvance(sp, p)));
        r.playToServer(
                DialoguePayloads.Acted.TYPE,
                DialoguePayloads.Acted.CODEC,
                (p, c) -> server(c).filter(limiter::allow).ifPresent(sp -> dialogues.onActed(sp, p)));
        r.playToServer(
                DialoguePayloads.Choose.TYPE,
                DialoguePayloads.Choose.CODEC,
                (p, c) -> server(c).filter(limiter::allow).ifPresent(sp -> dialogues.onChoose(sp, p)));
    }

    /**
     * Sends only if the player's connection negotiated the channel (MCE on the client); vanilla
     * and mock connections are skipped instead of failing.
     */
    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            Parts.of(payload, player.registryAccess()).forEach(p -> PacketDistributor.sendToPlayer(player, p));
        }
    }

    /** The same for everybody who sees the entity. */
    public static void near(Entity of, CustomPacketPayload payload) {
        if (of.level() instanceof ServerLevel level) {
            level.getChunkSource().chunkMap.getPlayersWatching(of).forEach(p -> send(p, payload));
        }
    }

    private static void joined(CustomPacketPayload whole, ClientBridge b) {
        switch (whole) {
            case ScenePayloads.Start p -> b.onSceneStart(p);
            case CarryPayloads.Land p -> b.onLand(p);
            case AnimPayloads.Table p -> b.onAnimTable(p);
            case EffectPayloads.Table p -> b.onEffectTable(p);
            case NpcPayloads.Table p -> b.onNpcTable(p);
            case EditorPayloads.Reply p -> b.onEditorReply(p);
            default -> throw new IllegalStateException("no handler for " + whole.type());
        }
    }

    private static Optional<ServerPlayer> server(IPayloadContext c) {
        return c.player() instanceof ServerPlayer sp ? Optional.of(sp) : Optional.empty();
    }
}
