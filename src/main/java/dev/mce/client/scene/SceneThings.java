package dev.mce.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.effect.ClientEffects;
import dev.mce.client.effect.Trail;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Contact;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Lean;
import dev.mce.data.model.Prop;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Grip;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.AnimEffects;
import dev.mce.runtime.timeline.Place;
import dev.mce.runtime.timeline.PropPath;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the things of a scene (D35): items, blocks, entities and pieces of the world that it moves. */
final class SceneThings implements PropPath.Ties {
    /** How big an item lies around, next to one in a hand. */
    private static final float ITEM_SIZE = 0.85f;

    private final Map<String, Touches.Body> bodies;
    private final TakenBlocks taken = new TakenBlocks();
    private final Map<String, ThingLook> looks = new HashMap<>();
    private List<SceneControls.Leaning> leans = List.of();
    private ScenePlayback scene;
    private final ClientAnims anims;
    private final StoryLights lights;
    /** Those of the scene and those its animations let out. */
    private List<TrackKey.Effect> effects = List.of();

    private final Lands lands;
    private final Targets targets;

    SceneThings(Map<String, Touches.Body> bodies, ClientAnims anims, StoryLights lights, Lands lands, Targets targets) {
        this.targets = targets;
        this.lands = lands;
        this.lights = lights;
        this.anims = anims;
        this.bodies = bodies;
    }

    void follow(ScenePlayback now) {
        if (scene == null || scene.timeline != now.timeline) {
            trails.clear();
            effects = new ArrayList<>(now.timeline.extras().effects());
            effects.addAll(AnimEffects.of(now.timeline.extras().def, anims::def));
        }
        scene = now;
        taken.follow(now.instance, now.timeline.props().all(), now.frame, id -> lands.of(now.instance, id));
    }

    /** The pieces one can stand on, each where it is and where it will be when this tick is over (D276). */
    List<Deck> decks() {
        List<Deck> out = new ArrayList<>();
        if (scene == null || !scene.live) return out;
        for (Prop p : scene.timeline.props().all()) {
            Deck d = p.solid() ? taken.deck(p.id()).orElse(null) : null;
            if (d == null) continue;
            PropPath.Seen a = seen(p.id(), scene.time(0)).orElse(null), b = seen(p.id(), scene.time(1)).orElse(null);
            if (a == null || b == null || !b.visible() || b.apart() > WHOLE) continue;
            V3 origin = p.blocks().orElseThrow().origin();
            d.from = DeckWay.of(scene.frame, origin, a);
            d.to = DeckWay.of(scene.frame, origin, b);
            out.add(d);
        }
        return out;
    }

    /** What can be struck, where it is now (D278). */
    List<Targets.Seen> targets() {
        List<Targets.Seen> out = new ArrayList<>();
        if (scene == null || !scene.live) return out;
        for (Prop p : scene.timeline.props().all()) {
            PropPath.Seen s = p.target().isEmpty() ? null : seen(p.id(), scene.time(0)).orElse(null);
            if (s == null || !s.visible()) continue;
            V3 at = scene.frame.toWorld(s.origin().point(p.turnsAround()));
            out.add(new Targets.Seen(p, new Vec3(at.x(), at.y(), at.z()), p.target().get().wide() * s.scale().x()));
        }
        return out;
    }

    /** Once more of it has gone to pieces nobody can stand on it. */
    private static final double WHOLE = 0.12;

    /** It begins from the start: effects do not reach over from the end. */
    void again() {
        trails.clear();
    }

    void clear() {
        taken.release();
        looks.clear();
        trails.clear();
        effects = List.of();
        scene = null;
        leans = List.of();
    }

    void lean(List<SceneControls.Leaning> now) {
        leans = now;
    }

    // --- where they are ---

    @Override
    public Optional<Place> body(String who, Optional<Contact> at, double time) {
        return Optional.ofNullable(bodies.get(who))
                .map(b -> at.map(spot -> Grip.of(b, spot))
                        .orElseGet(() -> new Place(b.feet(), Place.turn(new V3(0, b.yaw(), 0)))));
    }

    @Override
    public V3 top(V3 block) {
        return BlockTops.top(scene.frame, block);
    }

    private Optional<PropPath.Seen> seen(String id, double time) {
        return scene.timeline.props().at(id, time, this).map(s -> {
            Place at = s.origin();
            for (SceneControls.Leaning l : leans) {
                Lean k = l.lean();
                if (!k.who().equals(id)) continue;
                float w = l.weight() * k.power();
                at = at.then(new Place(
                        Place.mix(V3.ZERO, k.move().orElse(V3.ZERO), w),
                        Place.turn(Place.mix(V3.ZERO, k.rot().orElse(V3.ZERO), w))));
            }
            return new PropPath.Seen(at, s.scale(), s.held(), s.left(), s.visible(), s.light(), s.apart());
        });
    }

    /** Where a hand goes to take it. */
    Optional<V3> middle(String id, double time) {
        return scene.timeline.props().all().stream()
                .filter(p -> p.id().equals(id))
                .findFirst()
                .flatMap(p -> seen(id, time).map(s -> s.origin().point(p.turnsAround())));
    }

    // --- effects ---

    /** How many ticks back a gap is filled. */
    private static final int BEHIND = 60;

    /** Where the effects of this scene were; an edited scene begins anew. */
    private final Map<TrackKey.Effect, Trail> trails = new IdentityHashMap<>();

    /** Moments of which an effect on somebody has to know where it was: the time mark may jump. */
    List<Double> gaps(double time) {
        List<Double> out = new ArrayList<>();
        for (TrackKey.Effect k : effects) {
            if (k.on().isEmpty()) continue;
            Trail trail = trails.computeIfAbsent(k, x -> new Trail());
            for (double t = Math.max(k.t(), time - BEHIND); t < time - 1; t += 2) if (trail.gap(t - k.t())) out.add(t);
        }
        return out;
    }

