package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.FaceDef.Marks;
import dev.mce.data.model.V3;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The bones of one body at one moment (D23). Layers of animations are added in order; a bone is
 * {@code vanilla * keep + value}, so anything an animation leaves alone moves like always. The
 * head adds to where the character looks instead of replacing it.
 *
 * <p>The player model is flat (arms are not children of the body), so {@link #place} works out
 * where each part ends up when the body or the whole figure turns. Model space: pixels, y down,
 * feet at 24, waist at 12, forward is -z. Pure math, no client classes.
 */
public final class BodyPose {
    private static final Bone[] BONES = Bone.values();
    private static final Face[] FACES = Face.values();
    private static final Feature[] FEATURES = Feature.values();
    private static final int N = BONES.length;
    static final float CHEST = 6, WAIST = 12, FEET = 24;
    private static final float CROUCH = 0.5f;

    private final float[] keep = new float[N];
    private final Vector3f[] rot = new Vector3f[N];
    private final Vector3f[] pos = new Vector3f[N];
    private final Vector3f[] face = new Vector3f[FACES.length];
    private final Vector3f[] facePos = new Vector3f[FEATURES.length], faceSize = new Vector3f[FEATURES.length];
    private Marks places = Marks.NONE;
    private boolean moved, faceMoved;
    private float upright, going;
    private Bearing bearing = Bearing.NONE;
    private Quaternionf chestTurn, bodyTurn, rootTurn;
    private Build build = Build.USUAL;
    private final Quaternionf[] reach = new Quaternionf[2]; // arms held by a touch: left, right
    private final float[] reached = new float[2];

    public BodyPose() {
        for (int i = 0; i < N; i++) {
            keep[i] = 1;
            rot[i] = new Vector3f();
            pos[i] = new Vector3f();
        }
        for (int i = 0; i < face.length; i++) face[i] = new Vector3f();
        for (int i = 0; i < FEATURES.length; i++) {
            facePos[i] = new Vector3f();
            faceSize[i] = new Vector3f(1);
        }
    }

    /** The proportions of the body this pose is for; what goes into {@link #place} has to stand as they want. */
    public BodyPose build(Build build) {
        this.build = build;
        return this;
    }

    Build build() {
        return build;
    }

    public boolean empty() {
        return !moved;
    }

    /** Blends a part of the face towards a value. */
    public void face(Face part, Vector3f value, float weight) {
        faceMoved = true;
        face[part.ordinal()].lerp(value, weight);
    }

    /** Some animation moves the face, so it is worth drawing. */
    public boolean hasFace() {
        return faceMoved;
    }

    /** What an animation does with a part of the face; zeros leave it as the skin has it. */
    public Vector3f face(Face part) {
        return face[part.ordinal()];
    }

    /** Where an eye, a brow or the mouth went from its place: right, up in pixels of the face, degrees. */
    public Vector3f facePos(Feature part) {
        return facePos[part.ordinal()];
    }

    /** How wide and tall it is now, 1 is as in the skin. */
    public Vector3f faceSize(Feature part) {
        return faceSize[part.ordinal()];
    }

    /** Where the skin of this body has the parts of its face; told only while somebody edits it. */
    public Marks places() {
        return places;
    }

    public void places(Marks places) {
        this.places = places;
    }

    /** An arm a touch holds in place, {@code weight} of the way from what the animations do with it. */
    void reach(boolean right, Quaternionf arm, Vector3f elbow, float weight) {
        int side = right ? 1 : 0;
        // a second hold goes on from where the first one left the arm
        float all = 1 - (1 - reached[side]) * (1 - weight);
        reach[side] = reach[side] == null ? arm : new Quaternionf(reach[side]).slerp(arm, weight / all);
        reached[side] = all;
        rot[(right ? Bone.RIGHT_FOREARM : Bone.LEFT_FOREARM).ordinal()]
                .mul(1 - weight)
                .add(elbow.x * weight, elbow.y * weight, elbow.z * weight);
        moved = true;
    }

    /** What carries this bone, turned: the body and the chest for an arm, only the figure for a leg. */
    Quaternionf carrier(Bone b) {
        if (b == Bone.ROOT) return new Quaternionf();
        Quaternionf q = new Quaternionf(root());
        if (b == Bone.CHEST || onChest(b)) q.mul(body());
        if (onChest(b)) q.mul(chest());
        return q;
    }

    /** The turn of a bone in radians, as the animations left it. */
    Vector3f rot(Bone b) {
        return rot[b.ordinal()];
    }

    /** The same in degrees, as an animation writes it. */
    public V3 turned(Bone b) {
        Vector3f r = rot(b);
        return new V3(Math.toDegrees(r.x), Math.toDegrees(r.y), Math.toDegrees(r.z));
    }

    /** The shift of a bone as an animation writes it: to the right, up, forward. */
    public V3 moved(Bone b) {
        Vector3f p = pos(b);
        return new V3(-p.x, -p.y, -p.z);
    }

    /** The shift of a bone in pixels of the model. */
    Vector3f pos(Bone b) {
        return pos[b.ordinal()];
    }

    /** The bend of a joint in radians, or null when it is straight. */
    public Vector3f bend(Bone joint) {
        Vector3f r = rot[joint.ordinal()];
        return Math.abs(r.x) + Math.abs(r.y) + Math.abs(r.z) < 1e-3f ? null : r;
    }

    /** Adds an animation at {@code time} ticks from its start, {@code weight} 0..1. */
    public void add(AnimDef def, double time, float weight) {
        if (weight <= 0 || def.keys().isEmpty()) return;
        touched();
        for (Face f : FACES) {
            V3 v = sample(def, f, AnimDef.Key::face, time);
            if (v == null) continue;
            faceMoved = true;
            mix(face[f.ordinal()], v, 1, weight);
        }
        for (Feature f : FEATURES) {
            V3 at = sample(def, f, AnimDef.Key::facePos, time), size = sample(def, f, AnimDef.Key::faceSize, time);
            if (at != null) mix(facePos[f.ordinal()], at, 1, weight);
            if (size != null) mix(faceSize[f.ordinal()], size, 1, weight);
            faceMoved |= at != null || size != null;
        }
        Set<Bone> free = going > 0 ? Going.free(def) : Set.of(), own = bearing.keeps(def);
        for (Bone b : BONES) {
            float much = own.contains(b) ? 0 : free.contains(b) ? weight * (1 - going) : weight;
            if (much <= 0) continue;
            V3 r = TurnCurve.at(def, b, time), p = sample(def, b, AnimDef.Key::pos, time);
            if (!own.isEmpty() && Bearing.TRUNK.contains(b)) {
                if (r != null) angles(Bearing.more(turn(b), r, much), rot[b.ordinal()]);
                if (p != null) pos[b.ordinal()].sub((float) p.x() * much, (float) p.y() * much, (float) p.z() * much);
                continue;
            }
            if (r != null) bend(b, r, much);
            if (p != null) mix(pos[b.ordinal()], p, -1, much);
        }
        if (!def.binds().isEmpty()) Binds.apply(this, def, time, weight);
    }

    /** What is added later is laid over a bearing of its own: somebody bent stays bent while they nod (D253). */
    public Bearing bearing(Bearing next) {
        Bearing was = bearing;
        bearing = next;
        return was;
    }

    /** From now on this body goes, 0..1: what is added later leaves the legs to the walk that is in here already (D188). */
    public void going(float much) {
        going = Math.clamp(much, 0, 1);
    }

    private static void mix(Vector3f to, V3 v, float times, float weight) {
        float w = weight * times;
        to.mul(1 - weight).add((float) v.x() * w, (float) v.y() * w, (float) v.z() * w);
    }

    /** A part of the way to a turn, by the shortest way and not number by number: an arm behind the head would swirl. */
    private void bend(Bone b, V3 to, float weight) {
        int i = b.ordinal();
        if (b != Bone.HEAD) keep[i] *= 1 - weight;
        if (weight > 0.999f || b.joint()) {
            mix(rot[i], to, (float) (Math.PI / 180), weight);
            return;
        }
        Vector3f r = new Vector3f((float) to.x(), (float) to.y(), (float) to.z()).mul((float) (Math.PI / 180));
        angles(turn(b).slerp(new Quaternionf().rotationZYX(r.z, r.y, r.x), weight), rot[i]);
    }

    // --- for one movement that goes over into another ---

    /** The same body once more. */
    BodyPose copy() {
        BodyPose p = new BodyPose();
        p.set(this);
        p.build = build;
        return p;
    }

    void set(BodyPose p) {
        for (int i = 0; i < N; i++) {
            keep[i] = p.keep[i];
            rot[i].set(p.rot[i]);
            pos[i].set(p.pos[i]);
        }
        for (int i = 0; i < face.length; i++) face[i].set(p.face[i]);
        for (int i = 0; i < FEATURES.length; i++) {
            facePos[i].set(p.facePos[i]);
            faceSize[i].set(p.faceSize[i]);
        }
        for (int i = 0; i < 2; i++) {
            reach[i] = p.reach[i] == null ? null : new Quaternionf(p.reach[i]);
            reached[i] = p.reached[i];
        }
        places = p.places;
        upright = p.upright;
        going = p.going;
        bearing = p.bearing;
        faceMoved = p.faceMoved;
        touched();
        moved = p.moved;
    }

    /** Something has been changed. */
    void touched() {
        moved = true;
        chestTurn = bodyTurn = rootTurn = null;
    }

    float keep(Bone b) {
        return keep[b.ordinal()];
    }

    void keep(Bone b, float more) {
        keep[b.ordinal()] = Math.clamp(keep[b.ordinal()] + more, 0, 1);
    }

    /** How a bone is turned against what carries it, also when a touch holds it. */
    Quaternionf local(Bone b) {
        int side = side(b);
        Quaternionf own = turn(b);
        if (side < 0 || reached[side] <= 0) return own;
        Quaternionf q = carrier(b);
        return new Quaternionf(q).conjugate().mul(q.mul(own, new Quaternionf()).slerp(reach[side], reached[side]));
    }

    /** Turns a bone further, seen from what carries it. */
    void turn(Bone b, Quaternionf more) {
        int side = side(b);
        if (side >= 0 && reached[side] > 0) {
            Quaternionf q = carrier(b);
            reach[side] = new Quaternionf(q).mul(more).mul(q.conjugate()).mul(reach[side]);
        }
        angles(new Quaternionf(more).mul(turn(b)), rot[b.ordinal()]);
        chestTurn = bodyTurn = rootTurn = null;
    }

    private static int side(Bone b) {
        return b == Bone.RIGHT_ARM ? 1 : b == Bone.LEFT_ARM ? 0 : -1;
    }

    /** The whole figure tips over its feet: forward and to the left, degrees. */
    public void tip(float forward, float left) {
        if (Math.abs(forward) + Math.abs(left) < 0.05f) return;
        moved = true;
        rootTurn = null;
        rot[Bone.ROOT.ordinal()].add((float) Math.toRadians(forward), 0, (float) Math.toRadians(left));
    }

    /** Takes back a part of the way the game folds somebody who crouches: the animations do that. */
    public void upright(float weight) {
        upright = weight;
    }

    /** Goes a part of the way to other turns of some bones. */
    void lean(Pull.Change to, float weight) {
        to.rot().forEach((b, v) -> bend(b, v, weight));
    }

    /** The value of a bone or a part of the face between the keys that mention it, or null when none does. */
    public static <K> V3 sample(AnimDef def, K bone, Function<AnimDef.Key, Map<K, V3>> part, double time) {
        return Curve.at(def, k -> part.apply(k).get(bone), time);
    }

    /**
     * Where a model part goes. {@code at} and {@code turn} (radians, the way ModelPart turns: z,
     * then y, then x) come in as the game set them and are changed in place. {@code ROOT} is not a part.
     */
    public void place(Bone part, Vector3f at, Vector3f turn) {
        position(part, at);
        rotation(part, turn);
    }

    public void position(Bone part, Vector3f at) {
        if (upright > 0) uncrouch(part, at);
        if (part != Bone.BODY) at.add(pos(part, build.body()));
        if (onChest(part)) {
            Vector3f spine = new Vector3f(0, build.chest(), 0);
            at.sub(spine);
            chest().transform(at);
            at.add(spine);
        }
        if (part == Bone.BODY || onChest(part)) {
            float waist = build.waist();
            body().transform(at.sub(0, waist, 0));
            at.add(0, waist, 0).add(pos(Bone.BODY, build.legs()));
        }
        at.sub(0, FEET, 0);
        root().transform(at);
        at.add(0, FEET, 0).add(pos(Bone.ROOT, build.legs()));
    }

    /** Somebody with short legs goes down less when they sit. */
    private Vector3f pos(Bone b, float tall) {
        Vector3f p = pos[b.ordinal()];
        return tall == 1 ? p : new Vector3f(p.x, p.y * tall, p.z);
    }

    /** As {@code HumanoidModel} and the renderer of a player lower somebody who crouches, the other way round. */
    private void uncrouch(Bone part, Vector3f at) {
        switch (part) {
            case HEAD -> at.y -= 4.2f * upright;
            case BODY -> at.y -= 3.2f * upright;
            case RIGHT_ARM, LEFT_ARM -> at.y -= 3.2f * upright;
            default -> at.add(0, -0.2f * upright, -4 * upright);
        }
        at.y -= 2 * upright;
    }

    public void rotation(Bone part, Vector3f turn) {
        int i = part.ordinal();
        if (upright > 0 && part == Bone.BODY) turn.x -= CROUCH * upright;
        if (part != Bone.BODY) turn.mul(keep[i]).add(rot[i]);
        boolean legs = part == Bone.RIGHT_LEG || part == Bone.LEFT_LEG;
        Quaternionf q = new Quaternionf(root());
        if (!legs) q.mul(body());
        if (onChest(part)) q.mul(chest());
        int side = side(part);
        boolean held = side >= 0 && reached[side] > 0;
        if (isIdentity(q) && !held) return;
        q.mul(new Quaternionf().rotationZYX(turn.z, turn.y, turn.x));
        if (held) q.slerp(reach[side], reached[side]);
        angles(q, turn);
    }

    /** The angles a ModelPart needs for this rotation. The JOML the game ships gets them wrong. */
    static void angles(Quaternionf q, Vector3f out) {
        float sin = Math.max(-1, Math.min(1, 2 * (q.w * q.y - q.x * q.z)));
        if (Math.abs(sin) > 0.99999f) { // straight up or down: two of the turns are one and the same
            out.set(2 * (float) Math.atan2(q.x, q.w), Math.copySign((float) Math.PI / 2, sin), 0);
            return;
        }
        out.x = (float) Math.atan2(2 * (q.y * q.z + q.w * q.x), 1 - 2 * (q.x * q.x + q.y * q.y));
        out.y = (float) Math.asin(sin);
        out.z = (float) Math.atan2(2 * (q.x * q.y + q.w * q.z), 1 - 2 * (q.y * q.y + q.z * q.z));
    }

    private static boolean onChest(Bone part) {
        return part == Bone.HEAD || part == Bone.RIGHT_ARM || part == Bone.LEFT_ARM;
    }

    private static boolean isIdentity(Quaternionf q) {
        return Math.abs(q.x) + Math.abs(q.y) + Math.abs(q.z) < 1e-6f;
    }

    private Quaternionf chest() {
        if (chestTurn == null) chestTurn = turn(Bone.CHEST);
        return chestTurn;
    }

    private Quaternionf body() {
        if (bodyTurn == null) bodyTurn = turn(Bone.BODY);
        return bodyTurn;
    }

    private Quaternionf root() {
        if (rootTurn == null) rootTurn = turn(Bone.ROOT);
        return rootTurn;
    }

    private Quaternionf turn(Bone b) {
        Vector3f r = rot[b.ordinal()];
        return new Quaternionf().rotationZYX(r.z, r.y, r.x);
    }
}
