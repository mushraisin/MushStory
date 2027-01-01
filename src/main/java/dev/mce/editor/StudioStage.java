package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.Viewport;
import dev.mce.data.model.Errand.How;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Uses;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** The world in the middle of a studio (D232): the place and the people the chosen card is about, changed by a click there. */
final class StudioStage {
    private static final double FAR = 128, SEEN = 96;
    private static final int BLUE = 0xFF59CCFF, GOLD = 0xFFFFD966;

    record Body(String npc, Vec3 feet, float yaw, String anim) {}

    /**
     * @param at what is looked at, or null: where the author is
     * @param area a block or a zone, {@code ring} how wide a round one is
     */
    record Focus(Vec3 at, AABB area, double ring, List<Body> bodies) {
        static final Focus HERE = new Focus(null, null, 0, List.of());
    }

    /** What is under the mouse in the world. */
    record Aim(BlockPos block, Vec3 at) {}

    private final StudioScreen on;
    private final EditorSession session;
    final Viewport port = new Viewport();
    private final Eye eye;
    private Focus focus = Focus.HERE;
    private AnchorFrame frame = new AnchorFrame(0, 0, 0, -90);
    private SceneDef scene;
    /** The author looks at what is shown now; a click in the picture does not turn the eye. */
    private Vec3 looked;

    private boolean looks;
    private double mouseX, mouseY;

    StudioStage(StudioScreen on) {
        this.on = on;
        session = on.session;
        eye = new Eye(new Handles.Host(on.tree, () -> null, () -> frame, () -> 0, () -> {}, (a, b) -> {}, () -> {}), p -> {});
    }

    void place(int left, int top, int right, int bottom) {
        port.fit(on.width, on.height, left, top, right, bottom);
    }

    // --- what is shown ---

