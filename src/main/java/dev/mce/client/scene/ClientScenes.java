package dev.mce.client.scene;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.WorldDrawnEvent;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.effect.ClientEffects;
import dev.mce.client.light.StoryLights;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.VoteSign;
import dev.mce.data.model.Enums;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.net.VotePayload;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Pose;
import dev.mce.runtime.timeline.SceneExtras;
import dev.mce.runtime.timeline.ScenePlaces;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Plays scenes on the client (ARCHITECTURE §5, D11): the camera entity, the input lock, two-press
 * skip and scene sounds. Overlays live in {@link SceneHud}.
 */
public final class ClientScenes {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Scene");
    /** What only stands in the world has a number from here on. */
    private static final int STAND = 1_000_000;

    static final int SLIDE = 10;

    final SkipKey skip;
    private final SceneBodies bodies;
    private final AlwaysPlaying always;
    private final MoversPlaying movers;
    public final SceneSounds sounds = new SceneSounds();
    /** Pieces of the world that are in the air, and who stands on them. */
    public final Lands lands = new Lands();

    public final Decks decks = new Decks();
    public final Targets targets = new Targets();
    public final SceneWind wind = new SceneWind();
    private final SceneControls controls;
    private final ScenePicture picture = new ScenePicture();
    public final StoryPicture story = new StoryPicture();
    public final SceneHeavens heavens;
    private final java.util.function.BooleanSupplier effects;
    private static final Pose NO_CAMERA = new Pose(new V3(0, 0, 0), 0, 0, 0, 70, Enums.Perspective.THIRD);

    private final StoryLocale locale;
    private ScenePlayback current;
    private Marker camera;
    private CameraType savedCameraType;
    private float lockedYaw, lockedPitch;
    private Pose lastPose;
    private final Shake shake = new Shake();

    /** A short shake outside scenes (D12). */
    public void localShake(float power, int ticks) {
        shake.start(power, ticks);
    }

    /** Nothing is asked of the player now: somebody who is dead may just watch. */
    public boolean onlyShows() {
        return playing() && current.instance >= 0 && current.control < 0 && savedCameraType != null;
    }

    /** @param effects whether this player wants filters and blur */
    public ClientScenes(
            KeyMapping skipKey,
            ClientAnims anims,
            java.util.function.BooleanSupplier effects,
            StoryLocale locale,
            Projection screen,
            StoryLights lights) {
        controls = new SceneControls(
                locale,
                screen,
                (s, t) -> s.timeline
                        .resolver(u -> playerEye(Minecraft.getInstance()))
                        .resolve(t, s.time(0)));
        this.effects = effects;
        this.locale = locale;
        this.skip = new SkipKey(skipKey);
        this.bodies = new SceneBodies(anims, locale::text, controls, lights, lands, targets);
        always = new AlwaysPlaying(anims, lights);
        movers = new MoversPlaying(anims, lights, lands);
        new MoverLook(net.neoforged.neoforge.common.NeoForge.EVENT_BUS, anims, lights);
        heavens = new SceneHeavens(this, always);
    }

    Optional<ScenePlayback> current() {
        return Optional.ofNullable(current);
    }

    SceneControls controls() {
        return controls;
    }

    /** What is playing, for the self-test report. */
    public String describe() {
        return (current == null ? "no scene" : current.describe()) + movers.describe() + decks.describe();
    }

    private String now() {
        return !showing() ? "" : current.instance == PREVIEW ? tried : current.sceneId;
    }

    /** A scene has the player: their eyes, their keys. */
    public boolean playing() {
        return showing() && !current.live;
    }

    /** Also one that happens around the player (D200). */
    boolean showing() {
        return current != null && current.closing < 0;
    }

    public void onStart(ScenePayloads.Start p) {
        SceneTimeline timeline;
        try {
            var o = JsonParser.parseString(ScenePayloads.gunzip(p.sceneJson())).getAsJsonObject();
            var def = SceneDef.CODEC.parse(JsonOps.INSTANCE, o.get("scene")).getOrThrow();
            Map<String, List<Double>> curves = Codec.unboundedMap(Codec.STRING, Codec.DOUBLE.listOf())
                    .parse(JsonOps.INSTANCE, o.get("curves"))
                    .getOrThrow();
            timeline = new SceneTimeline(def, curves, ScenePlaces.read(o.get("places")));
        } catch (RuntimeException e) {
            LOGGER.error("Scene {} could not be decoded; skipping it", p.sceneId(), e);
            PacketDistributor.sendToServer(new ScenePayloads.Skip(p.instance()));
            return;
        }
        Map<String, ScenePayloads.Speaker> speakers = new LinkedHashMap<>();
        p.speakers().forEach(s -> speakers.put(s.id(), s));
        ScenePlayback next = new ScenePlayback(
                p.instance(),
                p.sceneId(),
                timeline,
                new AnchorFrame(p.x(), p.y(), p.z(), p.yaw()),
                p.seed(),
                p.skippable(),
                speakers,
                p.tick());
        if (MoversPlaying.is(p.sceneId())) {
            movers.start(next);
            return;
        }
        if (!p.lockInput() && p.instance() >= STAND) {
            always.start(next);
            return;
        }
        next.live = !p.lockInput();
        if (next.live && playing()) return; // the server sends it again after their own scene
        boolean wasPlaying = current != null, wound = wasPlaying && current.instance == p.instance();
        if (wound) next.held = current.held;
        current = next;
        // a scene chained with "next" keeps the bars in place instead of sliding them again
        if (wasPlaying) current.age = SLIDE;
        skip.rest();
        enterCamera();
        if (!wound) wind.begins(current.sceneId);
        if (!wound || !sounds.anew()) sounds.enter(timeline, p.tick(), current.frame);
    }

