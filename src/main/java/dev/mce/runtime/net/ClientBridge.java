package dev.mce.runtime.net;

/**
 * Receives server → client payloads on the client main thread. Implemented in
 * {@code dev.mce.client} and installed into {@code MceServices} by the client entry point, so
 * common code never references client classes.
 */
public interface ClientBridge {
    void onLang(LangPayload payload);

    void onLine(DialoguePayloads.Line payload);

    void onChoice(DialoguePayloads.Choice payload);

    void onVote(VotePayload payload);

    void onClose(DialoguePayloads.Close payload);

    void onGoOn(DialoguePayloads.GoOn payload);

    void onShot(DialoguePayloads.Shot payload);

    void onSceneStart(ScenePayloads.Start payload);

    void onLand(CarryPayloads.Land payload);

    void onAboard(CarryPayloads.Aboard payload);

    void onStruck(CarryPayloads.Struck payload);

    void onSceneClock(ScenePayloads.Clock payload);

    void onSceneStop(ScenePayloads.Stop payload);

    void onNpcTable(NpcPayloads.Table payload);

    void onAnimTable(AnimPayloads.Table payload);

    void onEffectTable(EffectPayloads.Table payload);

    void onEffect(EffectPayloads.Show payload);

    void onPlayerAnim(AnimPayloads.Player payload);

    void onNpcNotice(NpcPayloads.Notice payload);

    void onNpcBark(NpcPayloads.Bark payload);

    void onQuestJournal(QuestPayloads.Journal payload);

    void onQuestNotify(QuestPayloads.Notify payload);

    void onNotes(KitPayloads.Notes payload);

    void onStories(KitPayloads.Stories payload);

    void onTitle(KitPayloads.Title payload);

    void onPicture(KitPayloads.Picture payload);

    void onLock(KitPayloads.Lock payload);

    void onValues(KitPayloads.Values payload);

    void onExamine(KitPayloads.Examine payload);

    void onFight(FightPayloads.Bar payload);

    void onSkills(FightPayloads.Skills payload);

    void onBlocked(FightPayloads.Blocked payload);

    void onBeside(FightPayloads.Beside payload);

    void onPlay(PlayPayloads.Told payload);

    void onDuel(DuelPayloads.State payload);

    void onChased(FightPayloads.Chased payload);

    void onFightMark(FightPayloads.Mark payload);

    void onClocks(KitPayloads.Clocks payload);

    void onMove(KitPayloads.Move payload);

    void onHeart(KitPayloads.Heart payload);

    void onShop(ShopPayloads.Shop payload);

    void onLockResult(KitPayloads.LockResult payload);

    void onPrompt(KitPayloads.Prompt payload);

    void onEditorReply(EditorPayloads.Reply payload);

    void onSoundTable(SoundPayloads.Table payload);

    void onSoundPiece(SoundPayloads.Piece payload);

    void onMusic(SoundPayloads.Music payload);

    void onAsset(AssetPayloads.Data payload);

    /** Squared distance from the client camera to a point (for local effects). */
    double cameraDistanceSqr(net.minecraft.world.phys.Vec3 pos);

    /** Camera shake from an animation keyframe near this client. */
    void onLocalShake(float power, int ticks);
}
