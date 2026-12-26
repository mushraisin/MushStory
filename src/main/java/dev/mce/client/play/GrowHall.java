package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Lamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Where the skills of the player are (D141): still water in the dark and a large glass moth, whose wings hold the memories.
 * Somebody who has turned away holds a hand out to it; little more than that hand is seen.
 */
final class GrowHall implements GrowPlace {
    private static final int ABOVE = 1500, NAME = 23;
    private static final float FOV = 40, PITCH = 7;
    /** From the middle of the place. */
    private static final Vec3 EYE = new Vec3(0.62, 1.66, 4.0), ROOT = new Vec3(-0.2, 1.52, 0.02),
            LAMP = new Vec3(-0.3, 3.6, 1.1);
    private static final double WATER = 0.16;

    private static final Lamp BEHIND = far(0x4F7BEA, 1.7), FACE = Moth.lamp(0xA9D9FF, 0.9, 1.1, 0),
            AIR = Moth.lamp(0x3FA0FF, 0.5, 4, 0.8);

    private final PlayTools tools;
    private final NightSky sky = new NightSky();
    private GrowLook next, all;
    private HeroFigure figure;
    private HallMoth moth;
    private HallWater water;
    private final HallDeep deep = new HallDeep();
    private GrowStand stand;
    private HallCards cards;
    private GrowNames names;
    private boolean wanted;
    private float veil;
    private double clock, drop = 3, sideX, sideY;
    private Vec3 middle;
    private long last;
    private int width = 640, height = 360;
    private Hand hand = new Hand();

    GrowHall(PlayTools tools) {
        this.tools = tools;
    }

    private static Lamp far(int color, double power) {
        return new Lamp(color, power, 30, Optional.empty(), 0.35, 0, false, 0);
    }

    void open(GrowLook look) {
        next = look;
        wanted = true;
    }

    /** It is seen, or the way to it or from it. */
    boolean on() {
        return moth != null;
    }

    private void make() {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        all = next;
        next = null;
        middle = new Vec3(Mth.floor(p.getX()) + 0.5, mc.level.getMaxBuildHeight() + ABOVE, Mth.floor(p.getZ()) + 0.5);
        water = new HallWater(WATER);
        Optional<ResourceLocation> none = Optional.empty();
        stand = GrowStand.of(all.figure);
        figure = new HeroFigure(tools, new HeroCard(0, Hero.ME, "", "", Optional.of(stand.pose()), none, none, null), false);
        moth = new HallMoth(all);
        moth.fill(true);
        cards = new HallCards(all);
        sky.clear();
        named();
    }

    void shut() {
        if (on()) {
            figure.gone();
            moth.close();
            water.close();
            deep.close();
            all.close();
            sky.clear();
        }
        moth = null;
        all = null;
        wanted = false;
        veil = 0;
    }

    // --- places ---

    /** In a wide window further to the right, so that the player stays at the edge. */
    private Vec3 eye() {
        return EYE.add(0.7 * (width / (double) height - 16 / 9.0), 0, 0);
    }

    private Matrix4f still() {
        return new Matrix4f()
                .perspective(FOV * Mth.DEG_TO_RAD, width / (float) height, 0.05f, 100)
                .rotateX(PITCH * Mth.DEG_TO_RAD)
                .translate(eye().toVector3f().negate());
    }

    /** Where a place of the hall is in the window while the camera rests. */
    private double[] resting(Vector3f at) {
        var v = still().transform(new org.joml.Vector4f(at, 1));
        return new double[] {(v.x / v.w + 1) / 2 * width, (1 - v.y / v.w) / 2 * height};
    }

    private int resting(double x, double y) {
        Vector3f a = new Vector3f((float) (x / width * 2 - 1), (float) (1 - y / height * 2), 1);
        Vector3f way = still().invert().transformProject(a).sub(eye().toVector3f());
        double[] d = moth.dot(eye().subtract(ROOT).toVector3f(), way, true);
        return moth.glass().here((int) Math.floor(d[0]), (int) Math.floor(d[1]));
    }

