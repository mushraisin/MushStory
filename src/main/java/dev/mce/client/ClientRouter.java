package dev.mce.client;

import dev.mce.client.anim.ClientAnims;
import dev.mce.client.dialogue.ClientDialogue;
import dev.mce.client.effect.ClientEffects;
import dev.mce.client.npc.ClientNpcs;
import dev.mce.client.play.Plays;
import dev.mce.client.quest.ClientQuests;
import dev.mce.client.scene.ChaseFeel;
import dev.mce.client.scene.ClientScenes;
import dev.mce.client.scene.DuelView;
import dev.mce.client.scene.FightKeys;
import dev.mce.client.scene.Heart;
import dev.mce.client.scene.OwnMoves;
import dev.mce.client.scene.WatchScreen;
import dev.mce.client.sound.ClientMusic;
import dev.mce.client.sound.ClientSounds;
import dev.mce.client.story.StoryKit;
import dev.mce.runtime.net.AnimPayloads;
import dev.mce.runtime.net.ClientBridge;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.net.DuelPayloads;
import dev.mce.runtime.net.EffectPayloads;
import dev.mce.runtime.net.FightPayloads;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.LangPayload;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.net.QuestPayloads;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.net.VotePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** The one {@link ClientBridge}: routes server payloads to the client services. */
final class ClientRouter implements ClientBridge {
    private final ClientDialogue dialogue;
    private final ClientScenes scenes;
    private final ClientNpcs npcs;
    private final ClientQuests quests;
    private final ClientAnims anims;
    private final StoryKit kit;
    private final ClientEffects effects;
    private final ClientSounds sounds;
    private final ClientMusic music;
    private final OwnMoves moves;
    private final Heart heart;
    private final ChaseFeel chase;
    private final FightKeys fight;
    private final DuelView duel;
    private final Plays plays;

    ClientRouter(
            ClientDialogue dialogue,
            ClientScenes scenes,
            ClientNpcs npcs,
            ClientQuests quests,
            ClientAnims anims,
            StoryKit kit,
            ClientEffects effects,
            ClientSounds sounds,
            ClientMusic music,
            OwnMoves moves,
            Heart heart,
            ChaseFeel chase,
            FightKeys fight,
            DuelView duel,
            Plays plays) {
        this.heart = heart;
        this.chase = chase;
        this.fight = fight;
        this.duel = duel;
        this.plays = plays;
        this.sounds = sounds;
        this.music = music;
        this.moves = moves;
        this.effects = effects;
        this.kit = kit;
        this.anims = anims;
        this.quests = quests;
        this.dialogue = dialogue;
        this.scenes = scenes;
        this.npcs = npcs;
    }

    @Override
    public void onNpcTable(NpcPayloads.Table payload) {
        npcs.onTable(payload);
    }