    void hide() {
        eye.stop();
        port.close();
        session.studio = null;
        scene = null;
        focus = Focus.HERE;
        looked = null;
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.empty()));
    }

    /** @param turn whether another thing was chosen, so the eye goes to it */
    void show(Focus now, boolean turn) {
        session.studio = this;
        boolean other = !now.equals(focus) || scene == null;
        focus = now;
        if (!other && !turn) return;
        Vec3 at = far() || now.at() == null ? here() : now.at();
        if (turn || looked == null || looked.distanceTo(at) > 24) {
            frame = new AnchorFrame(at.x, at.y, at.z, -90);
            looks = true;
            looked = at;
        }
        make();
        if (looks) fit();
        looks = false;
        post();
    }

    private static Vec3 here() {
        return Minecraft.getInstance().player.position();
    }

    /** What it is about is too far away to be seen. */
    boolean far() {
        return focus.at() != null && focus.at().distanceTo(here()) > SEEN;
    }

    private void make() {
        JsonObject out = new JsonObject();
        JsonArray actors = new JsonArray(), tracks = new JsonArray();
        int n = 0;
        for (Body b : focus.bodies()) {
            if (!session.known.has("npc", b.npc()) || b.feet().distanceTo(here()) > SEEN) continue;
            String id = "body_" + ++n;
            JsonObject a = new JsonObject(), k = new JsonObject();
            a.addProperty("id", id);
            a.addProperty("npc", b.npc());
            actors.add(a);
            V3 at = StageWorld.local(frame, b.feet());
            k.addProperty("t", 0);
            k.add("pos", SceneKeys.vec(at.x(), at.y(), at.z()));
            k.add("rot", SceneKeys.vec(0, b.yaw() - frame.yaw(), 0));
            tracks.add(track("actor", id, k));
            if (b.anim().isEmpty()) continue;
            JsonObject move = new JsonObject();
            move.addProperty("t", 0);
            move.addProperty("anim", b.anim());
            move.addProperty("loop", true);
            tracks.add(track("anim", id, move));
        }
        out.addProperty("duration", 72000);
        out.add("actors", actors);
        out.add("tracks", tracks);
        SceneDef.CODEC.parse(JsonOps.INSTANCE, out).result().ifPresent(s -> scene = s);
    }

    private static JsonObject track(String type, String who, JsonObject key) {
        JsonObject t = new JsonObject();
        JsonArray keys = new JsonArray();
        keys.add(key);
        t.addProperty("type", type);
        t.addProperty("target", who);
        t.add("keys", keys);
        return t;
    }

    private void post() {
        if (scene == null) return;
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.of(session.known
                .shot(scene, frame, Minecraft.getInstance().level, 0, true)
                .from(() -> eye.pose().orElse(null)))));
    }

    /** From aside, so that the whole place and all of them are seen. */
    void fit() {
        if (on.plan.eyes()) {
            var p = Minecraft.getInstance().player;
            V3 at = StageWorld.local(frame, p.getEyePosition().add(p.getLookAngle().scale(0.5))); // not inside of the head
            eye.at(new ShotKeys.View(at, p.getXRot(), p.getYRot() - frame.yaw(), 0, 70));
            eye.stop();
            return;
        }
        List<V3> all = new ArrayList<>();
        for (Body b : focus.bodies()) all.add(StageWorld.local(frame, b.feet()));
        AABB a = focus.area();
        if (a != null && !far())
            for (double x : new double[] {a.minX, a.maxX})
                for (double z : new double[] {a.minZ, a.maxZ}) all.add(StageWorld.local(frame, new Vec3(x, focus.at().y, z)));
        V3 about = focus.bodies().isEmpty() || all.isEmpty() ? V3.ZERO : all.get(0);
        if (all.isEmpty()) all.add(V3.ZERO);
        eye.at(StageView.of(frame, all, about, 48));
        eye.stop();
    }

    // --- in the world ---

    void world(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        SpotLines lines = new SpotLines(e);
        if (focus.area() != null) {
            if (focus.ring() > 0) lines.ring(new Vec3(focus.at().x, focus.area().getCenter().y, focus.at().z), focus.ring(), BLUE);
            else lines.box(focus.area(), BLUE);
        }
        Aim a = on.placing() && over(mouseX, mouseY) ? aim(mouseX, mouseY) : null;
        if (a != null) lines.box(on.plan.blocks() ? Spots.whole(a.block()) : body(a.at()), GOLD);
        lines.end();
    }

    static AABB body(Vec3 f) {
        return new AABB(f.x - 0.35, f.y, f.z - 0.35, f.x + 0.35, f.y + 1.9, f.z + 0.35);
    }

    private Aim aim(double mx, double my) {
        Projection screen = session.screen;
        Vec3 from = screen.eye(), ray = screen.ray(port.x(mx) / on.width, port.y(my) / on.height).scale(FAR);
        var mc = Minecraft.getInstance();
        BlockHitResult hit = mc.level.clip(new ClipContext(
                from, from.add(ray), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return null;
        Vec3 at = hit.getDirection() == Direction.UP
                ? hit.getLocation()
                : Uses.before(mc.level, hit.getBlockPos(), How.LOOK, from);
        return new Aim(hit.getBlockPos(), at);
    }

    // --- mouse and keys ---

    boolean over(double mx, double my) {
        return port.has(mx, my);
    }

    boolean over() {
        return over(mouseX, mouseY);
    }

    boolean click(double mx, double my) {
        return over(mx, my) && eye.grab(port.x(mx), port.y(my));
    }

    boolean drag(double mx, double my) {
        if (!eye.held()) return false;
        eye.drag(on, port.x(mx), port.y(my));
        return true;
    }

    /** What was clicked and not pulled, or null. */
    Aim release(double mx, double my) {
        return eye.held() && eye.release() ? aim(mx, my) : null;
    }

    void scroll(double by) {
        eye.scroll(by);
    }

    boolean key(int code) {
        if (code != GLFW.GLFW_KEY_F) return eye.press(code);
        fit();
        return true;
    }

    void lift(int code) {
        eye.lift(code);
    }

    // --- the picture ---

    void window(GuiGraphics g, double mx, double my) {
        mouseX = mx;
        mouseY = my;
        eye.frame();
        port.draw(g);
    }

    void render(GuiGraphics g, Font font, String hint) {
        int x0 = (int) port.left(), y0 = (int) port.top(), x1 = (int) port.right(), y1 = (int) port.bottom();
        Ui.frame(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, on.placing() ? Ui.gold() : Ui.line());
        if (hint.isEmpty()) return;
        int w = Math.min(x1 - x0 - 20, font.width(hint) + 24), x = (x0 + x1 - w) / 2;
        g.fill(x, y0 + 5, x + w, y0 + 20, 0xC0101420);
        Icon.MOUSE_LEFT.draw(g, x + 4, y0 + 8, Ui.gold());
        g.drawString(font, Ui.fit(font, hint, w - 20), x + 17, y0 + 9, 0xFFE4E8F2, false);
    }

    /** How far it is, when it cannot be seen from here. */
    String away() {
        return I18n.get("mce.editor.studio.far", Spots.far(focus.at()));
    }

    Vec3 at() {
        return focus.at();
    }
}
