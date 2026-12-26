package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.mce.client.look.Tint;
import dev.mce.client.sky.SkyStage;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Stars;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The constellations over a camp and the sparks that rise from its fire (D104). */
final class CampSky {
    private static final int[] EMBERS = {0xFFD27A, 0xFF9A3C, 0xE8602A};
    private static final int MOST = 140;

    /** One of them on the sky. */
    static final class Sign {
        final Stars stars;
        Vec3 middle = Vec3.ZERO;
        /** From one step of the grid to the next, in blocks. */
        float step;
        /** How much of it is seen, how much the player looks at it, and how new its last star is; 0 to 1. */
        float there, near, fresh;

        int lit;
        final Random random;

        Sign(Stars stars) {
            this.stars = stars;
            random = new Random(stars.hashCode());
        }

        Vector3f at(int i, Vec3 eye, Vector3f left, Vector3f up) {
            Stars.Star s = stars.stars().get(i);
            float half = (Stars.GRID - 1) / 2f;
            return middle.subtract(eye)
                    .toVector3f()
                    .add(new Vector3f(left).mul((half - s.x()) * step))
                    .add(new Vector3f(up).mul((half - s.y()) * step));
        }

        /** In the world, for a spark that flies there. */
        Vec3 place(int i, Camera c) {
            return new Vec3(at(i, Vec3.ZERO, c.getLeftVector(), c.getUpVector()));
        }
    }

    private static final class Spark {
        Vec3 at, go;
        float age, life, size;
        int color;
    }


    /** Which way, how large, how bright; a third of them is in a band across the sky. */
    private record Far(Vector3f way, float size, float bright, float shift, int color) {}

    private final List<Far> all = far();
    private final List<Spark> sparks = new ArrayList<>();
    private final Random random = new Random();
    private float due;

