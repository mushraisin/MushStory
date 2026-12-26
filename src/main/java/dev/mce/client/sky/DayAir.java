package dev.mce.client.sky;

import dev.mce.client.look.Tint;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The colours of the sky at this hour, in this weather and over this land (D198). All of them are {@link Tint}s, so the
 * author has them in the editor.
 *
 * @param sun the way to it, below the ground at night
 * @param bright, shade what the sun and what a shadow makes of the land, 1 leaves it
 * @param dawn how much of it is morning or evening
 */
record DayAir(
        int low,
        int middle,
        int high,
        int glow,
        int cloud,
        int dim,
        Vector3f sun,
        Vector3f bright,
        Vector3f shade,
        Vector3f beam,
        float stars,
        float clouds,
        float mist,
        float day,
        float dawn) {

    private static final float TILT = 0.42f;

    static DayAir of(ClientLevel level, Vec3 eye, float partial, double clouds, double shadows, double glare) {
        float a = level.getTimeOfDay(partial) * Mth.TWO_PI, up = Mth.cos(a);
        // a little to the south, so that also walls to the north and the south have a side in the light
        Vector3f sun = new Vector3f(-Mth.sin(a), up * Mth.cos(TILT), up * Mth.sin(TILT));
        float day = smooth(0.06f, 0.46f, up), night = smooth(0.02f, -0.24f, up), dawn = 1 - day - night;
        float rain = level.getRainLevel(partial), storm = level.getThunderLevel(partial);
        // what the land here makes of the sky, beside that of a plain
        Vec3 own = level.getSkyColor(eye, partial), plain = new Vec3(0.471, 0.655, 1.0);
        float bare = day * (1 - rain);
        int low = mix3(Tint.SKY_DAY_LOW, Tint.SKY_DAWN_LOW, Tint.SKY_NIGHT_LOW, day, dawn);
        int middle = mix3(Tint.SKY_DAY_MIDDLE, Tint.SKY_DAWN_MIDDLE, Tint.SKY_NIGHT_MIDDLE, day, dawn);
        int high = mix3(Tint.SKY_DAY_HIGH, Tint.SKY_DAWN_HIGH, Tint.SKY_NIGHT_HIGH, day, dawn);
        int cloud = mix3(Tint.SKY_DAY_CLOUD, Tint.SKY_DAWN_CLOUD, Tint.SKY_NIGHT_CLOUD, day, dawn);
        int dim = mix3(Tint.SKY_DAY_SHADE, Tint.SKY_DAWN_SHADE, Tint.SKY_NIGHT_SHADE, day, dawn);
        middle = land(middle, own, plain, bare * 0.8f);
        high = land(high, own, plain, bare * 0.8f);
        float light = (0.10f + 0.90f * day + 0.45f * dawn) * (1 - 0.45f * storm), wet = rain * 0.92f;
        if (level.getSkyFlashTime() > 0) light = Math.max(light, 0.95f); // a flash of lightning
        low = mix(low, dark(Tint.SKY_RAIN_LOW.now(), light), wet);
        middle = mix(middle, dark(Tint.SKY_RAIN_MIDDLE.now(), light), wet);
        high = mix(high, dark(Tint.SKY_RAIN_HIGH.now(), light), wet);
        cloud = mix(cloud, dark(Tint.SKY_RAIN_CLOUD.now(), light), wet);
        dim = mix(dim, dark(Tint.SKY_RAIN_SHADE.now(), light), wet);
        int glow = dark(mix(Tint.SKY_SUN.now(), Tint.SKY_DAWN_GLOW.now(), dawn), (0.42f * day + 1.15f * dawn + 0.10f * night) * (1 - rain));
        // the clouds are never the same two days long
        double t = (level.getDayTime() + partial) / 24000.0;
        float other = (float) (0.10 * Math.sin(t * 5.1) + 0.08 * Math.sin(t * 2.3 + 1.7));
        float much = clouds <= 0 ? 0 : (float) Mth.lerp(rain, Mth.clamp(clouds + other * clouds * 2, 0.02, 1), Math.max(clouds, 0.95));
        float k = (float) shadows * (1 - 0.92f * rain) * Math.max(smooth(0.03f, 0.22f, up), 0.45f * smooth(0.10f, 0.35f, -up));
        Vector3f warm = new Vector3f(1.24f, 1.19f, 1.08f).lerp(new Vector3f(1.42f, 1.12f, 0.80f), dawn);
        if (up < 0) warm.set(1.02f, 1.04f, 1.10f);
        return new DayAir(
                low,
                middle,
                high,
                glow,
                cloud,
                dim,
                sun,
                new Vector3f(1).lerp(warm, k),
                new Vector3f(1).lerp(new Vector3f(0.36f, 0.45f, 0.64f), k),
                rgb(mix(Tint.SKY_SUN.now(), Tint.SKY_DAWN_GLOW.now(), dawn * 0.8f))
                        .mul((float) glare * (1 - rain) * smooth(-0.06f, 0.05f, up)),
                night * (1 - rain),
                much,
                rain,
                day,
                dawn);
    }

    static Vector3f rgb(int c) {
        return new Vector3f((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
    }

    static float smooth(float from, float to, float x) {
        float t = Mth.clamp((x - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    static int mix(int a, int b, float k) {
        int out = 0;
        for (int i = 0; i < 24; i += 8) out |= Mth.clamp(Math.round(Mth.lerp(k, a >> i & 255, b >> i & 255)), 0, 255) << i;
        return out;
    }

    private static int dark(int c, float k) {
        return k <= 1 ? mix(0, c, k) : mix(c, 0xFFFFFF, Math.min(1, (k - 1) * 0.3f));
    }

    private static int mix3(Tint day, Tint dawn, Tint night, float d, float w) {
        float rest = d + w <= 0 ? 0 : w / (d + w);
        return mix(night.now(), mix(day.now(), dawn.now(), rest), d + w);
    }

    private static int land(int c, Vec3 own, Vec3 plain, float k) {
        double most = Math.max(own.x, Math.max(own.y, own.z));
        if (most < 0.05) return c;
        int r = tone(c >> 16 & 255, own.x / most / plain.x, k), g = tone(c >> 8 & 255, own.y / most / plain.y, k);
        return r << 16 | g << 8 | tone(c & 255, own.z / most / plain.z, k);
    }

    private static int tone(int c, double by, float k) {
        return (int) Math.clamp(c * Mth.lerp(k, 1, Math.clamp(by, 0.6, 1.7)), 0, 255);
    }
}
