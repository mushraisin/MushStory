package dev.mce.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.MceServices;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.FaceLayer;
import dev.mce.client.anim.Speakers;
import dev.mce.client.effect.ClientEffects;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Enums;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.HeadView;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.timeline.Pose;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * Bodies a scene draws itself (D23, D25): the viewer, whom the scene can move, animate and look
 * through the eyes of, and its actors. Drawn from the timeline and not from synced entities, they
 * move evenly and their hands meet exactly.
 */
final class SceneBodies {
    private final ClientAnims anims;
    private StandIn player;
    private final Map<String, NpcEntity> actors = new HashMap<>();
    private boolean shown;
    private ScenePlayback scene;
    /** All bodies posed for one moment, hands joined. */
    private final Map<String, Touches.Body> posed = new LinkedHashMap<>();

    private final SceneThings things;
    private final SceneClothes clothes = new SceneClothes();
    private final SceneGhosts ghosts = new SceneGhosts();
    private final SceneControls controls;
    private List<SceneControls.Leaning> leans = List.of();
    private double posedAt = Double.NaN, pausedSince = Double.POSITIVE_INFINITY;
    /** The viewer is not in the picture of the editor. */
    private boolean away;
    /** Where the viewer stands when the camera decides it. */
    private Stance underCamera;

    private final UnaryOperator<String> texts;

    SceneBodies(
            ClientAnims anims, UnaryOperator<String> texts, SceneControls controls, StoryLights lights, Lands lands, Targets targets) {
        this.controls = controls;
        this.texts = texts;
        this.anims = anims;
        things = new SceneThings(posed, anims, lights, lands, targets);
    }

    List<Targets.Seen> targets() {
        return things.targets();
    }

    List<Deck> decks() {
        return things.decks();
    }

    // --- who is in the picture ---

    /** Picks up the scene that plays now; null when none does. */
    void follow(ScenePlayback now) {
        Minecraft mc = Minecraft.getInstance();
        boolean live = now != null && now.closing < 0 && mc.player != null;
        if (!live) {
            clear();
            return;
        }
        SceneTimeline t = now.timeline;
        if (!t.hasCamera() && player != null) clear(); // the editor went back to the author's own view
        if (t.hasCamera()) {
            if (player == null || !player.of(mc.player)) {
                clear();
                player = new StandIn(mc.player);
                anims.bind(player, partial -> pose(player, SceneTimeline.PLAYER, partial));
            }
        } else if (t.viewerActs()) {
            anims.bind(mc.player, partial -> pose(mc.player, SceneTimeline.PLAYER, partial)); // plays on, free to move
        }
        if (scene != now) posedAt = Double.NaN;
        scene = now;
        if (!now.paused || now.instance < 0) pausedSince = Double.POSITIVE_INFINITY;
        else if (pausedSince == Double.POSITIVE_INFINITY) pausedSince = anims.now();
        actors(t.definition());
        t.eyes = id -> actors.containsKey(id) ? actors.get(id).getEyeHeight() : SceneTimeline.EYE;
        things.follow(now);
        clothes.show(now, mc.player.getUUID());
        anims.drawn = this::draws;
    }

    /** Whether one of those drawn here is this character: the actor of the server, or the one who lives near. */
    private boolean draws(NpcEntity real) {
        double near = real.sceneActor() ? 8 : 48;
        return actors.values().stream()
                .anyMatch(a -> a != real && a.npcId().equals(real.npcId()) && a.closerThan(real, near));
    }

    /** The server's own body of an actor: dialogues animate that one. */
    private Optional<NpcEntity> real(NpcEntity copy) {
        for (var e : Minecraft.getInstance().level.entitiesForRendering()) {
            if (e instanceof NpcEntity n && n.sceneActor() && n.npcId().equals(copy.npcId())) return Optional.of(n);
        }
        return Optional.empty();
    }

