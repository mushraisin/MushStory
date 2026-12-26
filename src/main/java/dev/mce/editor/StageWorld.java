package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Errand.How;
import dev.mce.data.model.V3;
import dev.mce.editor.FilmBody.At;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.Uses;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The world round the author as a talk needs it (D185): who stands where, what a place is, what is done at a block. */
final class StageWorld implements TalkFilm.World {
    /** Further away the talk is shown where the author is. */
    private static final double SEEN = 72, NEAR = 9;

    private final EditorKnown known;
    private final DocTree tree;
    private final UnaryOperator<String> words;
    /** Where the player is when the talk begins; its axes are those of the world. */
    private AnchorFrame frame;
    /** The author said where that is. */
    private Vec3 start;

    private final Map<String, At> stands = new HashMap<>();
    /** Nobody of the talk is here: they are put round the author. */
    private boolean elsewhere;
    /** Who takes part, as it was looked at last. */
    private List<String> cast = List.of();

    StageWorld(EditorKnown known, DocTree tree, UnaryOperator<String> words) {
        this.known = known;
        this.tree = tree;
        this.words = words;
    }

    private static Level level() {
        return Minecraft.getInstance().level;
    }

    AnchorFrame frame() {
        if (frame == null) begin();
        return frame;
    }

    boolean elsewhere() {
        return elsewhere;
    }

    /** Looks again who is where. */
    void forget() {
        frame = null;
        stands.clear();
    }

    /** Somebody else takes part now: they are looked for too. */
    boolean changed() {
        if (frame == null || cast.equals(Cast.of(tree.doc))) return false;
        forget();
        return true;
    }

    /** The player begins the talk there. */
    void starts(Vec3 feet) {
        start = feet;
        forget();
    }

    private void from(Vec3 feet) {
        stands.clear();
        frame = new AnchorFrame(feet.x, feet.y, feet.z, -90);
    }

    /** The player stands where the author is, or before the one they talk to. */
    private void begin() {
        Vec3 me = floor(Minecraft.getInstance().player.position()), at = me;
        cast = Cast.of(tree.doc);
        elsewhere = !cast.isEmpty();
        for (String npc : cast) {
            Found f = find(npc);
            if (f == null) continue;
            elsewhere = false;
            if (start != null) at = start;
            else if (f.at.distanceTo(me) > NEAR) {
                double a = Math.toRadians(f.yaw);
                at = floor(f.at.add(-Math.sin(a) * 2.4, 0.2, Math.cos(a) * 2.4));
            }
            break;
        }
        from(elsewhere && start != null ? start : at);
    }

    private record Found(Vec3 at, float yaw) {}

    /** The character itself where it is now, else where the server says it stands. */
    private Found find(String npc) {
        var mc = Minecraft.getInstance();
        Found best = null;
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof NpcEntity n
                    && !n.sceneActor()
                    && n.npcId().filter(id -> id.toString().equals(npc)).isPresent()
                    && (best == null || n.distanceTo(mc.player) < best.at.distanceTo(mc.player.position())))
                best = new Found(n.position(), n.yBodyRot);
        if (best != null) return best;
        return known.stands(npc, false).stream()
                .filter(v -> v.distanceTo(mc.player.position()) < SEEN && mc.level.isLoaded(BlockPos.containing(v)))
                .findFirst()
                .map(v -> new Found(v, 0))
                .orElse(null);
    }

    static V3 local(AnchorFrame f, Vec3 at) {
        return f.toLocal(new V3(at.x, at.y, at.z));
    }

    @Override
    public At stands(String npc) {
        frame();
        if (stands.containsKey(npc)) return stands.get(npc);
        Found f = find(npc);
        At at = f != null ? new At(local(frame, f.at), Mth.wrapDegrees(f.yaw - frame.yaw())) : comes(npc) ? null : beside();
        stands.put(npc, at);
        return at;
    }

    /** The talk itself brings them. */
    private boolean comes(String npc) {
        for (JsonElement n : DialogueGraph.list(tree.doc, "nodes"))
            for (JsonElement a : DialogueGraph.list(n.getAsJsonObject(), "acts")) {
                JsonObject c = a.getAsJsonObject();
                if (CuePieces.act(c).equals("come") && DialogueGraph.text(c, "who").equals(npc)) return true;
            }
        return false;
    }

    /** One who is not in this world stands somewhere before the player, where there is room. */
    private At beside() {
        float look = Minecraft.getInstance().player.getYRot() - frame.yaw();
        V3 eyes = new V3(0, 1.4, 0);
        for (double far : new double[] {2.4, 3.4, 1.6})
            for (int side : new int[] {0, 45, -45, 90, -90, 135, -135}) {
                double a = Math.toRadians(look + side);
                V3 p = new V3(Math.cos(a) * far, 0, Math.sin(a) * far);
                boolean taken = stands.values().stream().anyMatch(s -> s != null && FilmBody.flat(s.pos(), p) < 1.1);
                if (taken || RoundWay.blocked(frame, eyes, new V3(p.x(), 1.4, p.z()))) continue;
                V3 w = frame.toWorld(p);
                return new At(local(frame, floor(new Vec3(w.x(), w.y() + 0.6, w.z()))), look + side + 180);
            }
        return new At(new V3(Math.cos(Math.toRadians(look)), 0, Math.sin(Math.toRadians(look))), look + 180);
    }

    /** What is under somebody who flies. */
    private static Vec3 floor(Vec3 at) {
        var hit = level().clip(new ClipContext(
                at.add(0, 0.1, 0),
                at.add(0, -24, 0),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                Minecraft.getInstance().player));
        return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
    }

    @Override
    public V3 place(String anchor, V3 pos) {
        if (anchor.isEmpty()) return pos;
        return known.place(anchor, level()).map(a -> frame().toLocal(a.toWorld(pos))).orElse(null);
    }

    @Override
    public TalkFilm.Deed deed(V3 at, String how, V3 from) {
        V3 w = frame().toWorld(at), v = frame.toWorld(from);
        Vec3 there = new Vec3(w.x(), w.y(), w.z()), me = new Vec3(v.x(), v.y(), v.z());
        BlockPos b = Uses.block(level(), there);
        How does = How.AUTO;
        for (How h : How.values()) if (h.id.equals(how)) does = h;
        if (does == How.AUTO) does = Uses.usual(level(), b);
        Vec3 stands = Uses.before(level(), b, does, me);
        Uses.Spot rests = does == How.SIT
                ? Uses.sits(level(), b, stands)
                : does == How.LIE ? Uses.lies(level(), b, stands) : null;
        boolean low = Uses.surface(level(), b).y - stands.y < 0.7;
        V3 before = local(frame, stands), block = local(frame, b.getCenter());
        return new TalkFilm.Deed(
                before,
                rests == null ? null : new At(local(frame, rests.pos()), Mth.wrapDegrees(rests.yaw() - frame.yaw())),
                FilmBody.yaw(before, block),
                Uses.shows(level(), b, does, low),
                does.lasts());
    }

    @Override
    public String words(String key) {
        return words.apply(key);
    }

    @Override
    public AnimDef anim(String id) {
        ResourceLocation is = ResourceLocation.tryParse(id);
        return is == null ? null : MceServices.get().stories().current().animations().get(is);
    }
}
