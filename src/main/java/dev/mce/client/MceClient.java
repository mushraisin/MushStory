package dev.mce.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.Mannequin;
import dev.mce.client.anim.OwnFace;
import dev.mce.client.anim.PlayerBodies;
import dev.mce.client.config.ClientConfig;
import dev.mce.client.dialogue.ClientDialogue;
import dev.mce.client.dialogue.DialogueScreen;
import dev.mce.client.effect.ClientEffects;
import dev.mce.client.effect.EffectEvent;
import dev.mce.client.light.StoryLights;
import dev.mce.client.look.Layer;
import dev.mce.client.look.Looks;
import dev.mce.client.menu.Menus;
import dev.mce.client.npc.ClientNpcs;
import dev.mce.client.npc.NpcRenderer;
import dev.mce.client.play.PlayTools;
import dev.mce.client.play.Plays;
import dev.mce.client.play.RideView;
import dev.mce.client.quest.ClientQuests;
import dev.mce.client.scene.ChaseFeel;
import dev.mce.client.scene.ClientScenes;
import dev.mce.client.scene.DuelView;
import dev.mce.client.scene.FightKeys;
import dev.mce.client.scene.Heart;
import dev.mce.client.scene.OwnMoves;
import dev.mce.client.scene.SceneGhosts;
import dev.mce.client.scene.SceneHud;
import dev.mce.client.scene.SteadyFov;
import dev.mce.client.scene.WatchScreen;
import dev.mce.client.selftest.SelfTest;
import dev.mce.client.sky.DaySky;
import dev.mce.client.sky.SkyPainter;
import dev.mce.client.sound.ClientMusic;
import dev.mce.client.sound.ClientSounds;
import dev.mce.client.sound.MusicSlider;
import dev.mce.client.sound.StorySoundEvent;
import dev.mce.client.story.BesideHud;
import dev.mce.client.story.StoryKit;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Projection;
import dev.mce.compat.PlayerAnimatorBridge;
import dev.mce.compat.ShaderPacks;
import dev.mce.runtime.net.QuestPayloads;
import java.util.Optional;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import org.lwjgl.glfw.GLFW;

/**
 * Client-only entry point. FML constructs it only on the physical client, which is what keeps
 * every client class out of the dedicated server (no {@code @OnlyIn}, see ARCHITECTURE §2.3).
 */
@Mod(value = MceMod.MOD_ID, dist = Dist.CLIENT)
public final class MceClient {
    // Client services receive their dependencies from this instance (constructor injection)
    // instead of a second static locator; MceServices stays the only static holder.
    private final ClientConfig config;
    private final StoryLocale locale = new StoryLocale();
    private final ClientDialogue dialogue;