    @Override
    public void onEditorReply(dev.mce.runtime.net.EditorPayloads.Reply payload) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new EditorReplyEvent(payload));
    }

    @Override
    public void onSoundTable(dev.mce.runtime.net.SoundPayloads.Table payload) {
        sounds.onTable(payload);
    }

    @Override
    public void onSoundPiece(dev.mce.runtime.net.SoundPayloads.Piece payload) {
        sounds.onPiece(payload);
    }

    @Override
    public void onMusic(dev.mce.runtime.net.SoundPayloads.Music payload) {
        music.onMusic(payload);
    }

    @Override
    public void onAsset(dev.mce.runtime.net.AssetPayloads.Data payload) {
        if (!npcs.geos.onData(payload)) dialogue.faces().onData(payload);
    }

    @Override
    public void onNotes(KitPayloads.Notes payload) {
        kit.onNotes(payload);
    }

    @Override
    public void onStories(KitPayloads.Stories payload) {
        kit.onStories(payload);
    }

    @Override
    public void onPicture(KitPayloads.Picture payload) {
        scenes.story.onPicture(payload);
    }

    @Override
    public void onTitle(KitPayloads.Title payload) {
        kit.onTitle(payload);
    }

    @Override
    public void onValues(KitPayloads.Values payload) {
        dialogue.locale().values(payload.all());
    }

    @Override
    public void onLock(KitPayloads.Lock payload) {
        kit.onLock(payload);
    }

    @Override
    public void onExamine(KitPayloads.Examine payload) {
        kit.onExamine(payload);
    }

    @Override
    public void onFight(FightPayloads.Bar payload) {
        kit.fight().on(payload);
        npcs.fighting = payload.on() ? payload.entity() : -1;
    }

    @Override
    public void onSkills(FightPayloads.Skills payload) {
        fight.on(payload);
    }

    @Override
    public void onBlocked(FightPayloads.Blocked payload) {
        fight.on(payload);
    }

    @Override
    public void onBeside(FightPayloads.Beside payload) {
        kit.beside().on(payload);
    }

    @Override
    public void onPlay(PlayPayloads.Told payload) {
        plays.on(payload);
    }

    @Override
    public void onDuel(DuelPayloads.State payload) {
        duel.on(payload);
        npcs.fighting = payload.on() ? payload.entity() : -1;
    }

    @Override
    public void onChased(FightPayloads.Chased payload) {
        chase.on(payload);
    }

    @Override
    public void onFightMark(FightPayloads.Mark payload) {
        kit.marks().on(payload);
    }

    @Override
    public void onClocks(KitPayloads.Clocks payload) {
        kit.clocks().on(payload);
    }

    @Override
    public void onMove(KitPayloads.Move payload) {
        anims.onMove(payload);
        moves.on(payload);
    }

    @Override
    public void onHeart(KitPayloads.Heart payload) {
        heart.on(payload);
    }

    @Override
    public void onShop(ShopPayloads.Shop payload) {
        kit.onShop(payload);
    }

    @Override
    public void onLockResult(KitPayloads.LockResult payload) {
        kit.onLockResult(payload);
    }

    @Override
    public void onPrompt(KitPayloads.Prompt payload) {
        kit.onPrompt(payload);
    }

    @Override
    public void onQuestJournal(QuestPayloads.Journal payload) {
        quests.onJournal(payload);
    }

    @Override
    public void onQuestNotify(QuestPayloads.Notify payload) {
        quests.onNotify(payload);
    }

    @Override
    public void onAnimTable(AnimPayloads.Table payload) {
        anims.onTable(payload);
    }

    @Override
    public void onEffectTable(EffectPayloads.Table payload) {
        effects.onTable(payload);
    }

    @Override
    public void onEffect(EffectPayloads.Show payload) {
        effects.onShow(payload);
    }

    @Override
    public void onPlayerAnim(AnimPayloads.Player payload) {
        anims.onPlayer(payload);
    }

    @Override
    public void onNpcNotice(NpcPayloads.Notice payload) {
        npcs.onNotice(payload);
    }

    @Override
    public void onNpcBark(NpcPayloads.Bark payload) {
        npcs.onBark(payload);
    }

    @Override
    public double cameraDistanceSqr(Vec3 pos) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return camera.getPosition().distanceToSqr(pos);
    }

    @Override
    public void onLocalShake(float power, int ticks) {
        scenes.localShake(power, ticks);
    }

    @Override
    public void onLang(LangPayload payload) {
        dialogue.onLang(payload);
    }

    @Override
    public void onLine(DialoguePayloads.Line payload) {
        dialogue.onLine(payload);
    }

    @Override
    public void onChoice(DialoguePayloads.Choice payload) {
        dialogue.onChoice(payload);
    }

    @Override
    public void onShot(DialoguePayloads.Shot payload) {
        dialogue.camera().show(payload);
    }

    @Override
    public void onVote(VotePayload payload) {
        if (payload.scene()) scenes.onVote(payload);
        else dialogue.onVote(payload);
    }

    @Override
    public void onGoOn(DialoguePayloads.GoOn payload) {
        dialogue.onGoOn(payload);
    }

    @Override
    public void onClose(DialoguePayloads.Close payload) {
        dialogue.onClose(payload);
    }

    @Override
    public void onSceneStart(ScenePayloads.Start payload) {
        dialogue.camera().cut(); // a scene has its own
        scenes.onStart(payload);
        WatchScreen.onStart(scenes::onlyShows);
    }

    @Override
    public void onLand(dev.mce.runtime.net.CarryPayloads.Land payload) {
        scenes.lands.onLand(payload);
    }

    @Override
    public void onAboard(dev.mce.runtime.net.CarryPayloads.Aboard payload) {
        scenes.decks.onAboard(payload);
    }

    @Override
    public void onStruck(dev.mce.runtime.net.CarryPayloads.Struck payload) {
        scenes.targets.onStruck(payload);
    }

    @Override
    public void onSceneClock(ScenePayloads.Clock payload) {
        scenes.onClock(payload);
    }

    @Override
    public void onSceneStop(ScenePayloads.Stop payload) {
        scenes.onStop(payload);
    }
}
