package dev.mce;

import dev.mce.core.MceInfo;
import dev.mce.core.config.ServerConfig;
import dev.mce.runtime.anim.AnimationService;
import dev.mce.runtime.authoring.AuthoringService;
import dev.mce.runtime.command.MceCommands;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.effect.EffectService;
import dev.mce.runtime.net.Handshake;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.npc.NpcTypes;
import dev.mce.runtime.play.PlayEvents;
import dev.mce.runtime.quest.QuestService;
import dev.mce.runtime.save.StorySave;
import dev.mce.runtime.scene.AlwaysScenes;
import dev.mce.runtime.scene.LastSight;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.scene.SceneGuard;
import dev.mce.runtime.story.CodeLocks;
import dev.mce.runtime.story.NoteBook;
import dev.mce.runtime.story.StoryLangSync;
import dev.mce.runtime.story.StoryManager;
import dev.mce.runtime.story.StoryProgress;
import dev.mce.runtime.story.StorySounds;
import dev.mce.runtime.trigger.BlockUse;
import dev.mce.runtime.trigger.TriggerService;
import dev.mce.runtime.variables.VariableStore;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common entry point. Runs on both the physical client and the dedicated server, so it must
 * never reference {@code dev.mce.client}, {@code dev.mce.editor} or Minecraft client classes;
 * client wiring lives in {@code dev.mce.client.MceClient}. Enforced by LayeringTest.
 */
@Mod(MceMod.MOD_ID)
public final class MceMod {
    public static final String MOD_ID = "mce";
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE");