    public MceClient(IEventBus modBus, ModContainer container) {
        config = new ClientConfig();
        container.registerConfig(ModConfig.Type.CLIENT, config.spec());
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        KeyMapping continueKey = new KeyMapping(
                "key.mce.dialogue_continue", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.mce");
        // R both continues dialogue lines and skips scenes (two presses), one key to learn
        Projection screen = new Projection();
        NeoForge.EVENT_BUS.addListener(DraftWordsEvent.class, e -> locale.draft(e.words()));
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, screen::onRenderLevel);
        ClientScenes[] shaken = new ClientScenes[1];
        ClientAnims anims = new ClientAnims((power, ticks) -> shaken[0].localShake(power, ticks));
        dialogue = new ClientDialogue(
                locale, config, continueKey, anims.speakers, () -> shaken[0] != null && shaken[0].playing());
        NeoForge.EVENT_BUS.addListener(SightEvent.Prompt.class, dialogue::prompts);
        PlayerAnimatorBridge.install(anims::pose, anims::ownHands);
        ShaderPacks.keys(modBus);
        Layer.listen(modBus);
        NeoForge.EVENT_BUS.addListener(AnimsEvent.class, e -> e.answer(anims));
        new PlayerBodies(anims, config::faces).install(modBus, NeoForge.EVENT_BUS);
        new OwnFace(config::ownFace).install(NeoForge.EVENT_BUS);
        StoryLights lights = new StoryLights();
        ClientScenes scenes = new ClientScenes(continueKey, anims, config::sceneEffects, locale, screen, lights);
        shaken[0] = scenes;
        scenes.wind.listen(modBus, scenes, config::rewind, config::rewind);
        SceneHud sceneHud = new SceneHud(scenes, locale, dialogue.faces());
        ClientNpcs npcs = new ClientNpcs(
                locale,
                dialogue.faces(),
                config,
                () -> scenes.playing() || dialogue.camera().filming(), // names only clutter a shot
                anims.speakers,
                screen,
                lights);
        anims.mannerFrom(npcs::manner);
        KeyMapping journalKey =
                new KeyMapping("key.mce.journal", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.mce");
        ClientEffects effects = new ClientEffects(anims, dialogue.faces());
        effects.ofScene(scenes::effects);
        modBus.addListener(RegisterShadersEvent.class, effects::onShaders);
        effects.auras(npcs::aura);
        modBus.addListener(RegisterShadersEvent.class, lights::onShaders);
        modBus.addListener(RegisterShadersEvent.class, SceneGhosts::register);
        modBus.addListener(RegisterShadersEvent.class, SkyPainter::register);
        modBus.addListener(RegisterShadersEvent.class, DaySky::register);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, lights::onRender);
        NeoForge.EVENT_BUS.addListener(SkyEvent.Done.class, lights::onDone);
        ClientQuests quests = new ClientQuests(locale, journalKey, scenes::playing, config::questMarkers, screen);
        StoryKit kit = new StoryKit(locale, scenes::playing, quests::onNotify);
        quests.connect(kit);
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> e.register(journalKey));
        modBus.addListener(
                EntityRenderersEvent.RegisterRenderers.class,
                e -> e.registerEntityRenderer(
                        MceServices.get().npcs().types().npc(), ctx -> new NpcRenderer(ctx, npcs, anims)));
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> e.register(continueKey));
        Heart heart = new Heart(config::sceneEffects);
        KeyMapping backKey =
                new KeyMapping("key.mce.back", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.mce");
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> e.register(backKey));
        ChaseFeel chase = new ChaseFeel(config::sceneEffects, backKey);
        NeoForge.EVENT_BUS.addListener(CameraPlacedEvent.class, chase::onPlaced);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, chase::onHand);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, chase::onStage);
        KeyMapping dodgeKey = new KeyMapping(
                "key.mce.dodge", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.mce");
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> e.register(dodgeKey));
        KeyMapping ordersKey =
                new KeyMapping("key.mce.orders", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.mce");
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> e.register(ordersKey));
        kit.beside(new BesideHud(locale, npcs, ordersKey));
        DuelView duel = new DuelView(locale);
        NeoForge.EVENT_BUS.addListener(CameraPlacedEvent.class, duel::onPlaced);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, duel::onFov);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, duel::onFog);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, duel::onStage);
        NeoForge.EVENT_BUS.addListener(SkyEvent.Paint.class, duel::onSky);
        NeoForge.EVENT_BUS.addListener(ClearAirEvent.class, duel::onClouds);
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, duel::onInput);
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, duel::onUse);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, duel::onHand);
        Looks looks = new Looks();
        Plays plays = new Plays(
                () -> scenes.playing() || dialogue.camera().filming() || duel.on(),
                new PlayTools(
                        locale::text,
                        anims.speakers,
                        dialogue.camera(),
                        scenes.story,
                        screen,
                        looks::tell,
                        anims,
                        lights,
                        config::belt,
                        config::sky,
                        config::lamps,
                        dialogue,
                        quests::goal,
                        quests::taken,
                        npcs.statues),
                modBus,
                NeoForge.EVENT_BUS);
        kit.shops(plays::shop);
        kit.folks(plays.folks::all);
        plays.journal(new dev.mce.client.play.InventoryDoors.Journal(journalKey, quests::any, quests::open));
        modBus.addListener(
                EntityRenderersEvent.RegisterRenderers.class,
                e -> {
                    e.registerEntityRenderer(MceServices.get().npcs().types().carrier(), RideView.Look::new);
                    e.registerEntityRenderer(MceServices.get().npcs().types().shot(), dev.mce.client.play.ShotLook::new);
                });
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, e -> {
            if (plays.bare()) e.setCanceled(true);
        });
        FightKeys fight = new FightKeys(
                dodgeKey, () -> scenes.playing() || dialogue.camera().filming() || duel.on(), () -> npcs.fighting);
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, fight::onUse);
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, fight::onInput);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, fight::onHand);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, fight::onAngles);
        modBus.addListener(RegisterGuiLayersEvent.class, e -> {
            e.registerBelowAll(ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, "heart"), heart::render);
            e.registerBelowAll(ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, "chase"), chase::render);
            e.registerAboveAll(ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, "quest_hud"), (g, d) -> {
                if (!scenes.playing() && !dialogue.camera().filming() && !duel.on() && !plays.alone())
                    quests.render(g, d);
            });
            e.registerAboveAll(ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, "npc_prompt"), (g, d) -> {
                if (scenes.playing() || dialogue.camera().filming()) return;
                duel.render(g, d);
                if (duel.on()) return;
                plays.render(g, d);
                if (plays.alone()) return;
                npcs.renderPrompt(g, d);
                kit.fight().render(g, d);
                fight.render(g, d);
                kit.beside().render(g);
                chase.renderHint(g);
                kit.renderPrompt(g);
            });
            // scene overlays go under the dialogue so a dialogue inside a scene stays readable
            e.registerAboveAll(ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, "scene_hud"), sceneHud::render);
            e.registerAboveAll(ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, "title"), kit::renderTitle);
            e.registerAboveAll(ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, "title_wall"), plays::renderTitle);
            e.registerAboveAll(
                    ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, "dialogue_hud"), dialogue::renderHud);
        });
        SelfTest[] selfTest = {null};
        boolean[] selfTestChecked = {false};
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            if (!selfTestChecked[0]) {
                selfTestChecked[0] = true;
                selfTest[0] = SelfTest.fromSystemProperty(
                        Minecraft.getInstance().gameDirectory.toPath(),
                        config,
                        () -> scenes.describe() + duel.describe() + plays.describe());
            }
            anims.afterTick();
            if (selfTest[0] != null) selfTest[0].tick();
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> {
            dev.mce.client.sky.StillClock.tick();
            scenes.tick();
            scenes.wind.tick(scenes);
            scenes.sounds.tick();
            scenes.story.tick();
            anims.tick();
            effects.tick();
            dialogue.tick();
            npcs.tick();
            quests.tick();
            kit.tick();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre.class, e -> {
            if (e.getEntity() instanceof net.minecraft.client.player.LocalPlayer p) scenes.decks.carry(p);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> scenes.decks.place());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, scenes.targets::onClick);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Opening.class, e -> WatchScreen.onOpen(e, scenes::onlyShows));
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, scenes::onRenderFrame);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, scenes::onCameraAngles);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, chase::onAngles);
        NeoForge.EVENT_BUS.addListener(SoundLevelEvent.class, scenes.sounds::onLevel);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, scenes::onFov);
        scenes.heavens.listen(modBus);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, scenes::onRenderHand);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, scenes::onRenderLevel);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, effects::onRender);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, kit.marks()::onRender);
        NeoForge.EVENT_BUS.addListener(WorldDrawnEvent.class, scenes::onWorldDrawn);
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, scenes::onRenderPlayer);
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, dialogue.camera()::onFrame);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, dialogue.camera()::onFov);
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, dialogue.head::onInput);
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, dialogue.head::onUse);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, dialogue.camera()::onRenderHand);
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, dialogue.camera()::onRenderPlayer);
        NeoForge.EVENT_BUS.addListener(ScenePreviewEvent.class, scenes::onPreview);
        NeoForge.EVENT_BUS.addListener(EffectEvent.class, effects::onAsked);
        NeoForge.EVENT_BUS.addListener(
                SkinEvent.class, e -> e.answer(dialogue.faces().texture(e.skin())));
        NeoForge.EVENT_BUS.addListener(DressEvent.class, e -> e.answer(dialogue.faces().dress(e.skin())));
        NeoForge.EVENT_BUS.addListener(NpcLookEvent.class, npcs::onAsked);
        NeoForge.EVENT_BUS.addListener(TryLookEvent.class, npcs::onTried);
        NeoForge.EVENT_BUS.addListener(RenderGuiLayerEvent.Pre.class, e -> {
            // a cutscene shows only its own overlays (and dialogue); the vanilla HUD hides
            boolean film = scenes.playing() || dialogue.camera().filming() || duel.on();
            if ((film || plays.alone()) && e.getName().getNamespace().equals("minecraft")) e.setCanceled(true);
            else plays.onLayer(e);
            if (kit.titled() && e.getName().equals(VanillaGuiLayers.CROSSHAIR)) e.setCanceled(true);
            // chat lines would show through the dialogue box
            if (e.getName().equals(VanillaGuiLayers.CHAT) && Minecraft.getInstance().screen instanceof DialogueScreen) {
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(RenderNameTagEvent.class, e -> {
            // a cutscene names speakers in its subtitles; floating names only clutter the shot
            if (scenes.playing()
                    || dialogue.camera().filming()
                    || duel.on()
                    || plays.alone()
                    || e.getEntity() instanceof Mannequin) e.setCanRender(TriState.FALSE);
        });
        Menus menus = new Menus(looks);
        modBus.addListener(
                RegisterClientReloadListenersEvent.class,
                e -> e.registerReloadListener((ResourceManagerReloadListener) r -> {
                    menus.looks.load();
                    menus.load();
                }));
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Opening.class, menus::onOpening);
        NeoForge.EVENT_BUS.addListener(StorySoundEvent.Find.class, menus::onFind);
        NeoForge.EVENT_BUS.addListener(StorySoundEvent.Open.class, menus::onOpen);
        NeoForge.EVENT_BUS.addListener(SelectMusicEvent.class, menus::onMusic);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> menus.tick());
        var window = new dev.mce.client.play.OwnWindow();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> window.tick());
        NeoForge.EVENT_BUS.addListener(MenusEvent.class, e -> e.answer(menus));
        ClientSounds sounds = new ClientSounds();
        ClientMusic music = new ClientMusic(scenes.sounds::music, config::storyMusic);
        NeoForge.EVENT_BUS.addListener(SoundLevelEvent.class, music::onLevel);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, e -> MusicSlider.onInit(e, config));
        dev.mce.client.menu.Trial.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(StorySoundEvent.Find.class, sounds::onFind);
        NeoForge.EVENT_BUS.addListener(StorySoundEvent.Open.class, sounds::onOpen);
        NeoForge.EVENT_BUS.addListener(SelectMusicEvent.class, music::onSelect);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> music.tick());
        OwnMoves moves = new OwnMoves(
                () -> scenes.playing() || dialogue.camera().filming(),
                text -> quests.onNotify(new QuestPayloads.Notify(4, text, Optional.empty())));
        quests.leads(() -> moves.goal().or(chase::next));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> moves.tick());
        NeoForge.EVENT_BUS.addListener(CameraPlacedEvent.class, moves::onPlaced);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ViewportEvent.ComputeFov.class, moves::onFov);
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, moves::onFrame);
        NeoForge.EVENT_BUS.addListener(ComputeFovModifierEvent.class, SteadyFov::on);
        NeoForge.EVENT_BUS.addListener(ComputeFovModifierEvent.class, moves::onSpeed);
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, moves::onInput);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, moves::onRenderHand);
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, moves::onRenderPlayer);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            heart.tick();
            chase.tick();
            fight.tick();
            duel.tick();
            kit.beside().tick(!scenes.playing() && !dialogue.camera().filming());
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ViewportEvent.ComputeFov.class, heart::onFov);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ViewportEvent.ComputeCameraAngles.class, heart::onAngles);
        NeoForge.EVENT_BUS.addListener(SoundLevelEvent.class, heart::onLevel);
        ClientRouter router = new ClientRouter(
                dialogue, scenes, npcs, quests, anims, kit, effects, sounds, music, moves, heart, chase, fight, duel,
                plays);
        // installed at client setup: every @Mod constructor (common one included) has run by then
        modBus.addListener(FMLClientSetupEvent.class, e -> MceServices.get().installClientBridge(router));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            sounds.reset();
            music.reset();
            scenes.reset();
            scenes.wind.reset();
            scenes.heavens.reset();
            scenes.story.reset();
            dialogue.reset();
            npcs.reset();
            anims.reset();
            effects.reset();
            quests.reset();
            kit.reset();
            moves.reset();
            heart.reset();
            chase.reset();
            fight.reset();
            duel.reset();
            plays.reset();
        });
    }

    public ClientConfig config() {
        return config;
    }
}
