package dev.mce.client.play;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.SkyEvent;
import dev.mce.client.SoundLevelEvent;
import dev.mce.client.sky.SkyStage;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.play.Fragments;
import dev.mce.runtime.play.StillBowl;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.lwjgl.glfw.GLFW;

/** Every {@link PlayView} by its name; they hear the game through here (D84). */
public final class Plays {
    private final PowerView power;
    private final KeyHints hints = new KeyHints();
    private final Map<String, PlayView> all = new LinkedHashMap<>();
    private final ScareView scare;
    private final HideView hide;
    private final HandlightView hands;
    private final LensView lens;
    private final OfferView offers;
    private final StatueView statues;
    private final GlassView glass;
    private final CorridorView corridor = new CorridorView();
    private final BooleanSupplier film;
    private final PhotoView camera;
    private final HeroesView night;
    private final BeltView belt;
    public final FolksView folks;
    private final CampView camp;
    private final GrowView grow;
    private final TitleView titles;
    private final ShopView shop;
    private final BoardView clues;
    private final RealmsView realms;
    private final ShadowView shadow;
    private final UnearthView unearth;
    private final SkipView skip;
    private final PanelView panels;
    private final RolesView roles;
    private final InventoryDoors doors;

    /** @param film a scene or a talk has the picture */
    public Plays(BooleanSupplier film, PlayTools tools, IEventBus modBus, IEventBus bus) {
        this.film = film;
        KeyMapping hook = key(modBus, "hook", GLFW.GLFW_KEY_R), board = key(modBus, "board", GLFW.GLFW_KEY_N);
        KeyMapping photo = key(modBus, "photo", GLFW.GLFW_KEY_B), vision = key(modBus, "vision", GLFW.GLFW_KEY_V);
        KeyMapping twin = key(modBus, "twin", GLFW.GLFW_KEY_H);
        KeyMapping heroes = key(modBus, "heroes", GLFW.GLFW_KEY_Z);
        bus.addListener(dev.mce.client.TryPlayEvent.class, this::onTry);
        HungerView hunger = new HungerView();
        all.put("hunger", hunger);
        hands = new HandlightView(tools);
        belt = new BeltView(hunger, hands, tools.belt());
        all.put("belt", belt);
        panels = new PanelView(tools);
        panels.listen(bus);
        all.put("panel", panels);
        all.put("keys", panels.keys());
        belt.away = this::alone;
        belt.less = panels::less;
        bus.addListener(ItemTooltipEvent.class, hunger::onTooltip);
        PurseView purse = new PurseView();
        purse.listen(bus);
        all.put("purse", purse);
        BagView bag = new BagView(belt, purse, key(modBus, "turn", GLFW.GLFW_KEY_R));
        all.put("bag", bag);
        bag.listen(bus);
        doors = bag.doors;
        bus.addListener(RenderTooltipEvent.Color.class, e -> TipLook.color(e, bag.active()));
        all.put("climb", new ClimbView(hints));
        all.put("hook", new HookView(hook, hints));
        all.put("rope", new RopeView());
        all.put("air", new AirView());
        all.put("current", new CurrentView());
        all.put("ride", new RideView());
        ClueBook book = new ClueBook(tools);
        camera = new PhotoView(tools, book, photo, hints);
        all.put("clue", book);
        all.put("board", clues = new BoardView(tools, book, board, hints));
        all.put("realms", realms = new RealmsView(tools));
        all.put("shadow", shadow = new ShadowView(tools));
        all.put("unearth", unearth = new UnearthView(tools));
        all.put("roles", roles = new RolesView(tools, key(modBus, "roles", InputConstants.UNKNOWN.getValue())));
        all.put("inquiry", new InquiryView(tools, book));
        all.put("photo", camera);
        lens = new LensView(tools);
        lens.listen(bus);
        modBus.addListener(RegisterShadersEvent.class, LensPaint::register);
        all.put("lens", lens);
        offers = new OfferView(tools);
        offers.listen(bus);
        all.put("offer", offers);
        all.put("ask", offers.asks());
        FocusView focus = new FocusView(tools, vision, hints, belt);
        all.put("focus", focus);
        all.put("vision", new VisionView(tools, focus));
        all.put("beams", new BeamsView(tools));
        all.put("lock", new RiddleView(LockScreen::of));
        all.put("melody", new RiddleView(MelodyScreen::of));
        all.put("rune", new RiddleView(RuneScreen::of));
        all.put("time", new ClockView(false));
        all.put("loop", new ClockView(true));
        all.put("twin", new TwinView(tools, twin, hints));
        BuildView build = new BuildView();
        all.put("build", build);
        all.put("land_wave", new WaveView());
        all.put("rift", new RiftView(build));
        power = new PowerView(tools);
        power.listen(modBus, bus);
        all.put("power", power);
        ZoneView zones = new ZoneView();
        zones.listen(bus);
        all.put("zone", zones);
        all.put("disaster", new DisasterView(tools));
        night = new HeroesView(tools, heroes, hints);
        all.put("heroes", night);
        bus.addListener(SoundLevelEvent.class, night::onLevel);
        FearView fear = new FearView(tools, belt);
        all.put("fear", fear);
        WoundsView wounds = new WoundsView(tools, fear, belt, key(modBus, "wounds", GLFW.GLFW_KEY_X), hints);
        belt.wounds(wounds::open);
        camp = new CampView(tools, wounds, wounds.key());
        camp.listen(bus);
        all.put("camp", camp);
        all.put("bond", new BondView(tools, camp));
        folks = new FolksView(tools);
        all.put("standing", folks);
        all.put("folk_news", new FolkNewsView(tools));
        FarView far = new FarView(tools, hints);
        all.put("device", far);
        all.put("call", far.calls());
        all.put("map", new ChartView(tools, key(modBus, "map", GLFW.GLFW_KEY_M), hints, modBus));
        titles = new TitleView(tools);
        all.put("title", titles);
        all.put("words", new WordsView(tools));
        grow = new GrowView(tools);
        all.put("growth", grow);
        camp.skills = () -> grow.byFire() ? grow::ask : null;
        MomentView moments = new MomentView(grow);
        all.put("moment", moments);
        all.put(
                "previously",
                new ReelView(
                        "previously",
                        (o, done) -> WallLook.walls(o)
                                ? new MemoryScreen(tools, o, done)
                                : new PrintsScreen(tools, o, done)));
        all.put("comic", new ReelView("comic", (o, done) -> new ComicScreen(tools, o, done)));
        all.put(
                "credits",
                new ReelView(
                        "credits",
                        (o, done) -> WallLook.walls(o)
                                ? new CreditsScreen(tools, o, done)
                                : new CandleScreen(tools, o, done)));
        modBus.addListener(RegisterShadersEvent.class, WallStage::register);
        modBus.addListener(RegisterShadersEvent.class, LightTitle::register);
        modBus.addListener(RegisterShadersEvent.class, ChaseFrame::register);
        modBus.addListener(
                net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent.class,
                e -> e.registerReloadListener(
                        (net.minecraft.server.packs.resources.ResourceManagerReloadListener) x -> {
                            Slab.forget();
                            Machine.forget();
                        }));
        modBus.addListener(RegisterShadersEvent.class, PrintsScreen::register);
        modBus.addListener(RegisterShadersEvent.class, ComicPage::register);
        all.put("wounds", wounds);
        ScatterView scatter = new ScatterView(tools);
        all.put("scatter", scatter);
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerBlockEntityRenderer(Fragments.lying(), c -> scatter.blocks()));
        BowlView bowl = new BowlView(tools);
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerBlockEntityRenderer(StillBowl.still(), c -> bowl));
        AirLights air = new AirLights(tools.lights());
        bus.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, air::onStage);
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerBlockEntityRenderer(dev.mce.runtime.stage.LightBlock.kind(), c -> air));
        GateView gate = new GateView(tools);
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerBlockEntityRenderer(dev.mce.runtime.stage.GateBlock.kind(), c -> gate));
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(PurseView::looks));
        all.put("shop", shop = new ShopView(tools));
        all.put("dream", new DreamView(tools));
        all.put("skip", skip = new SkipView(tools));
        skip.listen(bus);
        all.put("lights", new LightsView());
        all.put("scare", scare = new ScareView(tools));
        all.put("hide", hide = new HideView(tools));
        HideTint.listen(modBus);
        all.put("hunt", new HuntView(hide));
        all.put("defend", new DefendView(tools));
        HappeningView event = new HappeningView(tools);
        grow.event = event::low;
        all.put("happening", event);
        statues = new StatueView(tools);
        modBus.addListener(RegisterShadersEvent.class, GlassView::register);
        glass = new GlassView(tools);
        all.put("glass", glass);
        all.put("corridor", corridor);
        all.put("statue", statues);
        hands.listen(modBus, bus);
        all.put("handlight", hands);
        all.put("guise", new GuiseView(tools.anims()));
        all.put("outdoors", new OutdoorsView(bus, tools.lights(), tools.sky(), tools.lamps()));
        all.put("style", new StyleView(tools.style()));
        all.put("react", new ReactView(tools.anims()));
        all.put("chat", new ChatView(tools));
        all.put("hints", hints);
        bus.addListener(SoundLevelEvent.class, focus::onLevel);
        bus.addListener(SkyEvent.Clouds.class, e -> {
            if (all.values().stream().anyMatch(PlayView::cloudless)) e.hidden = e.other = true;
        });
        bus.addListener(ViewportEvent.RenderFog.class, e -> all.values().forEach(v -> v.fog(e)));
        bus.addListener(ViewportEvent.ComputeFogColor.class, e -> all.values().forEach(v -> v.fogColor(e)));
        bus.addListener(EventPriority.LOW, SkyEvent.Haze.class, e -> {
            if (!SkyStage.packed()) return;
            for (PlayView v : all.values()) if (e.air == null) v.haze(e);
        });
        bus.addListener(InputEvent.MouseScrollingEvent.class, camera::onWheel);
        bus.addListener(ClientTickEvent.Post.class, e -> tick());
        bus.addListener(MovementInputUpdateEvent.class, e -> all.values().forEach(v -> v.input(e)));
        bus.addListener(EventPriority.HIGH, RenderLevelStageEvent.class, e -> {
            if (!SkyStage.now(e) || !SkyStage.packed()) return;
            for (PlayView v : all.values()) if (v.instead()) SkyStage.window(e, v::world);
        });
        bus.addListener(SkyEvent.Paint.class, e -> {
            for (PlayView v : all.values()) if (!v.instead() || !SkyStage.packed()) v.sky(e.view);
        });
        bus.addListener(RenderLevelStageEvent.class, e -> {
            for (PlayView v : all.values()) if (!v.instead() || !SkyStage.packed()) v.world(e);
        });
        bus.addListener(
                InputEvent.InteractionKeyMappingTriggered.class,
                e -> all.values().forEach(v -> v.use(e)));
        bus.addListener(CalculateDetachedCameraDistanceEvent.class, RideView::far);
        bus.addListener(CameraPlacedEvent.class, e -> {
            if (!filmed()) all.values().forEach(v -> v.placed(e));
        });
        bus.addListener(ViewportEvent.ComputeCameraAngles.class, e -> {
            if (!filmed()) all.values().forEach(v -> v.angles(e));
        });
        bus.addListener(ViewportEvent.ComputeFov.class, e -> {
            if (!filmed()) all.values().forEach(v -> v.fov(e));
        });
    }

    private static KeyMapping key(IEventBus modBus, String name, int code) {
        KeyMapping k = new KeyMapping("key.mce." + name, InputConstants.Type.KEYSYM, code, "key.categories.mce");
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> {
            if (dev.mce.core.Ready.here() || !java.util.Set.of("turn", "wounds", "map", "vision").contains(name)) e.register(k);
        });
        return k;
    }

    /** The journal is opened from the inventory, too. */
    public void journal(InventoryDoors.Journal j) {
        doors.journal(j);
    }

    /** The player looks through something: what the game shows in the corners is not in it. */
    public boolean alone() {
        return camera.up()
                || lens.up()
                || offers.open()
                || hide.on()
                || night.busy()
                || camp.busy()
                || shop.busy()
                || clues.busy()
                || realms.busy()
                || shadow.busy()
                || unearth.busy()
                || roles.busy()
                || grow.busy()
                || Minecraft.getInstance().screen instanceof CareScreen;
    }

    /** A shop that a talk has opened stands before the picture of the talk. */
    private boolean filmed() {
        return film.getAsBoolean() && !shop.busy();
    }

    /** @param text the name of the shop in the language of the player */
    public ShopScreen shop(ShopPayloads.Shop p, String text) {
        return shop.open(p, text);
    }

    /** What of the game is drawn otherwise. */
    public void onLayer(RenderGuiLayerEvent.Pre e) {
        belt.onLayer(e);
        panels.onLayer(e);
    }

    /** Large words cover everything else. */
    public void renderTitle(GuiGraphics g, DeltaTracker delta) {
        titles.draw(g, delta.getGameTimeDeltaPartialTick(false));
        skip.draw(g);
    }

    /** Neither the hand of the player is to be seen. */
    public boolean bare() {
        return alone() || scare.on() || power.full();
    }

    /** Something is shown while the author makes it (D269). */
    private void onTry(dev.mce.client.TryPlayEvent e) {
        on(new PlayPayloads.Told(e.part(), e.on(), e.json()));
    }

    public void on(PlayPayloads.Told t) {
        PlayView v = all.get(t.part());
        if (v == null) return;
        hints.about = t.part();
        if (t.on()) v.on(t.json());
        else {
            v.off(t.json());
            hints.drop(t.part());
        }
        hints.about = "";
    }

    private void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) return;
        boolean free = !film.getAsBoolean() && mc.screen == null && !p.isDeadOrDying() && !p.isSpectator();
        all.forEach((part, v) -> {
            hints.about = part; // so its keys go when it does
            v.tick(p, free);
        });
        hints.about = "";
    }

    public void render(GuiGraphics g, DeltaTracker delta) {
        boolean hidden =
                Minecraft.getInstance().options.hideGui && !night.busy() && !shop.busy() && !clues.busy() && !realms.busy() && !shadow.busy() && !unearth.busy() && !roles.busy(); // these are windows: F1 leaves them
        if (hidden || filmed()) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        if (night.busy()) night.render(g, partial);
        else if (shop.busy()) shop.render(g, partial);
        else if (clues.busy()) clues.render(g, partial);
        else if (realms.busy()) realms.render(g, partial);
        else if (shadow.busy()) shadow.render(g, partial);
        else if (unearth.busy()) unearth.render(g, partial);
        else if (roles.busy()) roles.render(g, partial);
        else
            all.values().forEach(v -> {
                if (v != belt || !belt.away.getAsBoolean()) v.render(g, partial);
            });
    }

    /** For self-tests that wait for something. */
    public String describe() {
        return panels.describe()
                + hide.describe()
                + hands.describe()
                + lens.describe()
                + offers.describe()
                + statues.describe()
                + glass.describe()
                + power.describe()
                + corridor.describe()
                + clues.describe();
    }

    public void reset() {
        all.values().forEach(PlayView::reset);
    }
}
