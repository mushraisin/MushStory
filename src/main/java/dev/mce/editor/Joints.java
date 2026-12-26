package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Enums;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Skeleton;
import dev.mce.runtime.anim.Touches;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Posing a character right in the scene (D43) with the same bones, handles and keys as in the animation
 * editor (D45); the pose is a key at the time mark. The empty picture turns the view around the body.
 */
final class Joints implements RigBoard.Host {
    static final int TOP = 26;

    private final Handles.Host host;
    private final Projection screen;
    private final Ties ties;
    private final RigBoard board;
    final Rig rig;
    /** Moves the time mark of the window. */
    IntConsumer seek = t -> {};
    /** How everybody stood in the last frame; the scene fills it. */
    private Map<String, Touches.Body> bodies = Map.of();

    private String who;
    private OrbitView orbit;
    private boolean viewing; // the mouse holds the view
    private boolean faced, came; // a part of the face is picked; the view is only for it
    private double lastX, lastY;
    private int bottom;

    Joints(Handles.Host host, Projection screen) {
        this.host = host;
        this.screen = screen;
        ties = new SceneTies(host.tree(), this, host::time, () -> who, () -> bodies);
        board = new RigBoard(this, host::time);
        rig = board.rig;
    }

    // --- on and off ---

    boolean on() {
        return who != null;
    }

    Consumer<Map<String, Touches.Body>> watch() {
        return b -> bodies = b;
    }

    /** Starts to pose somebody; when they cannot be seen well, from in front of them. */
    void open(String who, Screen s) {
        this.who = who;
        board.sheet.picked.clear();
        int track = StageKeys.track(host.doc(), who);
        if (track < 0) {
            host.remember().run();
            StageKeys.open(host.doc(), who, host.time());
        }
        orbit = seen(s) ? null : front();
        faced = came = false;
        changed();
    }

    void close() {
        who = null;
        orbit = null;
        release();
        host.changed().run();
    }

    private boolean seen(Screen s) {
        Touches.Body b = bodies.get(who);
        if (b == null || host.line() == null || !host.line().hasCamera()) return false;
        boolean first = host.line()
                .camera(host.time(), (t, when) -> Optional.of(V3.ZERO))
                .filter(p -> p.perspective() == Enums.Perspective.FIRST)
                .isPresent();
        if (first) return false;
        V3 top = new V3(b.feet().x(), b.feet().y() + 1.9, b.feet().z()); // whole between the panels, and not tiny
        Projection.Spot head = screen.of(s.width, s.height, world(top)), feet = screen.of(s.width, s.height, world(b.feet()));
        double half = s.height / 2.0, tall = feet.y() - head.y();
        return !head.behind()
                && !feet.behind()
                && Math.abs(feet.x()) < s.width * 0.22
                && head.y() > TOP - half
                && feet.y() < RigBoard.sheetTop(s.height) - half
                && tall > half * 0.6;
    }

    private OrbitView front() {
        Touches.Body b = bodies.get(who);
        if (b != null) return new OrbitView().front(b.feet(), b.yaw());
        V3 feet = host.line() == null
                ? V3.ZERO
                : host.line().actor(who, host.time()).map(p -> p.pos()).orElse(V3.ZERO);
        return new OrbitView().front(feet, 0);
    }

    /** From the scene's own camera to a free view and back. */
    void view() {
        orbit = orbit == null ? front() : null;
        host.changed().run();
    }

    /** The scene as it is looked at while posing. */
    SceneDef shown(SceneDef scene) {
        if (orbit == null) return scene;
        Touches.Body b = bodies.get(who);
        if (b != null) orbit.follow(b.feet());
        return orbit.of(host.doc()).orElse(scene);
    }

    // --- keys ---

    private int track() {
        return StageKeys.track(host.doc(), who);
    }

    private JsonObject keyNow() {
        int track = track();
        return SceneKeys.find(host.doc(), track, SceneKeys.keyAt(host.doc(), track, host.time()));
    }

    private void changed() {
        int track = track();
        host.select().accept(track, SceneKeys.keyAt(host.doc(), track, host.time()));
        host.changed().run();
    }

    void mirror() {
        JsonObject k = keyNow();
        if (k == null) return;
        begin();
        PoseKeys.mirror(k);
        changed();
    }

    void remove() {
        board.sheet.remove(host.time());
    }

    void ease(String ease) {
        board.sheet.ease(ease, host.time());
    }

    void free() {
        if (track() < 0) return;
        begin();
        StageKeys.free(host.doc(), track(), host.time());
        changed();
    }

    // --- for the handles, the numbers and the scale ---

    @Override
    public BodyPose pose() {
        Touches.Body b = bodies.get(who);
        return b == null ? new BodyPose() : b.pose();
    }

    @Override
    public Vector3f look() {
        Touches.Body b = bodies.get(who);
        if (b == null) return new Vector3f();
        return new Vector3f((float) Math.toRadians(b.lookPitch()), (float) Math.toRadians(b.lookYaw()), 0);
    }

    @Override
    public void begin() {
        host.remember().run();
    }

    @Override
    public void cancel() {
        host.tree().history.undo(host.tree());
        changed();
    }

    @Override
    public void set(String field, String id, V3 to) {
        int track = track();
        if (track < 0) track = StageKeys.open(host.doc(), who, host.time());
        StageKeys.set(host.doc(), track, host.time(), field, id, to);
        changed();
    }

    @Override
    public JsonArray keys() {
        int track = track();
        return track < 0 ? new JsonArray() : SceneKeys.keys(host.doc(), track);
    }