    public void onClock(ScenePayloads.Clock p) {
        movers.sync(p);
        if (current == null || current.instance != p.instance()) return;
        current.sync(p);
        if (sounds.hold(p.held())) sounds.enter(current.timeline, current.tick, current.frame);
    }

    public void onVote(VotePayload p) {
        if (current != null && current.instance == p.token()) current.vote = VoteSign.next(current.vote, p);
    }

    public void onStop(ScenePayloads.Stop p) {
        if (movers.stop(p.instance())) return;
        lands.over(p.instance());
        if (always.stop(p.instance()) || current == null || current.instance != p.instance()) return;
        current.closing = 0;
        sounds.hold(false);
        sounds.release();
        wind.over();
        exitCamera();
    }

    public void reset() {
        lands.clear();
        decks.clear();
        always.clear();
        movers.clear();
        leave();
    }

    /** What is played or tried is over; what stands in the world stays, the server sends it only once. */
    private void leave() {
        sounds.release();
        exitCamera();
        bodies.clear();
        picture.close();
        locale.drop(words);
        current = null;
    }

    // --- editor preview (D21) ---

    private static final int PREVIEW = -1; // the server counts scenes from 0
    private String tried = "";
    /** The words that came with the picture; they go with it, and no others. */
    private Map<String, String> words = Map.of();

    /** Shows a draft from the editor; a real scene always wins. */
    public void onPreview(ScenePreviewEvent e) {
        boolean previewing = current != null && current.instance == PREVIEW;
        if (e.shot().isEmpty() && previewing) leave();
        if (e.shot().isEmpty() || playing() && !previewing) return;
        ScenePreviewEvent.Shot s = e.shot().get();
        tried = s.id();
        SceneTimeline timeline;
        try {
            timeline = new SceneTimeline(s.scene(), Map.of(), s.places());
        } catch (RuntimeException broken) {
            return; // keep the last good picture while the author is typing
        }
        boolean starts = s.running() && (!previewing || current.paused);
        if (!s.running()) sounds.cut();
        current = new ScenePlayback(PREVIEW, "preview", timeline, s.frame(), 0, false, Map.of(), s.tick());
        words = s.texts();
        locale.draft(words);
        current.shows(s);
        current.age = SLIDE;
        current.paused = !s.running();
        if (starts) sounds.enter(timeline, s.tick(), current.frame); // ticking only plays what comes after it
        if (current.films()) enterCamera();
        else exitCamera();
    }