    public MceMod(IEventBus modBus, ModContainer container) {
        ServerConfig serverConfig = new ServerConfig();
        container.registerConfig(ModConfig.Type.SERVER, serverConfig.spec());

        MceInfo info = MceInfo.detect(container, FMLEnvironment.dist);
        StoryManager stories = new StoryManager();
        VariableStore variables = new VariableStore(stories::current);
        Acquaintances acquaintances = new Acquaintances();
        DialogueService dialogues = new DialogueService(stories::current, variables, acquaintances);
        SceneDirector scenes = new SceneDirector(stories::current, variables, acquaintances);
        NpcTypes npcTypes = new NpcTypes(MOD_ID);
        dev.mce.core.Ready.here(net.neoforged.fml.ModList.get().isLoaded(dev.mce.core.Ready.MOD));
        npcTypes.register(modBus);
        dev.mce.runtime.play.MedicineItems.register(MOD_ID, modBus);
        dev.mce.runtime.play.FarItems.register(MOD_ID, modBus);
        dev.mce.runtime.play.HideBlocks.register(MOD_ID, modBus);
        dev.mce.runtime.play.StillBowl.register(MOD_ID, modBus, dev.mce.runtime.play.HideBlocks.TAB);
        dev.mce.runtime.stage.GateBlock.register(MOD_ID, modBus, dev.mce.runtime.play.HideBlocks.TAB);
        dev.mce.runtime.stage.LightBlock.register(MOD_ID, modBus, dev.mce.runtime.play.HideBlocks.TAB);
        dev.mce.runtime.play.DriftBlocks.register(MOD_ID, modBus);
        dev.mce.runtime.play.Handlights.register(MOD_ID, modBus);
        dev.mce.runtime.play.Fragments.register(MOD_ID, modBus, NeoForge.EVENT_BUS);
        dev.mce.runtime.bag.Bags.register(modBus, NeoForge.EVENT_BUS);
        dev.mce.runtime.play.Always.register();
        dev.mce.runtime.anim.Manners.register(modBus);
        dev.mce.runtime.anim.Miens.register(modBus);
        NpcService npcs = new NpcService(stories::current, variables, acquaintances, npcTypes);
        QuestService quests = new QuestService(stories::current, variables);
        TriggerService triggers = new TriggerService(
                stories::current,
                p -> scenes.watching(p.getUUID()).isPresent(),
                p -> dialogues.inDialogue(p.getUUID()));
        NoteBook notes = new NoteBook(stories::current);
        CodeLocks locks = new CodeLocks();
        StoryProgress progress = new StoryProgress(stories::current);
        BlockUse blockUse = new BlockUse(triggers);
        StorySave save = new StorySave(variables, quests, triggers, acquaintances, dialogues.picked(), notes, progress);
        AuthoringService authoring = new AuthoringService(stories, info.modVersion());
        dialogues.onCompleted(quests::onDialogueCompleted);
        dialogues.begins = quests::onDialogueStarted;
        dialogues.onSaid(dev.mce.runtime.play.DeviceRun::said);
        npcs.connect(dialogues, scenes);
        dialogues.connectNpcs(npcs);
        scenes.connectNpcs(npcs);
        scenes.connect(dialogues);
        dialogues.connectScenes((player, scene) ->
                scenes.start(scene, player, java.util.List.of(player)) == SceneDirector.StartResult.STARTED);
        AnimationService animations = new AnimationService(stories::current);
        EffectService effects = new EffectService(stories::current);
        MceServices services = new MceServices(
                info,
                serverConfig,
                stories,
                variables,
                dialogues,
                scenes,
                npcs,
                quests,
                triggers,
                authoring,
                animations,
                notes,
                locks,
                progress,
                effects);
        MceServices.init(services);

        StoryLangSync lang = new StoryLangSync(stories::current);
        stories.addRebuildListener(lang::onRebuild);
        dev.mce.runtime.story.StoryValues.listen(NeoForge.EVENT_BUS, stories, variables);
        stories.addRebuildListener(npcs::onRebuild);
        stories.addRebuildListener(quests::onRebuild);
        stories.addRebuildListener(notes::onRebuild);
        stories.addRebuildListener(progress::onRebuild);
        stories.addRebuildListener(animations::onRebuild);
        stories.addRebuildListener(effects::onRebuild);
        stories.addRebuildListener(
                (server, r) -> StorySounds.tell(server, server.getPlayerList().getPlayers()));
        Handshake handshake = new Handshake(info.modVersion());
        modBus.addListener(new MceNetwork(services::clientBridge, dialogues, scenes, locks, handshake)::onRegister);
        modBus.addListener(handshake::onRegisterTasks);

        NeoForge.EVENT_BUS.addListener(MceCommands::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(stories::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(stories::onServerStarting);
        dev.mce.runtime.stage.StageLevels.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(stories::onServerStopped);
        // lang before dialogue: a resumed line needs its text table first
        NeoForge.EVENT_BUS.addListener(lang::onLogin);
        NeoForge.EVENT_BUS.addListener(animations::onLogin);
        NeoForge.EVENT_BUS.addListener(effects::onLogin);
        NeoForge.EVENT_BUS.addListener(StorySounds::onLogin);
        NeoForge.EVENT_BUS.addListener(progress.world()::onJoin);
        NeoForge.EVENT_BUS.addListener(animations::onLogout);
        NeoForge.EVENT_BUS.addListener(animations::onStartTracking);
        dev.mce.runtime.npc.ReactSigns.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(npcs::onLogin);
        dev.mce.runtime.npc.NpcPlaces.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(scenes::onLogin);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                quests.sendJournal(p);
                notes.onLogin(p);
                progress.onLogin(p);
                progress.world().tell(p);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) progress.world().tell(p);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                dev.mce.runtime.story.StoryOpen.left(p);
                dev.mce.runtime.story.Titles.left(p);
            }
            dialogues.them.left(e.getEntity().getUUID());
            dev.mce.runtime.story.StoryPause.left(e.getEntity().getUUID());
            dev.mce.runtime.play.RoleGifts.left(e.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.ServerChatEvent.class, e -> {
            ServerPlayer p = e.getPlayer(); // it may come from another thread
            p.server.execute(() -> triggers.says(p, e.getRawText()));
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            npcs.pairs().tick(e.getServer());
            npcs.reach().tick();
            if (e.getServer().getTickCount() % 400 == 0) dev.mce.runtime.npc.NpcPlaces.rounds(e.getServer());
            npcs.turns().tick(e.getServer());
            quests.tick(e.getServer());
            triggers.tick(e.getServer());
            dev.mce.runtime.play.Always.tick(e.getServer(), progress);
            dev.mce.runtime.play.Panels.tick(e.getServer(), progress);
            dev.mce.runtime.play.Worlds.tick(e.getServer());
            dev.mce.runtime.story.StoryPause.tick(e.getServer());
            dev.mce.runtime.story.StoryOpen.tick(e.getServer());
            dev.mce.runtime.play.RoleGifts.tick(e.getServer());
            dev.mce.runtime.anim.Manners.tick(e.getServer(), progress);
            dev.mce.runtime.anim.Miens.tick(e.getServer(), progress);
            e.getServer().getPlayerList().getPlayers().forEach(dev.mce.runtime.play.Handlights::tick);
            e.getServer().getPlayerList().getPlayers().forEach(dev.mce.runtime.play.Lenses::tick);
            progress.tick(e.getServer());
            blockUse.tick(e.getServer());
            authoring.builder().tick(e.getServer());
            dev.mce.runtime.stage.StageCopy.tick();
        });
        NeoForge.EVENT_BUS.addListener(progress.moves()::onStartTracking);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, progress.defence()::onDamage);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, progress.duels()::onDamage);
        PlayEvents.listen(NeoForge.EVENT_BUS, progress);
        dev.mce.runtime.play.Zones.listen(NeoForge.EVENT_BUS);
        dev.mce.runtime.play.Worlds.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) progress.moves().again(p);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) progress.moves().again(p);
        });
        NeoForge.EVENT_BUS.addListener(blockUse::onUse);
        NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, quests::onKill);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                npcs.pairs().onLogout(p);
                locks.forget(p);
                blockUse.forget(p);
                authoring.builder().onLogout(p);
                dev.mce.runtime.authoring.TryOut.end(p);
            }
        });
        NeoForge.EVENT_BUS.addListener(save::onServerStarted);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.event.server.ServerStartedEvent.class,
                e -> dev.mce.runtime.scene.Afloat.begins(e.getServer()));
        dev.mce.runtime.save.Beginning.listen(NeoForge.EVENT_BUS); // after the progress is there
        dev.mce.runtime.save.PlayedWatch.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(save::onServerTick);
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> save.onServerStopping());
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
            save.onServerStopped();
            npcs.reach().clear();
            dev.mce.runtime.stage.StageCopy.clear();
        });
        NeoForge.EVENT_BUS.addListener(dialogues::onLogin);
        NeoForge.EVENT_BUS.addListener(dialogues::onServerTick);
        LastSight sight = new LastSight(scenes);
        AlwaysScenes always = new AlwaysScenes(stories::current, scenes);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) always.forget(p);
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            scenes.tick(e.getServer());
            dev.mce.runtime.scene.Movers.tick(e.getServer());
            dev.mce.runtime.terrain.Rifts.tick(e.getServer());
            dev.mce.runtime.power.Powers.tick(e.getServer());
            always.tick(e.getServer());
            sight.tick(e.getServer());
        });
        NeoForge.EVENT_BUS.addListener(dev.mce.runtime.scene.Movers::onUse);
        dev.mce.runtime.power.Floating.listen(NeoForge.EVENT_BUS);
        dev.mce.runtime.power.Domes.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(sight::onClone);
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> sight.clear());
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
            dev.mce.runtime.play.Worlds.clear();
            dev.mce.runtime.story.StoryPause.clear();
            dev.mce.runtime.play.RoleGifts.clear();
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> scenes.onServerStopping());
        new SceneGuard(scenes, serverConfig).register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(dialogues::onServerStopped);
        NeoForge.EVENT_BUS.addListener(variables::onServerStopped);
        NeoForge.EVENT_BUS.addListener(acquaintances::onServerStopped);
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> locks.clear());
        LOGGER.info("MCE {} initialised on {} (NeoForge {})", info.modVersion(), info.dist(), info.neoForgeVersion());
    }
}