    void learn(double time) {
        for (TrackKey.Effect k : effects)
            if (time >= k.t() && k.on().isPresent())
                place(k, time).ifPresent(at -> trails.get(k).put(time - k.t(), at));
    }

    private Optional<Place> place(TrackKey.Effect k, double time) {
        Optional<Place> at = k.on().isEmpty()
                ? Optional.of(Place.HERE)
                : body(k.on().get(), k.at(), time)
                        .or(() -> seen(k.on().get(), time).map(PropPath.Seen::origin));
        return at.map(x -> x.then(new Place(k.pos(), Place.turn(new V3(0, k.turn(), 0)))));
    }

    void effects(ClientEffects.Sink sink, double time) {
        for (TrackKey.Effect k : effects) {
            if (time < k.t()) continue;
            Trail trail = trails.computeIfAbsent(k, x -> new Trail());
            place(k, time).ifPresent(at -> sink.add(k, time - k.t(), at, trail, scene.frame));
        }
    }

    // --- drawing ---

    void render(double time, float partial, Vec3 eye, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        AnchorFrame f = scene.frame;
        Quaternionf out = new Quaternionf().rotateY(-(90 + f.yaw()) * Mth.DEG_TO_RAD);
        for (Prop p : scene.timeline.props().all()) {
            PropPath.Seen s = seen(p.id(), time).orElse(null);
            if (s == null || !s.visible()) continue;
            if (p.target().isPresent() && scene.live && targets.broken(p.id())) continue;
            V3 at = f.toWorld(s.origin().pos());
            if (p.target().isPresent()) at = Targets.shaken(at, targets.shakes(p.id(), partial), scene.age + partial);
            s.light().ifPresent(l -> shine(p, s.origin(), l, eye));
            if (p.looks() == 0) continue; // only light
            int light = light(mc, f.toWorld(s.origin().point(p.turnsAround())));
            pose.pushPose();
            pose.translate(at.x() - eye.x, at.y() - eye.y, at.z() - eye.z);
            pose.mulPose(new Quaternionf(out).mul(s.origin().turn()));
            pose.scale((float) s.scale().x(), (float) s.scale().y(), (float)
                    s.scale().z());
            if (p.blocks().isPresent()) { // they are in the world already, turned as the world is
                pose.mulPose(new Quaternionf(out).conjugate());
                V3 from = f.toWorld(p.blocks().get().origin());
                taken.render(
                        p,
                        new Vec3(from.x(), from.y(), from.z()),
                        new PieceMesh.Way((float) s.apart(), scene.age + partial, -(90 + f.yaw())),
                        partial,
                        pose,
                        buffers,
                        light);
            } else {
                pose.mulPose(Grip.ITEM);
                ThingLook look = look(p);
                if (s.light().isPresent()) light = look.lit(light, s.light().get().power());
                if (look.stack() != null) item(mc, look.stack(), s, pose, buffers, light);
                else look.draw(at, scene.age, partial, pose, buffers, light);
                if (p.target().isPresent() && scene.live) look.cracks(pose, targets.worn(p));
            }
            pose.popPose();
        }
    }

    private void shine(Prop p, Place at, Lamp lamp, Vec3 eye) {
        V3 m = p.turnsAround();
        V3 from = scene.frame.toWorld(at.point(m)), to = scene.frame.toWorld(at.point(new V3(m.x() + 1, m.y(), m.z())));
        Vector3f way =
                new Vector3f((float) (to.x() - from.x()), (float) (to.y() - from.y()), (float) (to.z() - from.z()));
        Vec3 here = new Vec3(from.x(), from.y(), from.z()).subtract(eye);
        lights.add(scene.sceneId + "#" + p.id(), here.toVector3f(), way.normalize(), lamp);
    }

    /** Held like the game holds items, lying as a plain picture, and in between on the way. */
    private static void item(
            Minecraft mc, ItemStack stack, PropPath.Seen s, PoseStack pose, MultiBufferSource buffers, int light) {
        var model = mc.getItemRenderer().getModel(stack, mc.level, null, 0);
        var t = model.getTransforms()
                .getTransform(
                        s.left()
                                ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                                : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
        float h = s.held(), side = s.left() ? -1 : 1;
        pose.translate(side * t.translation.x * h, t.translation.y * h, t.translation.z * h);
        Quaternionf held = new Quaternionf()
                .rotationXYZ(
                        t.rotation.x * Mth.DEG_TO_RAD,
                        side * t.rotation.y * Mth.DEG_TO_RAD,
                        side * t.rotation.z * Mth.DEG_TO_RAD);
        pose.mulPose(new Quaternionf().slerp(held, h));
        pose.scale(
                Mth.lerp(h, ITEM_SIZE, t.scale.x),
                Mth.lerp(h, ITEM_SIZE, t.scale.y),
                Mth.lerp(h, ITEM_SIZE, t.scale.z));
        ItemDisplayContext plain = ItemDisplayContext.NONE;
        mc.getItemRenderer().render(stack, plain, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, model);
    }

    private ThingLook look(Prop p) {
        ThingLook now = looks.get(p.id());
        if (now == null || !now.of(p)) looks.put(p.id(), now = new ThingLook(p));
        return now;
    }

    private static int light(Minecraft mc, V3 at) {
        BlockPos pos = BlockPos.containing(at.x(), at.y(), at.z());
        return LevelRenderer.getLightColor(
                mc.level, mc.level.getBlockState(pos).isSolidRender(mc.level, pos) ? pos.above() : pos);
    }
}