    // --- per tick ---

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isPaused()) shake.tick();
        if (current != null && (mc.level == null || mc.player == null)) reset();
        always.tick(now());
        movers.tick();
        if (current == null || current.closing >= 0) {
            decks.set(movers.with(List.of()));
            targets.clear();
        }
        if (current == null) return;
        if (current.closing >= 0) {
            if (++current.closing > SLIDE) current = null;
            return;
        }
        if (mc.isPaused()) return;
        current.age++;
        int prev = current.tick;
        if (!current.paused)
            for (SceneTimeline.Fired f : current.advance())
                if (f.key() instanceof TrackKey.Audio a) sounds.play(a, current.frame);
        bodies.tick(prev, current.tick);
        decks.set(movers.with(bodies.decks()));
        targets.tick(current.instance, bodies.targets());
        skip.tick();
        if (!current.live) lockInput(mc);
    }

    private void lockInput(Minecraft mc) {
        controls.tick(current);
        if (current.paused && !current.held || savedCameraType == null && current.instance == PREVIEW)
            return; // a dialogue inside the scene owns the keys
        HeldKeys.quiet(mc.options);
        // the camera entity is not the player, so it does not walk;
        // mouse turning still rotates the player, so hold the rotation it had at the start
        if (savedCameraType != null) {
            mc.player.setYRot(lockedYaw);
            mc.player.setXRot(lockedPitch);
        }
        skip.pressed(current);
    }

    // --- camera ---

    private void enterCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !current.films()) return;
        if (camera == null || camera.level() != mc.level) camera = new Marker(EntityType.MARKER, mc.level);
        if (savedCameraType == null) {
            savedCameraType = mc.options.getCameraType();
            lockedYaw = mc.player.getYRot();
            lockedPitch = mc.player.getXRot();
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        bodies.follow(current);
        placeCamera(0f);
        mc.setCameraEntity(camera);
    }

    private void exitCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (savedCameraType != null) {
            mc.options.setCameraType(savedCameraType);
            savedCameraType = null;
        }
        if (mc.player != null && mc.getCameraEntity() != mc.player) mc.setCameraEntity(mc.player);
        lastPose = null;
    }

    /** Before each frame: move the camera entity to the evaluated pose (no vanilla interpolation). */
    public void onRenderFrame(RenderFrameEvent.Pre e) {
        bodies.follow(current);
        // a player who comes back to life takes the camera
        Minecraft mc = Minecraft.getInstance();
        if (playing() && savedCameraType != null && mc.getCameraEntity() != camera) enterCamera();
        if (!mc.isPaused()) decks.look(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (showing()) placeCamera(e.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    private void placeCamera(float partial) {
        Minecraft mc = Minecraft.getInstance();
        double time = current.time(partial);
        if (savedCameraType != null && mc.player != null) {
            // the mouse turns the player; the scene takes that turn and gives the player theirs back
            controls.turn(
                    current.timeline.extras().look(time),
                    mc.player.getYRot() - lockedYaw,
                    mc.player.getXRot() - lockedPitch);
            mc.player.setYRot(lockedYaw);
            mc.player.setXRot(lockedPitch);
        }
        SceneTimeline line = current.timeline;
        Optional<Pose> aside = Optional.ofNullable(current.from).map(java.util.function.Supplier::get);
        Optional<Pose> pose = aside.or(() -> line.camera(time, line.resolver(t -> playerEye(mc)), bodies::eyes));
        if (pose.isEmpty() || camera == null) {
            bodies.place(NO_CAMERA, Optional.empty(), time);
            return;
        }
        lastPose = bodies.place(pose.get(), aside.isPresent() ? Optional.empty() : line.throughEyes(time), time);
        V3 w = current.frame.toWorld(lastPose.pos());
        camera.setPos(w.x(), w.y(), w.z());
        camera.setYRot(current.frame.toWorldYaw(lastPose.yaw()));
        camera.setXRot(lastPose.pitch());
        camera.setOldPosAndRot();
    }

    private Optional<V3> playerEye(Minecraft mc) {
        if (mc.player == null) return Optional.empty();
        var eye = mc.player.getEyePosition();
        return Optional.of(current.frame.toLocal(new V3(eye.x, eye.y, eye.z)));
    }

    public void onCameraAngles(ViewportEvent.ComputeCameraAngles e) {
        if (!playing()) shake.apply(e);
        if (!showing() || current.from != null) return;
        float roll = lastPose != null ? lastPose.roll() : 0;
        float[] shake = current.timeline.shake(current.time((float) e.getPartialTick()), current.seed);
        double look = current.timeline
                .extras()
                .look(current.time((float) e.getPartialTick()))
                .map(SceneExtras.Looking::weight)
                .orElse(0.0);
        e.setPitch(e.getPitch() + shake[0] + controls.pitch(look));
        e.setYaw(e.getYaw() + shake[1] + controls.yaw(look));
        e.setRoll(e.getRoll() + roll + shake[2]);
    }

    public void onFov(ViewportEvent.ComputeFov e) {
        if (playing() && lastPose != null && camera != null) e.setFOV(lastPose.fov());
    }

    /** A shot taken from the eyes of the player must not show the inside of their head. */
    public void onRenderPlayer(RenderPlayerEvent.Pre e) {
        bodies.onRenderPlayer(e);
        Minecraft mc = Minecraft.getInstance();
        if (!playing() || camera == null || lastPose == null || e.getEntity() != mc.player) return;
        if (bodies.replacesPlayer() || camera.position().distanceToSqr(mc.player.getEyePosition()) < 0.7 * 0.7) e.setCanceled(true);
    }

    /** Bodies only the scene draws. */
    public void onRenderLevel(RenderLevelStageEvent e) {
        bodies.render(e);
        always.render(e, now());
        movers.render(e);
        boolean filters = showing() && current.from == null && effects.getAsBoolean();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !filters) return;
        picture.scene(
                current,
                lastPose,
                story,
                t -> playerEye(Minecraft.getInstance()),
                e.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    /** The effects of the scene now, each where it is. */
    public void effects(ClientEffects.Sink sink, float partial) {
        if (showing()) bodies.effects(sink, partial);
        always.effects(sink, partial, now());
    }

    /** Outside of scenes the hand has the look of the story too. */
    public void onWorldDrawn(WorldDrawnEvent e) {
        if (!showing() && effects.getAsBoolean()) picture.draw(story.layers(e.partial()), Optional.empty(), 4);
    }

    public void onRenderHand(RenderHandEvent e) {
        if (playing() && camera != null) e.setCanceled(true);
    }
}
