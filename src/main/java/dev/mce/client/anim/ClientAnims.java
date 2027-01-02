package dev.mce.client.anim;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Lean;
import dev.mce.data.model.Manner;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.anim.AnimVariants;
import dev.mce.runtime.anim.AnimationService;
import dev.mce.runtime.anim.Bearing;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.anim.PlayList;
import dev.mce.runtime.net.AnimPayloads;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.StoryAnim;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Body animations on this client (D23): definitions from the server, who plays what, and the
 * bones for a body this frame. Stand-ins of a scene bring their own pose with {@link #bind}.
 */
public final class ClientAnims {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Anim");

    private static final class Body {
        final PlayList plays = new PlayList();
        int serial = Integer.MIN_VALUE;
        double seen; // how far the events of the last animation have fired
    }

    public final AnimMarks marks;
    /** How a character stands and goes when nothing else happens. */
    private Function<NpcEntity, Manner> manner = n -> Manner.USUAL;

    private Map<ResourceLocation, AnimDef> defs = Map.of();
    private final Map<Integer, Body> bodies = new HashMap<>();
    private final Map<LivingEntity, DoubleFunction<BodyPose>> bound = new IdentityHashMap<>();
    private final ClientPairs pairs = new ClientPairs();
    public final Speakers speakers = new Speakers(); // outside of scenes
    /** Own clock: the game time of the client jumps when the server corrects it. */
    private long ticks;

    private static final ResourceLocation BREATHE = ResourceLocation.parse("mce:breathe");
    static final ResourceLocation WALK = ResourceLocation.parse("mce:walk");
    static final ResourceLocation BRISK = ResourceLocation.parse("mce:walk_brisk");
    static final ResourceLocation RUN = ResourceLocation.parse("mce:run");

    private record Variant(ResourceLocation anim, AnimDef.Part part, boolean mirror, Optional<Integer> blend) {}

    private final Map<Variant, AnimDef> variants = new HashMap<>();
    private final Steps steps = new Steps(this::def);
    private final Map<Integer, Steps.Legs> legs = new HashMap<>();
    private final Map<Integer, Living> living = new HashMap<>();
    private final Usual usual = new Usual(this::def, (id, part) -> variant(id, part, false, Optional.empty()));
    /** The body whose eyes the camera looks through: its head is not drawn. */
    public LivingEntity headless;
    /** Scene actors the scene draws itself, so the real ones stay hidden (D25). */
    public Predicate<NpcEntity> drawn = n -> false;

    public ClientAnims(BiConsumer<Float, Integer> shake) {
        marks = new AnimMarks(shake);
    }

    public void mannerFrom(Function<NpcEntity, Manner> manner) {
        this.manner = manner;
    }

    // --- what is known ---

    public void onTable(AnimPayloads.Table p) {
        Map<ResourceLocation, AnimDef> next = new HashMap<>();
        JsonObject o = JsonParser.parseString(ScenePayloads.gunzip(p.json())).getAsJsonObject();
        o.entrySet()
                .forEach(e -> AnimDef.CODEC
                        .parse(JsonOps.INSTANCE, e.getValue())
                        .resultOrPartial(error -> LOGGER.warn("Animation {}: {}", e.getKey(), error))
                        .ifPresent(def -> next.put(ResourceLocation.parse(e.getKey()), PlayList.still(def) ? PlayList.NOTHING : def)));
        defs = Map.copyOf(next);
        variants.clear();
        steps.forget();
    }

    public AnimDef def(ResourceLocation id) {
        AnimDef d = id == null ? null : defs.get(id);
        return d == null ? PlayList.NOTHING : d;
    }

    /** Whose own hands are shown another way in their own eyes (D81): a dodge, a block. */
    private final Set<Integer> ownHands = new HashSet<>();

    public int handShown = -1; // somebody else draws the hand of this one (D117)

    public boolean ownHands(LivingEntity who) {
        return who.getId() == handShown || ownHands.contains(who.getId());
    }

    public void onPlayer(AnimPayloads.Player p) {
        if (p.anim().matches("mce:(dodge_.*|guard|hang|weightless|gunner|push)")) ownHands.add(p.entityId());
        else if (!p.anim().equals(AnimationService.NONE.toString())) ownHands.remove(p.entityId());
        start(p.entityId(), ResourceLocation.tryParse(p.anim()), p.loop(), p.speed(), p.start());
    }

    /** How players go when it is not as usual (D69). */
    private final Map<Integer, KitPayloads.Move> gaits = new HashMap<>();

    public void onMove(KitPayloads.Move m) {
        if (m.on()) gaits.put(m.entity(), m);
        else gaits.remove(m.entity());
    }

    /** Standing and going in the way the story wants. */
    private void gait(BodyPose out, LivingEntity who, float partial, double now) {
        KitPayloads.Move m = gaits.get(who.getId());
        if (m == null) return;
        m.idle().map(ResourceLocation::parse).ifPresent(id -> {
            AnimDef rest = def(id);
            out.add(rest, Play.inside(rest, 0).time(now), 1);
        });
        Steps.Legs l = legs.get(who.getId());
        if (l != null && m.gait().isPresent()) l.pose(out, ways(who, m), partial);
    }

    private Steps.Ways ways(LivingEntity who, KitPayloads.Move m) {
        Manner own = who instanceof NpcEntity npc ? manner.apply(npc) : Manner.USUAL;
        return m == null
                ? steps.ways(own.walk(), own.run())
                : steps.ways(m.gait().map(ResourceLocation::parse), Optional.empty());
    }

    private void go(LivingEntity who) {
        KitPayloads.Move m = gaits.get(who.getId());
        legs.computeIfAbsent(who.getId(), k -> new Steps.Legs()).tick(who, ways(who, m), null);
    }

    private Body start(int entity, ResourceLocation anim, boolean loop, double speed, long serverStart) {
        Body b = bodies.computeIfAbsent(entity, k -> new Body());
        AnimDef def = def(anim);
        long late = Math.max(0, Minecraft.getInstance().level.getGameTime() - serverStart);
        b.plays.start(new Play(def, ticks - late, loop || def.loop(), speed > 0 ? speed : 1));
        b.seen = late < 3 ? -1 : late * speed;
        return b;
    }

    public void reset() {
        defs = Map.of();
        bodies.clear();
        gaits.clear();
        legs.clear();
        living.clear();
        usual.forget();
        steps.forget();
        bound.clear();
        lastWho = null;
        pairs.clear();
        speakers.clear();
    }

    // --- per tick ---

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        ticks++;
        speakers.tick(ticks);
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof NpcEntity npc) {
                observe(npc);
                speakers.looks(npc, this);
                go(npc);
                lives(npc);
            } else if (e instanceof AbstractClientPlayer p) {
                boolean told = gaits.containsKey(p.getId());
                usual.tick(p, ticks, told);
                if (told) go(p);
            }
        }
        bodies.entrySet().removeIf(e -> mc.level.getEntity(e.getKey()) == null);
        legs.keySet().removeIf(e -> mc.level.getEntity(e) == null);
        living.keySet().removeIf(e -> mc.level.getEntity(e) == null);
        bodies.forEach((id, b) -> {
            Play p = b.plays.last();
            if (p == null || !(mc.level.getEntity(id) instanceof LivingEntity who)) return;
            double now = p.total(ticks);
            marks.fire(p, b.seen, now, who.position(), who);
            b.seen = now;
        });
    }

    private void lives(NpcEntity npc) {
        Manner m = manner.apply(npc);
        Body b = bodies.get(npc.getId());
        Steps.Legs l = legs.get(npc.getId());
        boolean stands = m.idle().isEmpty()
                && m.lively()
                && (b == null || b.plays.over(ticks))
                && !gaits.containsKey(npc.getId())
                && l != null
                && l.pace.now == 0
                && npc.onGround();
        Living alive = living.computeIfAbsent(npc.getId(), k -> new Living());
        alive.tick(npc.getId(), ticks, stands, speakers.busy(npc), this::def);
        alive.aside.to(npc.called() && m.idle().filter(Living::work).isPresent() ? 1 : 0, 0.25f);
    }

    /** After everybody has moved: characters at somebody's hand take their places. */
    public void afterTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused()) pairs.tick(mc.level.entitiesForRendering(), ticks);
    }

    private void observe(NpcEntity npc) {
        StoryAnim a = npc.storyAnim();
        Body b = bodies.get(npc.getId());
        int serial = a == null ? Integer.MIN_VALUE : a.serial(); // it has been stopped
        if (b == null ? a == null : b.serial == serial) return;
        if (a == null) a = new StoryAnim("", false, 1, serial, npc.level().getGameTime());
        start(npc.getId(), ResourceLocation.tryParse(a.name()), a.loop(), a.speed(), a.start()).serial = serial;
    }

    /** What is heard and seen of an animation somebody plays who is not in the world. */
    public void sounds(Play p, double from, double to, LivingEntity who) {
        marks.fire(p, from, to, who.position(), who);
    }

    // --- per frame ---

    public void bind(LivingEntity standIn, DoubleFunction<BodyPose> pose) {
        bound.put(standIn, pose);
    }

    private final Map<LivingEntity, DoubleFunction<List<OwnMove>>> moves = new WeakHashMap<>();

    /** The same for the animations a 3D model brings along. */
    public void bindMoves(LivingEntity standIn, DoubleFunction<List<OwnMove>> at) {
        moves.put(standIn, at);
    }

    /** What the model of an actor does now, or null when no scene leads it. */
    public List<OwnMove> moves(LivingEntity who, float partial) {
        DoubleFunction<List<OwnMove>> at = moves.get(who);
        return at == null ? null : at.apply(partial);
    }

    public void unbind(LivingEntity standIn) {
        moves.remove(standIn);
        bound.remove(standIn);
    }

    /**
     * Bones of a body at a moment of a scene: breathing or its usual pose, then its walk, then the
     * animation tracks one over another. The same on every client.
     */
    public BodyPose scene(LivingEntity who, SceneTimeline scene, String id, double time, double alive) {
        BodyPose out = new BodyPose().build(Bodies.build(who));
        AnimDef rest = def((who instanceof NpcEntity npc ? manner.apply(npc) : Manner.USUAL).idle().orElse(BREATHE));
        out.add(rest, Play.inside(rest, 0).time(alive), 1);
        if (who instanceof NpcEntity npc && manner.apply(npc).own()) out.bearing(Bearing.OWN);
        steps.scene(out, scene, id, time);
        for (List<TrackKey.Anim> layer : scene.animations(id, time)) {
            PlayList.stack(out, PlayList.linked(layer.stream().map(this::play).toList()), time);
        }
        scene.extras().poses(id).forEach(p -> p.add(out, time));
        return out;
    }

    /** What a body does while the cursor is near an answer (D36). */
    public void lean(BodyPose pose, Lean lean, float weight, double alive) {
        if (lean.anim().isEmpty()) return;
        Play p =
                play(new TrackKey.Anim(0, lean.anim().get(), true, 1, lean.part(), lean.mirror(), 0, Optional.empty()));
        pose.add(p.def(), p.time(alive), weight * Math.max(0, lean.power()));
    }

    /** Where a character is drawn away from its place. */
    public net.minecraft.world.phys.Vec3 aside(NpcEntity npc, float partial) {
        return pairs.aside(npc).add(borne.apply(npc, partial));
    }

    /** What bears a character up where nothing weighs (D282). */
    public java.util.function.BiFunction<NpcEntity, Float, net.minecraft.world.phys.Vec3> borne = (npc, partial) -> net.minecraft.world.phys.Vec3.ZERO;

    /** Sounds and shakes of the animations that are on at the end of this step of a scene. */
    public void sceneEvents(List<List<TrackKey.Anim>> layers, double from, double to, Vec3 at) {
        for (List<TrackKey.Anim> keys : layers) {
            Play p = play(keys.get(keys.size() - 1));
            boolean fresh = from < p.start() || p.start() == to;
            marks.fire(p, fresh ? p.from() - 1 : p.total(from), p.total(to), at, null);
        }
    }

    /** An animation as a key of a scene wants it. */
    public AnimDef def(TrackKey.Anim k) {
        return variant(k.anim(), k.part(), k.mirror(), k.blend());
    }

    private AnimDef variant(ResourceLocation anim, AnimDef.Part part, boolean mirror, Optional<Integer> blend) {
        return variants.computeIfAbsent(
                new Variant(anim, part, mirror, blend),
                v -> AnimVariants.of(def(v.anim()), v.part(), v.mirror(), v.blend()));
    }

    /** How many pairs of steps an actor has made by a moment of a scene. */
    public double steps(SceneTimeline scene, String id, double time) {
        return steps.phase(scene, id, time);
    }

    private Play play(TrackKey.Anim k) {
        AnimDef d = def(k);
        // whoever is in a pose when the scene begins did not just get into it
        int from = k.t() == 0 && k.from() == 0 ? d.into() : k.from();
        return new Play(d, k.t(), k.loop() || d.loop(), k.speed() > 0 ? k.speed() : 1, from);
    }

    public long now() {
        return ticks;
    }

    /** What the server told a body to do after {@code since}, over a scene that waits for a dialogue. */
    public void live(BodyPose out, LivingEntity who, float partial, double since) {
        Body b = bodies.get(who.getId());
        if (b != null && b.plays.last() != null && b.plays.last().start() >= since) b.plays.pose(out, ticks + partial);
    }

    private LivingEntity lastWho;
    private double lastTime;
    private BodyPose lastPose;

    /** The bones of this body now; empty when it only does what the game makes it do. */
    public BodyPose pose(LivingEntity who, float partial) {
        DoubleFunction<BodyPose> own = bound.get(who);
        if (own != null) return own.apply(partial).build(Bodies.build(who));
        if (who instanceof Mannequin m) return m.pose().build(Bodies.build(who));
        // the model, the face and what is in the hands ask one after another
        double now = ticks + partial;
        if (who == lastWho && now == lastTime) return lastPose;
        BodyPose out = alone(who, partial);
        lastWho = who;
        lastTime = now;
        lastPose = out;
        pairs.join(who, out, partial, ticks, this::alone, (pose, id, age) -> {
            AnimDef def = def(ResourceLocation.parse(id));
            pose.add(def, new Play(def, 0, def.loop(), 1).time(age), (float) Math.clamp(age / 8, 0, 1));
        });
        return out;
    }

    /** What a body does when nobody holds it. */
    private BodyPose alone(LivingEntity who, float partial) {
        BodyPose out = new BodyPose().build(Bodies.build(who));
        double now = ticks + partial;
        if (who instanceof NpcEntity npc) {
            // the place in the world shifts the start, so two guards do not breathe as one
            Play p = Play.inside(def(manner.apply(npc).idle().orElse(BREATHE)), -(npc.getId() % 40) * 7.0);
            Living alive = living.get(npc.getId());
            float aside = alive == null ? 0 : alive.aside.at(partial);
            if (aside > 0) out.add(def(BREATHE), Play.inside(def(BREATHE), 0).time(now), 1);
            out.add(p.def(), p.time(now), 1 - aside);
            if (alive != null) alive.pose(out, now);
            Steps.Legs l = legs.get(npc.getId());
            if (l != null && !gaits.containsKey(npc.getId())) l.pose(out, ways(npc, null), partial);
        } else if (who instanceof AbstractClientPlayer p) usual.pose(out, p, partial, now);
        gait(out, who, partial, now);
        boolean own = gaits.containsKey(who.getId()) || who instanceof NpcEntity npc && manner.apply(npc).own();
        if (own) out.bearing(Bearing.OWN);
        live(out, who, partial, Double.NEGATIVE_INFINITY);
        if (who instanceof NpcEntity npc) speakers.apply(out, npc, now);
        return out;
    }
}