    @Override
    public void keys(JsonArray next) {
        if (track() < 0) return;
        SceneKeys.track(host.doc(), track()).add("keys", next);
        SceneKeys.duration(host.doc(), length());
        changed();
    }

    @Override
    public int length() {
        return SceneKeys.duration(host.doc());
    }

    @Override
    public void length(int ticks) {
        SceneKeys.duration(host.doc(), ticks);
        changed();
    }

    @Override
    public void seek(int t) {
        seek.accept(t);
    }

    @Override
    public void pick(Part p) {
        rig.part = p;
    }

    @Override
    public Ties ties() {
        return ties;
    }

    @Override
    public DocTree tree() {
        return host.tree();
    }

    @Override
    public void undone() {
        changed();
    }

    // --- how the body is seen ---

    private Vec3 world(V3 local) {
        return SceneSight.world(host.frame(), local);
    }

    /** The body through the camera of the game; null when it is not there. */
    private Sight sight(Screen s) {
        Touches.Body b = bodies.get(who);
        return b == null ? null : new SceneSight(s, screen, host.frame(), b);
    }

    /** Another character under the mouse: a click goes over to them. */
    private String other(Screen s, double mx, double my) {
        for (var e : bodies.entrySet()) {
            float[] at = e.getKey().equals(who) ? null : badge(s, e.getValue());
            if (at != null && Math.hypot(mx - at[0], my - at[1]) < 10) return e.getKey();
        }
        return null;
    }

    private float[] badge(Screen s, Touches.Body b) {
        Projection.Spot p = screen.of(
                s.width,
                s.height,
                world(new V3(b.feet().x(), b.feet().y() + 1.2, b.feet().z())));
        float x = Projection.snap(s.width / 2f + p.x()), y = Projection.snap(s.height / 2f + p.y());
        return p.behind() || y < TOP || y > bottom || board.over(x, y) ? null : new float[] {x, y};
    }

    /** A small face is come up to while its parts are posed. */
    private void nearer(Sight sight) {
        boolean face = rig.part.onFace();
        if (face == faced) return;
        faced = face;
        Touches.Body b = bodies.get(who);
        if (face && sight.scale(Skeleton.of(pose(), Bone.HEAD, look()).at()) >= FaceHandles.WORK) return;
        if (!face && orbit == null) return;
        boolean own = orbit == null;
        if (own) orbit = front();
        orbit.face(face, b.yaw());
        if (own) came = true;
        else if (!face && came) orbit = null; // back to the camera of the scene
        if (!face) came = false;
        host.changed().run();
    }

    // --- the mouse ---

    boolean grab(Screen s, double mx, double my, int button) {
        lastX = mx;
        lastY = my;
        Sight sight = sight(s);
        if (rig.busy()) return sight != null && rig.click(sight, mx, my, button);
        if (!board.click(mx, my, button)) {
            String other = other(s, mx, my);
            if (other != null) {
                open(other, s);
                return true;
            }
            if (sight != null && button != 2) rig.click(sight, mx, my, button);
            viewing = !rig.busy();
        }
        return true;
    }

    void moved(double mx, double my) {
        if (on() && !rig.move(mx, my) && !viewing) {
            lastX = mx;
            lastY = my;
        }
    }

    boolean drag(double mx, double my) {
        double dx = mx - lastX, dy = my - lastY;
        if (rig.move(mx, my)) return true;
        lastX = mx;
        lastY = my;
        if (!board.drag(mx, my) && viewing) {
            around().turn(dx * 0.6, dy * 0.6);
            host.changed().run();
        }
        return true;
    }

    private OrbitView around() {
        if (orbit != null) return orbit;
        Vec3 eye = screen.eye();
        Touches.Body b = bodies.get(who);
        orbit = new OrbitView()
                .from(b == null ? V3.ZERO : b.feet(), host.frame().toLocal(new V3(eye.x, eye.y, eye.z)));
        return orbit;
    }

    void release() {
        viewing = false;
        board.release();
    }

    boolean scroll(double mx, double my, double by) {
        if (!board.scroll(mx, my, (int) Math.signum(by))) {
            around().nearer(by);
            host.changed().run();
        }
        return true;
    }

    // --- the keyboard ---

    boolean type(char c) {
        return on() && board.type(c);
    }

    /** True when the key was for the body or its keys. */
    boolean key(Screen s, int code, int mods, EditorSession session) {
        if (board.typing(code)) return true;
        Sight sight = sight(s);
        if (sight != null && rig.key(sight, code, mods, lastX, lastY)) return true;
        return board.key(code, mods, session);
    }

    // --- drawing ---

    void render(
            Screen s, GuiGraphics g, Font font, double mark, boolean handles, boolean panels, double mx, double my) {
        board.layout(s.width, s.height, TOP, panels);
        bottom = panels ? RigBoard.sheetTop(s.height) : s.height;
        Sight sight = sight(s);
        if (sight != null) nearer(sight);
        boolean over = !viewing && (my >= TOP || !panels) && !board.over(mx, my);
        if (handles && sight != null) {
            String other = over ? other(s, mx, my) : null;
            rig.render(g, font, sight, mx, my, over && other == null);
            bodies.forEach((id, b) -> {
                float[] at = id.equals(who) ? null : badge(s, b);
                if (at == null) return;
                int color = id.equals(other) ? Ui.gold() : Ui.soft();
                Ui.disc(g, at[0], at[1], 8, Ui.deep(0xC0));
                Ui.ring(g, at[0], at[1], 8, 1, 0, 360, color);
                Icon.NPC.draw(g, at[0], at[1], 9, 0, color, false);
            });
            if (other != null) Rig.tip(g, font, other, mx, my);
        }
        if (panels) board.render(g, font, keyNow(), mark, mx, my);
    }
}
