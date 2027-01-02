package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.MceSounds;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Shade;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A thing of small blocks hangs before a lamp, and its shadow falls on the wall (D272). It says nothing by itself; turned
 * the right way its shadow is a picture. One candle for each picture there has to be.
 */
final class ShadowStage extends BlockScene {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    /** So near it holds by itself, and so near it is right, in degrees. */
    private static final double PULLS = 9, RIGHT = 2.5;
    /** How far it can be tilted. */
    private static final double TILT = 40;
    /** Ticks it stands still so that everybody sees the picture. */
    private static final int STANDS = 46;

    private BlockLand land;
    private List<String> pictures = List.of();
    private String block = "";
    private boolean chalk;
    private IsleLook thing;
    boolean[] found = {};
    /** Degrees: turned round, and tilted to the lamp. */
    double yaw, tilt;

    private double fast, fastTilt;
    /** How long it has been right; how long it stands after that, in ticks. */
    private int right, stands;

    private float glow, near;
    boolean held;

    ShadowStage(PlayTools tools) {
        super(tools);
    }

    @Override
    protected String name() {
        return "shadow";
    }

    // --- its file ---

    private Vec3 at(String field) {
        double[] a = land().numbers(field);
        return new Vec3(a[0], a[1], a[2]);
    }

    private BlockLand land() {
        if (land == null) land = BlockLand.of("shadow");
        return land;
    }

    @Override
    protected Vec3 eye() {
        return at("eye");
    }

    @Override
    protected Vec3 aim() {
        return at("aim");
    }

    @Override
    protected double wide() {
        return land().number("wide", 42);
    }

    @Override
    protected BlockLand make() {
        land = null;
        return land();
    }

    @Override
    protected Map<String, Vec3> handles() {
        return Map.of("thing", hangs(), "candles", at("candles").add(moved("candles")));
    }

    private Vec3 hangs() {
        return at("thing").add(moved("thing"));
    }

    private Vec3 lamp() {
        return at("lamp").add(moved("lamp"));
    }

    // --- what hangs there ---

    void open(JsonObject o) {
        if (!stays()) come();
        List<String> now = new ArrayList<>();
        o.getAsJsonArray("pictures").forEach(p -> now.add(p.getAsString()));
        String of = o.has("block") ? o.get("block").getAsString() : "minecraft:oak_planks";
        chalk = !o.has("hint") || o.get("hint").getAsBoolean();
        if (!now.equals(pictures) || !of.equals(block)) {
            close();
            pictures = now;
            block = of;
        }
        found = new boolean[pictures.size()];
        right = stands = 0;
        glow = 0;
    }

    private void close() {
        if (thing != null) thing.close();
        thing = null;
    }

    @Override
    protected void gone() {
        close();
    }

    private IsleLook build() {
        boolean[][][] is = Shade.thing(pictures.get(0), pictures.size() > 1 ? pictures.get(1) : null);
        JsonObject o = new JsonObject();
        JsonArray kinds = new JsonArray(), blocks = new JsonArray(), feet = new JsonArray();
        kinds.add(block);
        int half = Shade.SIZE / 2;
        for (int y = 0; y < Shade.SIZE; y++)
            for (int x = 0; x < Shade.SIZE; x++)
                for (int z = 0; z < Shade.SIZE; z++)
                    if (is[y][x][z]) for (int v : new int[] {x - half, half - 1 - y, half - 1 - z, 0}) blocks.add(v);
        for (int i = 0; i < 3; i++) feet.add(0);
        o.add("kinds", kinds);
        o.add("blocks", blocks);
        o.add("stands", feet);
        o.addProperty("yaw", 0);
        return new IsleLook(o);
    }

    // --- turning it ---

    void turn(double dx, double dy) {
        if (stands > 0) return;
        yaw += dx;
        tilt = Mth.clamp(tilt + dy, -TILT, TILT);
        fast = dx;
        fastTilt = dy;
    }

    /** How far it is from showing this one, in degrees round; the wrong side of a picture is as good. */
    private double off(int i) {
        return Mth.wrapDegrees(2 * (yaw + 90 * i)) / 2;
    }