    /** The names stand along the outer edge of the wing, each where its part ends. */
    private void named() {
        Glass g = moth.glass();
        int n = all.skills();
        double[] y = new double[n];
        List<Integer> down = new ArrayList<>();
        for (int s = 0; s < n; s++) {
            double[] b = g.beside(s);
            y[s] = resting(moth.place(b[0], b[1], true).add(ROOT.toVector3f()))[1];
            down.add(s);
        }
        down.sort(Comparator.comparingDouble(s -> y[s]));
        for (int k = 0; k < 40; k++) // they push each other apart
            for (int i = 0; i < n; i++) {
                int s = down.get(i);
                if (i > 0) {
                    double close = NAME - (y[s] - y[down.get(i - 1)]);
                    if (close > 0) {
                        y[s] += close / 2;
                        y[down.get(i - 1)] -= close / 2;
                    }
                }
                y[s] = Mth.clamp(y[s], 14, height - 96);
            }
        names = new GrowNames(all, Minecraft.getInstance().font, cardX() - 10, height - 60, new GrowNames.Around() {
            @Override
            public double[] beside(int s) {
                int x = (int) (width * 0.36); // as far as the wing goes there
                for (int to = x; to < width * 0.62; to += 2)
                    for (int dy = -8; dy <= 12; dy += 5) if (resting(to, y[s] + dy) != Glass.OUT) x = to;
                return new double[] {x + 10, y[s], 1};
            }

            @Override
            public boolean taken(int x, int y) {
                return false;
            }
        });
    }

    private Vector3f way(double x, double y) {
        return tools.screen().ray(x / width, y / height).toVector3f();
    }

    @Override
    public void fit(int width, int height) {
        this.width = width;
        this.height = height;
        if (on()) named();
    }

    @Override
    public void fill(boolean once) {
        if (on() && next == null) moth.fill(once);
    }

    @Override
    public int cell(double x, double y) {
        if (!ready()) return Glass.OUT;
        double[] d = moth.dot(tools.screen().eye().subtract(root(middle)).toVector3f(), way(x, y), false);
        return moth.glass().here((int) Math.floor(d[0]), (int) Math.floor(d[1]));
    }

    private boolean ready() {
        return on() && next == null && veil < 0.6f;
    }

    @Override
    public int skill(double x, double y) {
        if (!ready() || at(x, y) != null) return -1;
        int c = cell(x, y), s = c >= Glass.EDGE ? c - Glass.EDGE : c >= 0 && c < Glass.MIDDLE ? c / 3 : -1;
        return s >= 0 ? s : names.at(x, y);
    }

    @Override
    public GrowLook.Memory at(double x, double y) {
        if (!ready()) return null;
        for (GrowLook.Memory m : cards.free()) {
            double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
            for (Vector3f v : cards.corners(m, water.high)) {
                var s = tools.screen().of(width, height, middle.add(v.x, v.y, v.z));
                x0 = Math.min(x0, s.x() + width / 2.0);
                x1 = Math.max(x1, s.x() + width / 2.0);
                y0 = Math.min(y0, s.y() + height / 2.0);
                y1 = Math.max(y1, s.y() + height / 2.0);
            }
            if (x >= x0 && x <= x1 && y >= y0 && y <= y1) return m;
        }
        return null;
    }

    @Override
    public int cardX() {
        return (int) (width * 0.71);
    }

    @Override
    public int cardY() {
        return (height - 50) / 2;
    }

    @Override
    public void scroll(int by) {
        if (on()) cards.first += by;
    }

    @Override
    public void close() {
        wanted = false;
    }

    /** The hand and what sits on it go up and down together. */
    private double breath() {
        return Math.sin(clock * 0.9) * 0.007;
    }

    private Vec3 root(Vec3 middle) {
        return middle.add(ROOT).add(0, breath(), 0);
    }

    // --- time ---

    void step() {
        long now = net.minecraft.Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        boolean dark = on() ? !wanted || next != null : wanted;
        veil = Mth.clamp(veil + (dark ? dt * 4 : -dt * 2.2f), 0, 1);
        if (veil >= 1 && dark) {
            boolean stay = wanted;
            shut();
            wanted = stay;
            veil = 1;
            if (stay && next != null) make();
        }
        if (!on()) return;
        clock += dt;
        moth.step(dt, hand.skill);
        water.step(dt);
        cards.step(dt, 8, eye().x + 0.3 + sideX, hand.held, hand.held == null ? at(hand.x, hand.y) : null);
        double k = 1 - Math.exp(-dt * 2.5);
        sideX += ((hand.x / width - 0.5) * 0.22 - sideX) * k;
        sideY += ((0.5 - hand.y / height) * 0.10 - sideY) * k;
        figure.put(middle.add(stand.feet()), stand.yaw(), stand.look(), stand.down());
        sky.dust(root(middle).add(0.45, 0.2 + 0.5 * Math.sin(clock * 0.7), -0.1), Vec3.ZERO, 5, dt);
        drop -= dt;
        if (drop > 0) return;
        drop = 3.5 + Math.random() * 5;
        water.touch(-1 + Math.random() * 4, -1.6 + Math.random() * 2.4, 1);
        MceSounds.play(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 0.7f + (float) Math.random() * 0.3f, 0.18f);
    }