    void clear() {
        things.clear();
        clothes.show(null, null);
        ghosts.forget();
        posed.clear();
        posedAt = Double.NaN;
        underCamera = null;
        pausedSince = Double.POSITIVE_INFINITY;
        anims.headless = null;
        anims.drawn = n -> false;
        Minecraft mc = Minecraft.getInstance();
        if (player != null) anims.unbind(player);
        if ((shown || away) && mc.player != null) mc.player.setInvisible(hidden());
        away = false;
        if (mc.player != null) anims.unbind(mc.player);
        actors.values().forEach(anims::unbind);
        actors.clear();
        player = null;
        shown = false;
        scene = null;
    }

    private void actors(SceneDef def) {
        actors.entrySet().removeIf(e -> {
            boolean gone = def.actors().stream()
                    .noneMatch(a -> a.id().equals(e.getKey())
                            && e.getValue().npcId().filter(a.npc()::equals).isPresent());
            if (gone) anims.unbind(e.getValue());
            return gone;
        });
        for (SceneDef.ActorBinding a : def.actors()) {
            actors.computeIfAbsent(a.id(), id -> {
                NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), Minecraft.getInstance().level);
                npc.setNpcId(a.npc());
                anims.bind(npc, partial -> pose(npc, id, partial));
                anims.bindMoves(npc, p -> scene == null ? null : SceneMoves.of(scene, id, p));
                return npc;
            });
        }
    }

    private BodyPose pose(LivingEntity who, String id, double partial) {
        if (scene == null) return new BodyPose();
        double time = scene.time((float) partial);
        if (time != posedAt) poseAll(time, (float) partial);
        Touches.Body b = posed.get(id);
        return b == null ? body(who, id, time) : b.pose();
    }

    /** What a body does by itself; it breathes on while the clock waits for an answer. */
    private BodyPose body(LivingEntity who, String id, double time) {
        double alive = scene.instance < 0 ? time : scene.age + partial();
        BodyPose out = anims.scene(who, scene.timeline, id, time, alive);
        for (SceneControls.Leaning l : leans) {
            if (l.lean().who().equals(id)) anims.lean(out, l.lean(), l.weight(), alive);
        }
        return out;
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    private void poseAll(double time, float partial) {
        posed.clear();
        posedAt = time;
        LivingEntity viewer = player != null ? player : Minecraft.getInstance().player;
        poseOne(SceneTimeline.PLAYER, viewer, time, partial);
        actors.forEach((id, npc) -> poseOne(id, npc, time, partial));
        Touches.apply(scene.timeline.touches(time), posed, id -> things.middle(id, time));
        for (SceneControls.Leaning l : leans) Touches.lean(l.lean(), l.weight(), posed, id -> things.middle(id, time));
        scene.watch.accept(posed);
    }

    private void poseOne(String id, LivingEntity who, double time, float partial) {
        Optional<Stance> at =
                id.equals(SceneTimeline.PLAYER) && underCamera != null ? Optional.of(underCamera) : stance(id, time);
        if (at.isEmpty()) return;
        Stance s = at.get();
        BodyPose pose = body(who, id, time);
        if (scene.instance < 0) pose.places(FaceLayer.places(who)); // somebody edits it
        if (pausedSince < Double.POSITIVE_INFINITY) {
            var real = who instanceof NpcEntity npc ? real(npc) : Optional.ofNullable(Minecraft.getInstance().player);
            real.ifPresent(r -> anims.live(pose, r, partial, pausedSince));
        }
        if (who instanceof NpcEntity npc) {
            scene.timeline
                    .subtitle(time)
                    .filter(k -> k.speaker().equals(npc.npcId()))
                    .ifPresent(k -> Speakers.subtitle(pose, k, texts.apply(k.text()), time));
            anims.speakers.apply(pose, npc, anims.now() + partial);
        }
        posed.put(id, new Touches.Body(s.feet(), s.yaw(), s.headPitch(), s.headYaw() - s.yaw(), pose));
    }

    /** Only whoever has a part in it is seen; in a location nobody else has any business (D214). */
    private boolean nobody() {
        var others = scene.timeline.definition().others();
        boolean set = Minecraft.getInstance().level.dimension().location().toString().startsWith("mce:stage");
        return others == Enums.Others.NOBODY || set && others == Enums.Others.GHOST;
    }

    private static boolean hidden() {
        var p = Minecraft.getInstance().player;
        return p.hasEffect(MobEffects.INVISIBILITY) || p.isSpectator();
    }

    /** The real body is not in the picture while its stand-in is. */
    boolean replacesPlayer() { return shown; }

    // --- per tick ---

    /** Moves the legs by how far each body went, and plays the events of their animations. */
    void tick(int before, int now) {
        if (scene == null) return;
        if (player != null && shown) {
            // who plays along needs the own sword
            SceneHands.hold(scene.timeline, player, now, scene.live || scene.control >= 0 || scene.timeline.definition().players().ownHands());
            player.dress();
            step(player, SceneTimeline.PLAYER, before, now);
        }
        actors.forEach((id, npc) -> {
            step(npc, id, before, now);
            SceneHands.hold(scene.timeline, npc, id, now);
        });
        if (now == before) return;
        events(SceneTimeline.PLAYER, before, now);
        actors.keySet().forEach(id -> events(id, before, now));
    }

    private void step(LivingEntity who, String id, int before, int now) {
        who.tickCount = scene.age;
        double moved = 0;
        Optional<Pose> a = scene.timeline.actor(id, before), b = scene.timeline.actor(id, now);
        if (a.isPresent() && b.isPresent()) {
            V3 p = a.get().pos(), q = b.get().pos();
            moved = Math.hypot(q.x() - p.x(), q.z() - p.z());
        }
        who.walkAnimation.update((float) Math.min(moved * 4, 1), 0.4f);
    }

    private void events(String id, int before, int now) {
        Vec3 at = stance(id, now).map(s -> world(s.feet())).orElse(null);
        if (at != null) anims.sceneEvents(scene.timeline.animations(id, now), before, now, at);
    }

    // --- where they are ---

    private Vec3 world(V3 local) {
        V3 w = scene.frame.toWorld(local);
        return new Vec3(w.x(), w.y(), w.z());
    }

    private Optional<Stance> stance(String id, double time) {
        SceneTimeline t = scene.timeline;
        Optional<Pose> track = t.actor(id, time);
        if (track.isPresent()) {
            Pose p = track.get();
            float[] head = t.head(id, p, time, t.resolver(x -> realEye()));
            return Optional.of(Stance.turned(p.pos(), p.yaw(), head));
        }
        if (id.equals(SceneTimeline.PLAYER)) {
            var real = Minecraft.getInstance().player;
            V3 feet = scene.frame.toLocal(new V3(real.getX(), real.getY(), real.getZ()));
            float yaw = real.getYRot() - scene.frame.yaw();
            return Optional.of(new Stance(feet, yaw, real.getXRot(), yaw));
        }
        return t.definition().actors().stream()
                .filter(a -> a.id().equals(id))
                .flatMap(a -> a.spawn().stream())
                .findFirst()
                .map(at -> new Stance(at, 180, 0, 180));
    }

    private Optional<V3> realEye() {
        var p = Minecraft.getInstance().player;
        return p == null ? Optional.empty() : Optional.of(scene.frame.toLocal(new V3(p.getX(), p.getEyeY(), p.getZ())));
    }

    // --- through the eyes ---

    /** What the viewer's stand-in or an actor sees at {@code time}. */
    Pose eyes(String who, double time) {
        LivingEntity self = who.equals(SceneTimeline.PLAYER) ? player : actors.get(who);
        Optional<Stance> stands = stance(who, time);
        if (self == null || stands.isEmpty())
            return new Pose(new V3(0, SceneTimeline.EYE, 0), 0, 0, 0, 70, Enums.Perspective.FIRST);
        Stance s = stands.get();
        HeadView v = HeadView.of(body(self, who, time), s.headPitch(), s.headYaw() - s.yaw());
        V3 at = Stance.along(s.feet(), s.yaw(), v.forward(), v.up(), v.right());
        return new Pose(at, v.pitch(), s.yaw() + v.yaw(), v.roll(), 70, Enums.Perspective.FIRST);
    }

    /**
     * Places all bodies for this frame and returns the camera. In a first-person shot with its own
     * position the body hangs under the camera and its animation moves the camera along.
     */
    Pose place(Pose camera, Optional<String> throughEyes, double time) {
        if (scene == null) return camera;
        posedAt = Double.NaN;
        leans = controls.leans(scene, partial());
        things.lean(leans);
        underCamera = null;
        anims.headless = throughEyes.map(actors::get).orElse(null);
        actors.forEach((id, npc) -> stance(id, time).ifPresent(s -> put(npc, s)));
        if (player == null && nobody()) { // no shadow either
            Minecraft.getInstance().player.setInvisible(true);
            away = true;
        }
        if (player == null || scene.live) return camera; // there everybody is themselves
        boolean others =
                throughEyes.filter(w -> !w.equals(SceneTimeline.PLAYER)).isPresent();
        boolean first = camera.perspective() == Enums.Perspective.FIRST && !others;
        player.firstPerson = first;
        shown = first
                || others
                || scene.timeline.actor(SceneTimeline.PLAYER, 0).isPresent()
                || scene.timeline.viewerActs();
        // the game still draws the shadow of the real body, but not under an invisible one
        Minecraft.getInstance().player.setInvisible(shown || hidden() || nobody());
        if (!shown) return camera;
        if (!first || throughEyes.isPresent()) {
            put(player, stance(SceneTimeline.PLAYER, time).orElseThrow());
            return camera;
        }
        HeadView still = HeadView.of(new BodyPose(), camera.pitch(), 0);
        BodyPose body = body(player, SceneTimeline.PLAYER, time);
        HeadView now = HeadView.of(body, camera.pitch(), 0);
        V3 feet = Stance.along(camera.pos(), camera.yaw(), -still.forward(), -still.up(), -still.right());
        underCamera = new Stance(feet, camera.yaw(), camera.pitch(), camera.yaw());
        put(player, underCamera);
        return new Pose(
                Stance.along(feet, camera.yaw(), now.forward(), now.up(), now.right()),
                now.pitch(),
                camera.yaw() + now.yaw(),
                camera.roll() + now.roll(),
                camera.fov(),
                camera.perspective());
    }

    private void put(LivingEntity who, Stance s) {
        Vec3 at = world(s.feet());
        float body = scene.frame.toWorldYaw(s.yaw()), head = scene.frame.toWorldYaw(s.headYaw());
        who.setPos(at.x, at.y, at.z);
        who.setYRot(head);
        who.setXRot(s.headPitch());
        who.setOldPosAndRot();
        who.yBodyRot = who.yBodyRotO = body;
        who.yHeadRot = who.yHeadRotO = head;
    }

    // --- drawing ---

    void render(RenderLevelStageEvent e) {
        ghosts.render(e);
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || scene == null) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = scene.paused ? 1 : e.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 eye = e.getCamera().getPosition();
        if (shown && player != null) draw(mc, player, eye, partial, e.getPoseStack(), buffers);
        for (NpcEntity npc : actors.values()) {
            draw(mc, npc, eye, partial, e.getPoseStack(), buffers);
        }
        double time = scene.time(partial);
        if (time != posedAt) poseAll(time, partial);
        things.render(time, partial, eye, e.getPoseStack(), buffers);
        buffers.endBatch();
    }

    void effects(ClientEffects.Sink sink, float partial) {
        if (scene == null) return;
        double time = scene.time(partial);
        for (double t : things.gaps(time)) {
            poseAll(t, partial);
            things.learn(t);
        }
        if (time != posedAt) poseAll(time, partial);
        things.effects(sink, time);
    }

    private static void draw(
            Minecraft mc, LivingEntity who, Vec3 eye, float partial, PoseStack pose, MultiBufferSource buffers) {
        var d = mc.getEntityRenderDispatcher();
        int light = d.getPackedLightCoords(who, partial);
        Vec3 at = who.position().subtract(eye);
        d.render(who, at.x, at.y, at.z, who.getYRot(), partial, pose, buffers, light);
    }

    void onRenderPlayer(RenderPlayerEvent.Pre e) {
        if (scene != null && (player != null || nobody())) ghosts.player(e, nobody() ? Enums.Others.NOBODY : scene.timeline.definition().others());
        if (e.getEntity() != player || !player.firstPerson) return;
        e.getRenderer().getModel().head.visible = false;
        e.getRenderer().getModel().hat.visible = false;
    }
}