    private int nearest() {
        int best = -1;
        for (int i = 0; i < found.length; i++) if (!found[i] && (best < 0 || Math.abs(off(i)) < Math.abs(off(best)))) best = i;
        return best;
    }

    boolean whole() {
        for (boolean f : found) if (!f) return false;
        return found.length > 0;
    }

    /** The last picture has been looked at. */
    boolean over() {
        return whole() && stands == 0;
    }

    void tick() {
        if (!on() || found.length == 0) return;
        if (stands > 0) {
            stands--;
            return;
        }
        int i = nearest();
        if (i < 0) return;
        double off = Math.hypot(off(i), tilt);
        right = off < RIGHT ? right + 1 : 0;
        if (right < (held ? 9 : 4)) return;
        right = 0;
        found[i] = true;
        stands = STANDS;
        MceSounds.play(SoundEvents.AMETHYST_BLOCK_RESONATE, whole() ? 1.2f : 0.9f, 1);
        MceSounds.play(SoundEvents.FLINTANDSTEEL_USE, 1.3f, 0.35f);
    }

    @Override
    protected void step(float dt) {
        if (thing == null && !pictures.isEmpty()) thing = build();
        int i = nearest();
        double off = i < 0 ? 0 : Math.hypot(off(i), tilt);
        near += ((stands > 0 ? 1 : (float) Mth.clamp(1 - off / 30, 0, 1)) - near) * Math.min(1, dt * 5);
        glow += ((stands > 0 ? 1 : 0) - glow) * Math.min(1, dt * 4);
        if (held || stands > 0) return;
        yaw += fast * dt * 20;
        tilt = Mth.clamp(tilt + fastTilt * dt * 20, -TILT, TILT);
        double slower = Math.max(0, 1 - dt * 5);
        fast *= slower;
        fastTilt *= slower;
        if (i < 0 || off > PULLS) return;
        double k = Math.min(1, dt * 4); // it finds the last bit by itself
        yaw -= off(i) * k;
        tilt -= tilt * k;
    }

    // --- the picture ---

    /** From the middle of the place to the small blocks. */
    private Matrix4f put(Matrix4f m) {
        Vec3 at = hangs(), to = lamp().subtract(at);
        float size = (float) (land().number("size", 1.5) / Shade.SIZE);
        return m.translate((float) at.x, (float) at.y, (float) at.z)
                .rotateY((float) Math.atan2(to.x, to.z))
                .rotateX((float) (Math.toRadians(tilt) - Math.atan2(to.y, to.horizontalDistance())))
                .rotateY((float) Math.toRadians(yaw))
                .scale(size)
                .translate(0.5f, 0, 0.5f);
    }

    @Override
    void render(RenderLevelStageEvent e) {
        if (on() && thing != null && e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) thing.draw(put(see(e)), e.getProjectionMatrix(), false);
        super.render(e);
        if (on() && thing != null && e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) thing.draw(put(see(e)), e.getProjectionMatrix(), true);
    }

    private Vec3 candle(int i) {
        return at("candles").add(moved("candles")).add((i - (found.length - 1) / 2.0) * 0.45, 0, (i % 2) * 0.12);
    }

    @Override
    protected void things(PoseStack pose, MultiBufferSource to) {
        for (int i = 0; i < found.length; i++) BoardArt.candle(pose, to, candle(i), found[i], 1.15f + (i % 2) * 0.2f, i, clock);
        if (chalk) chalk(pose, to);
    }

    /** Somebody has drawn round the shadow once. */
    private void chalk(PoseStack pose, MultiBufferSource to) {
        int i = nearest();
        if (i < 0 || pictures.isEmpty()) return;
        boolean[][] p = Shade.shown(pictures.get(i));
        var v = to.getBuffer(RenderType.entityTranslucent(WHITE));
        for (int y = 0; y <= Shade.SIZE; y++)
            for (int x = 0; x <= Shade.SIZE; x++) {
                if (x < Shade.SIZE && in(p, y, x) != in(p, y - 1, x)) line(pose, v, x, y, x + 1, y);
                if (y < Shade.SIZE && in(p, y, x) != in(p, y, x - 1)) line(pose, v, x, y, x, y + 1);
            }
    }