    void camera(CameraPlacedEvent e) {
        if (!on()) return;
        double sway = Math.sin(clock * 0.31) * 0.02;
        e.put(middle.add(eye()).add(sideX + sway, sideY + Math.sin(clock * 0.43) * 0.012, 0), 180 + (float) sideX * 9, PITCH);
    }

    void fov(ViewportEvent.ComputeFov e) {
        if (on()) e.setFOV(FOV);
    }

    void fog(ViewportEvent.RenderFog e) {
        if (on()) NightSky.clear(e);
    }

    // --- drawing ---

    void veil(GuiGraphics g) {
        if (veil > 0.004) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF000000 | Tint.NIGHT_MENU_DARK.now(), veil));
    }

    @Override
    public float draw(GuiGraphics g, Hand hand, float dt, float age) {
        this.hand = hand;
        veil(g);
        if (!on() || next != null) return 0;
        float alpha = Mth.clamp(1 - veil * 1.6f, 0, 1);
        if (alpha < 0.05f) return 0;
        Vec3 root = root(middle);
        var at = tools.screen().of(width, height, root);
        double block = at.y() - tools.screen().of(width, height, root.add(0, 1, 0)).y();
        moth.body(g, at.x() + width / 2.0, at.y() + height / 2.0, block, alpha);
        double[] rest = resting(ROOT.toVector3f());
        names.follow(at.x() + width / 2.0 - rest[0], at.y() + height / 2.0 - rest[1]);
        for (int s = 0; s < all.skills(); s++) names.draw(g, s, s == hand.skill, alpha);
        if (!cards.more()) return alpha;
        var font = Minecraft.getInstance().font;
        String s = (cards.first + 1) + " - " + (cards.first + cards.shown()) + " / "
                + all.free().size();
        dev.mce.client.ui.Game.words(
                g, font, s, width - 12 - Ui.ink(font, s), height - 14, Ui.text(0xFF9DB2DA, alpha));
        return alpha;
    }

    void render(RenderLevelStageEvent e) {
        if (!on()) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) NightSky.empty();
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) things(e);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) sky.motes(e.getCamera());
    }

    private void things(RenderLevelStageEvent e) {
        Vec3 o = middle.subtract(e.getCamera().getPosition());
        var to = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = e.getPoseStack();
        Matrix4f see = e.getModelViewMatrix(), projection = e.getProjectionMatrix();
        Vec3 feet = o.add(stand.feet()).add(0, breath(), 0);
        float large = stand.large();
        pose.pushPose();
        pose.translate(feet.x, feet.y, feet.z);
        pose.scale(large, large, large);
        figure.draw(middle.add(stand.feet()), pose, to, LightTexture.pack(0, 0));
        to.endBatch();
        pose.popPose();
        cards.draw(new Matrix4f().translation(o.toVector3f()), water.high);
        Vector3f root = root(o).toVector3f();
        lamps(o, root);
        Matrix4f look = new Matrix4f(see), lens = new Matrix4f(projection), there = new Matrix4f(lens).mul(look);
        tools.lights().then(lit -> { // the glass shines by itself: the lamps do not touch it
            var main = Minecraft.getInstance().getMainRenderTarget();
            deep.draw(main, there, o, moth.stain(root), LAMP, ROOT.add(0.3, 0.25, 0), clock);
            water.mirror(main, look, o, s -> moth.draw(s, lens, root));
            water.draw(lit, there, o, moth.stain(root), LAMP, deep.texture());
            moth.draw(look, lens, root);
        });
    }

    private void lamps(Vec3 o, Vector3f root) {
        var lights = tools.lights();
        lights.night(9, 10); // one light on somebody in the dark: it may be strong
        Vector3f up = new Vector3f(0, 1, 0);
        double glow = 4 + 0.35 * Math.sin(clock * 0.9) + 0.2 * Math.sin(clock * 2.3); // it breathes with the wings
        lights.add("behind", o.add(-3, 5, -4).toVector3f(), up, BEHIND);
        lights.add("hand", root(o).add(-0.2, 0.22, 0.95).toVector3f(), up, Moth.lamp(0xA9D9FF, glow, 2.6, 0));
        lights.add("face", root(o).add(-0.38, 0.36, 0.1).toVector3f(), up, FACE);
        lights.add("air", new Vector3f(root).add(0.1f, 0, 0), up, AIR);
        Vector3f lamp = o.add(LAMP).toVector3f();
        Vector3f way = new Vector3f(root).add(0.5f, 0.12f, 0).sub(lamp).normalize();
        var glass = new Lamp(0xFFFFFF, 1.4, 12, Optional.of(76.0), 0.25, 3, false, 0);
        lights.add("glass", lamp, way, glass, moth.stain(root));
    }
}
