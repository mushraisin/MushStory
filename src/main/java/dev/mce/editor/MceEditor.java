package dev.mce.editor;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mce.MceMod;
import dev.mce.client.EditorReplyEvent;
import dev.mce.client.SceneNowEvent;
import dev.mce.client.menu.MenuScreen;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Story editor entry point (M7b, D16): the K key opens the story browser for operators. All
 * edits go to the server, which checks permission, validates and writes the world workspace.
 */
@Mod(value = MceMod.MOD_ID, dist = Dist.CLIENT)
public final class MceEditor {
    private final EditorSession session = new EditorSession();
    private final KeyMapping key =
            new KeyMapping("key.mce.editor", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.mce");

    /** What the story tells over the picture. */
    private static final java.util.Set<String> STORY = java.util.Set.of("quest_hud", "npc_prompt", "title", "title_wall");

    public MceEditor(IEventBus modBus) {
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> e.register(key));
        session.trial = new Trial(session, key);
        session.spot = new SpotPick(key);
        modBus.addListener(
                net.neoforged.neoforge.client.event.RegisterGuiLayersEvent.class,
                e -> e.registerAboveAll(
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mce", "recorder"), (g, d) -> {
                            session.recorder.render(g, d);
                            session.way.render(g, d);
                            session.box.render(g, d);
                            session.point.render(g, d);
                            session.who.render(g, d);
                            session.spot.render(g, d);
                            session.trial.render(g);
                        }));
        // while a place is shown in the world only the words of the editor stand at the top
        Arrange.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre.class, e -> {
            boolean shows = session.way.running()
                    || session.point.running()
                    || session.who.running()
                    || session.box.running()
                    || session.spot.running()
                    || session.recorder.running();
            if (shows && e.getName().getNamespace().equals("mce") && STORY.contains(e.getName().getPath()))
                e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, session.screen::onRenderLevel);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, e -> {
            if (session.studio != null) session.studio.world(e);
        });
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, session.box::world);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class,
                session.box::onClick);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, session.point::world);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, session.who::world);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, session.who::onClick);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, session.spot::world);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class,
                session.point::onClick);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class,
                session.spot::onClick);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent.class, session.point::onWheel);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent.class, session.box::onWheel);
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.ClientTickEvent.Pre.class, e -> session.box.before());
        NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent.class, session.spot::onWheel);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Opening.class, this::onPause);
        Guard.listen();
        NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, session.erase::onKey);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, session.erase::onClick);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, session.erase::render);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, session.leave::onKey);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, session.leave::onClick);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, session.leave::render);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, session.side::onClick);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseScrolled.Pre.class, session.side::onWheel);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, session.side::render);
        NeoForge.EVENT_BUS.addListener(dev.mce.client.SideEvent.class, session.side::onAsk);
        Help help = new Help(session);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, help::onKey);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, help::onClick);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, help::render);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, session.lessons::onClick);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, session.lessons::render);
        // the main menu is changed where it stands: Ctrl+E on it
        NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, e -> {
            boolean menu = e.getScreen() instanceof TitleScreen || e.getScreen() instanceof MenuScreen;
            if (!menu || e.getKeyCode() != GLFW.GLFW_KEY_E || (e.getModifiers() & GLFW.GLFW_MOD_CONTROL) == 0) return;
            e.setCanceled(true);
            Minecraft.getInstance().setScreen(new MenuEditor(null));
        });
        NeoForge.EVENT_BUS.addListener(EditorReplyEvent.class, e -> session.onReply(e.reply()));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            session.tick();
            session.recorder.tick();
            session.way.tick();
            session.box.tick();
            session.point.tick();
            session.who.tick();
            session.spot.tick();
            session.lessons.tick(mc.screen);
            if (mc.level == null) session.trial.forget();
            while (key.consumeClick()) {
                if (ended()) continue;
                if (mc.screen == null && mc.player != null) open(mc);
            }
        });
    }

    /** Ends what the author does in the world and brings them back to the editor. */
    private boolean ended() {
        if (session.trial.running()) session.trial.end();
        else if (session.way.running()) session.way.stop();
        else if (session.point.running()) session.point.stop();
        else if (session.who.running()) session.who.stop();
        else if (session.spot.running()) session.spot.stop();
        else if (session.box.running()) session.box.stop();
        else if (session.recorder.running()) session.recorder.stop();
        else return false;
        return true;
    }

    /** Escape goes back to the editor too, not to the menu of the game. */
    private void onPause(ScreenEvent.Opening e) {
        boolean asked = e.getNewScreen() instanceof PauseScreen && Minecraft.getInstance().isWindowActive();
        if (asked && !session.trial.running() && ended()) e.setCanceled(true);
    }

    private void open(Minecraft mc) {
        if (!mc.player.hasPermissions(2)) {
            mc.player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("mce.editor.no_permission"), true);
            return;
        }
        SceneNowEvent now = NeoForge.EVENT_BUS.post(new SceneNowEvent());
        if (now.scene() != null) {
            PacketDistributor.sendToServer(new ScenePayloads.Wind(ScenePayloads.How.EDIT));
            session.now = now;
            session.story = now.scene().substring(0, now.scene().indexOf(':'));
            HomeScreen.open(session);
            session.request("open", "scene", now.scene());
            return;
        }
        if (session.tried) session.request("untry", "", "");
        session.tried = false;
        var resume = session.resumeLevel == mc.level ? session.resume : null;
        session.resume = null;
        session.resumeLevel = null;
        if (resume != null) {
            mc.setScreen(resume);
            return;
        }
        // looking at a story character: go straight to it
        String npc = mc.crosshairPickEntity instanceof NpcEntity e
                ? e.npcId().map(Object::toString).orElse(null)
                : null;
        if (npc == null && session.story != null) mc.setScreen(new StoryScreen(null, session, mc.options.languageCode));
        else if (npc == null) HomeScreen.open(session);
        else mc.setScreen(new BrowserScreen(session, npc));
    }
}