    private static boolean in(boolean[][] p, int y, int x) {
        return y >= 0 && x >= 0 && y < Shade.SIZE && x < Shade.SIZE && p[y][x];
    }

    /** Where the light goes through a corner of the picture onto the wall. */
    private Vec3 wall(double x, double y) {
        Vec3 at = hangs(), from = lamp(), to = from.subtract(at);
        float size = (float) (land().number("size", 1.5) / Shade.SIZE);
        Vector3f p = new Matrix4f()
                .translate((float) at.x, (float) at.y, (float) at.z)
                .rotateY((float) Math.atan2(to.x, to.z))
                .rotateX((float) -Math.atan2(to.y, to.horizontalDistance()))
                .scale(size)
                .transformPosition(new Vector3f((float) x - Shade.SIZE / 2f, Shade.SIZE / 2f - (float) y, 0));
        Vec3 way = new Vec3(p).subtract(from);
        double back = land().number("back", -4) + 0.5 + 0.012;
        return from.add(way.scale((back - from.z) / way.z));
    }

    private void line(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer v, int x0, int y0, int x1, int y1) {
        Vec3 a = wall(x0, y0), b = wall(x1, y1);
        int seed = (x0 * 31 + y0 * 17 + x1 * 7) & 7; // pressed harder here and there
        double w = 0.008 + seed * 0.0012, dx = y0 == y1 ? 0 : w, dy = y0 == y1 ? w : 0;
        int c = (int) (Mth.clamp(70 + seed * 9, 0, 255) * (1 - 0.6 * near)) << 24 | 0xFFFFFF;
        var m = pose.last();
        Vec3[] q = {a.add(-dx, -dy, 0), b.add(-dx, -dy, 0), b.add(dx, dy, 0), a.add(dx, dy, 0)};
        boolean turned = (q[1].x - q[0].x) * (q[2].y - q[1].y) - (q[1].y - q[0].y) * (q[2].x - q[1].x) < 0;
        for (int k = 0; k < 4; k++) {
            Vec3 p = q[turned ? 3 - k : k];
            v.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(c).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.pack(4, 0)).setNormal(m, 0, 0, 1);
        }
    }

    // --- the light ---

    @Override
    protected void lamps(StoryLights lights, Vec3 o) {
        lights.faint("cold", o.add(5, 6, 7).toVector3f(), far(0x5B80EA, 1.1));
        lights.faint("warm", o.add(-3, 3, 8).toVector3f(), far(0xFFCFA0, 0.55));
        Vec3 from = lamp(), to = hangs().subtract(from).normalize();
        double alive = 0.985 + 0.015 * Math.sin(clock * 7) * Math.sin(clock * 3.1);
        int color = dev.mce.client.ui.Ui.mix(0xFF000000 | land().color("color", 0xFFC98C), 0xFFFFE2A8, glow) & 0xFFFFFF;
        Lamp l = new Lamp(color, land().number("power", 5) * (0.85 + 0.15 * near + 0.2 * glow) * alive, 40, Optional.of(land().number("cone", 26)), 0.35, 0.02, true, 0);
        if (thing != null) lights.add("shadow", o.add(from).toVector3f(), to.toVector3f(), l, thing.room(put(new Matrix4f().translation(o.toVector3f()))));
        StoryLights.Room room = room(o);
        for (int i = 0; i < found.length; i++)
            if (found[i]) lights.add("candle" + i, o.add(candle(i).add(0, 0.6, 0.15)).toVector3f(), new Lamp(0xFFB060, 0.8, 4, Optional.empty(), 0.35, 0.1, true, 0.25), room);
        for (IsleLook.Glow g : isle.glows) lights.add(g, o.add(g.at()).toVector3f(), new Lamp(g.lamp().color(), g.lamp().power() * 0.55, 4.5, Optional.empty(), 0.35, 0.1, true, g.lamp().flicker()), room);
    }

    /** For self-tests. */
    String describe() {
        return on() ? "\nshadow yaw " + Math.round(yaw) + " tilt " + Math.round(tilt) + " found " + java.util.Arrays.toString(found) : "";
    }
}