    private static List<Far> far() {
        Random r = new Random(77);
        List<Far> out = new ArrayList<>();
        int[] tints = {0xBFD6F4, 0xBFD6F4, 0xFFE9C8, 0x9CC0FF};
        for (int i = 0; i < 1500; i++) {
            float thin = i < 800 ? 0.16f : 1;
            Vector3f way =
                    new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian() * thin, (float) r.nextGaussian());
            if (way.length() < 0.05f) continue;
            way.normalize().rotateZ(0.95f).rotateY(0.5f);
            boolean large = i % 13 == 0;
            out.add(new Far(
                    way,
                    large ? 0.0036f : thin < 1 ? 0.0014f : 0.0019f,
                    (0.2f + r.nextFloat() * 0.5f) * (thin < 1 ? 0.75f : 1) + (large ? 0.25f : 0),
                    r.nextFloat() * 6,
                    tints[r.nextInt(tints.length)]));
        }
        return out;
    }

    /**
     * A deeper night than the one of the game, over it.
     *
     * @param much how dark it is, 0 to 1
     * @param turned how far the sky has gone round, in radians
     */
    void night(Camera camera, Matrix4f see, float much, float turned) {
        if (much < 0.01f) return;
        RenderSystem.getModelViewStack().pushMatrix().set(see);
        RenderSystem.applyModelViewMatrix();
        BufferBuilder b = NightSky.begin(false);
        SkyStage.open();
        int rows = 14, round = 24;
        for (int i = 0; i < rows; i++)
            for (int k = 0; k < round; k++) {
                dome(b, i, k, rows, round, much);
                dome(b, i, k + 1, rows, round, much);
                dome(b, i + 1, k + 1, rows, round, much);
                dome(b, i + 1, k, rows, round, much);
            }
        Vector3f left = camera.getLeftVector(), up = camera.getUpVector();
        double t = net.minecraft.Util.getMillis() % 1_000_000 / 1000.0;
        for (Far s : all) {
            Vector3f way = new Vector3f(s.way).rotateZ(turned);
            if (way.y < -0.05f) continue;
            float low = Mth.clamp((way.y + 0.05f) * 5, 0, 1);
            float a = much * low * s.bright * (0.8f + 0.2f * (float) Math.sin(t * 1.3 + s.shift));
            NightSky.quad(b, way.mul(60), left, up, s.size * 60, argb(a, s.color));
        }
        NightSky.end(b);
        SkyStage.close();
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void dome(BufferBuilder b, int row, int k, int rows, int round, float much) {
        double high = Math.toRadians(-8 + 98.0 * row / rows), a = Math.PI * 2 * k / round;
        float x = (float) (Math.cos(high) * Math.cos(a)), z = (float) (Math.cos(high) * Math.sin(a));
        float part = row / (float) rows, glow = (1 - part) * (1 - part) * 0.62f;
        int c = Ui.mix(0xFF000000 | Tint.CAMP_HIGH.now(), 0xFF000000 | Tint.CAMP_LOW.now(), (1 - part) * (1 - part)) & 0xFFFFFF;
        b.addVertex(x * 70, (float) Math.sin(high) * 70, z * 70).setColor(argb(much * (0.34f + glow), c));
    }

    void clear() {
        sparks.clear();
    }

    /** @param rate sparks in a second */
    void step(float dt, Vec3 fire, float rate) {
        due = Math.min(8, due + rate * dt);
        while (due >= 1) {
            due--;
            add(
                    fire.add(
                            random.nextGaussian() * 0.12,
                            0.45 + random.nextFloat() * 0.3,
                            random.nextGaussian() * 0.12),
                    new Vec3(
                            random.nextGaussian() * 0.13,
                            0.75 + random.nextFloat() * 0.7,
                            random.nextGaussian() * 0.13),
                    1.6f + random.nextFloat() * 1.8f,
                    EMBERS[random.nextInt(EMBERS.length)]);
        }
        for (Spark s : sparks) {
            s.age += dt;
            s.go = s.go.add(random.nextGaussian() * dt * 0.9, 0, random.nextGaussian() * dt * 0.9);
            s.at = s.at.add(s.go.scale(dt));
        }
        sparks.removeIf(s -> s.age > s.life);
    }

    void add(Vec3 at, Vec3 go, float life, int color) {
        if (sparks.size() >= MOST) return;
        Spark s = new Spark();
        s.at = at;
        s.go = go;
        s.life = life;
        s.size = 0.011f + random.nextInt(3) * 0.005f;
        s.color = color;
        sparks.add(s);
    }

    /** What the one leaves behind that flies up to a new star. */
    void trail(Vec3 at) {
        for (int i = 0; i < 2; i++)
            add(
                    at.add(random.nextGaussian() * 0.03, random.nextGaussian() * 0.03, random.nextGaussian() * 0.03),
                    new Vec3(random.nextGaussian() * 0.12, -0.15, random.nextGaussian() * 0.12),
                    0.6f + random.nextFloat() * 0.5f,
                    i == 0 ? Tint.CAMP_FRESH.now() : Tint.CAMP_FRESH_CORE.now());
    }

    void draw(Camera c, List<Sign> signs, Vec3 flying, double clock) {
        Vector3f left = c.getLeftVector(), up = c.getUpVector();
        Vec3 eye = c.getPosition();
        BufferBuilder b = NightSky.begin(true);
        for (Sign s : signs) sign(b, s, eye, left, up, clock);
        for (Spark s : sparks) {
            float k = s.age / s.life, a = Math.min(1, (1 - k) * 1.6f) * Math.min(1, s.age * 8);
            Vec3 p = s.at.subtract(eye);
            if (p.lengthSqr() > 0.8)
                NightSky.quad(b, p.toVector3f(), left, up, s.size * (1.2f - k * 0.5f), argb(a, s.color));
        }
        if (flying != null) star(b, flying.subtract(eye).toVector3f(), left, up, 0.05f, 1, Tint.CAMP_FRESH.now(), Tint.CAMP_FRESH_CORE.now());
        NightSky.end(b);
    }

    private static int argb(float a, int rgb) {
        return (int) (Mth.clamp(a, 0, 1) * 255) << 24 | rgb;
    }

    private void sign(BufferBuilder b, Sign s, Vec3 eye, Vector3f left, Vector3f up, double clock) {
        if (s.there < 0.01f) return;
        for (Stars.Line l : s.stars.lines()) {
            boolean on = l.a() < s.lit && l.b() < s.lit;
            float a = s.there * (on ? 0.42f + 0.45f * s.near : 0.16f * s.near);
            line(
                    b,
                    s.at(l.a(), eye, left, up),
                    s.at(l.b(), eye, left, up),
                    eye,
                    s.step * 0.10f,
                    argb(a, on ? Tint.CAMP_STAR.now() : Tint.CAMP_FAR.now()));
        }
        s.random.setSeed(s.stars.hashCode());
        for (int i = 0; i < s.stars.stars().size(); i++) {
            float shift = s.random.nextFloat() * 6, blink = 0.86f + 0.14f * (float) Math.sin(clock * 1.7 + shift);
            Vector3f at = s.at(i, eye, left, up);
            boolean on = i < s.lit;
            float fresh = i == s.lit - 1 ? s.fresh : 0;
            if (on)
                star(
                        b,
                        at,
                        left,
                        up,
                        s.step * (0.40f + 0.12f * s.near + 0.4f * fresh),
                        s.there * (0.72f + 0.28f * s.near) * blink,
                        fresh > 0.3f ? Tint.CAMP_FRESH.now() : Tint.CAMP_STAR.now(),
                        fresh > 0.3f ? Tint.CAMP_FRESH_CORE.now() : Tint.CAMP_STAR_CORE.now());
            else NightSky.quad(b, at, left, up, s.step * 0.15f, argb(s.there * (0.24f + 0.4f * s.near), Tint.CAMP_FAR.now()));
        }
    }

    /** A cross of squares with a glow in steps, as a star of the game would be. */
    private static void star(
            BufferBuilder b, Vector3f at, Vector3f left, Vector3f up, float r, float a, int glow, int core) {
        for (int i = 4; i >= 2; i--) {
            NightSky.quad(b, at, left, up, r * i * 0.95f, argb(a * 0.075f, glow));
            NightSky.quad(b, at, left, up, r * i * 0.62f, argb(a * 0.10f, glow));
        }
        float w = r * 0.5f;
        NightSky.quad(b, at, left, up, w, argb(a, core));
        for (int i = 0; i < 4; i++) {
            Vector3f to = new Vector3f(i < 2 ? left : up)
                    .mul(i % 2 == 0 ? w * 2 : -w * 2)
                    .add(at);
            NightSky.quad(b, to, left, up, w, argb(a * 0.62f, core));
        }
    }

    private static void line(BufferBuilder b, Vector3f from, Vector3f to, Vec3 eye, float wide, int argb) {
        Vector3f way = new Vector3f(to).sub(from);
        float cut = Math.min(0.4f, wide * 6 / Math.max(0.001f, way.length()));
        Vector3f a = new Vector3f(way).mul(cut).add(from),
                z = new Vector3f(way).mul(1 - cut).add(from);
        Vector3f side = new Vector3f(way).cross(a).normalize().mul(wide);
        b.addVertex(a.x - side.x, a.y - side.y, a.z - side.z).setColor(argb);
        b.addVertex(z.x - side.x, z.y - side.y, z.z - side.z).setColor(argb);
        b.addVertex(z.x + side.x, z.y + side.y, z.z + side.z).setColor(argb);
        b.addVertex(a.x + side.x, a.y + side.y, a.z + side.z).setColor(argb);
    }
}
