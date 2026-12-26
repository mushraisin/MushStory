package dev.mce.editor;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/** The waves of the sounds a scene plays (D186); each is read once, in the background. */
final class SoundWaves {
    private static final int LONGEST = 900; // seconds
    private static final Map<String, CompletableFuture<SoundWave>> ALL = new HashMap<>();

    private SoundWaves() {}

    /** Null while it is being read. */
    static SoundWave of(String id) {
        return ALL.computeIfAbsent(id, SoundWaves::read).getNow(null);
    }

    static SoundWave of(JsonObject key) {
        SoundWave w = of(SceneClip.text(key, "sound"));
        return w == null ? SoundWave.NONE : w;
    }

    private static CompletableFuture<SoundWave> read(String id) {
        ResourceLocation at = ResourceLocation.tryParse(id);
        var mc = Minecraft.getInstance();
        var found = at == null || mc == null ? null : mc.getSoundManager().getSoundEvent(at);
        Sound sound = found == null ? SoundManager.EMPTY_SOUND : found.getSound(RandomSource.create(1));
        if (sound == SoundManager.EMPTY_SOUND) return CompletableFuture.completedFuture(SoundWave.NONE);
        return new SoundBufferLibrary(mc.getResourceManager())
                .getStream(sound.getPath(), false)
                .thenApplyAsync(SoundWaves::wave, Util.nonCriticalIoPool())
                .exceptionally(e -> SoundWave.NONE);
    }

    /** One channel with a quarter of the numbers is enough to look at. */
    private static SoundWave wave(AudioStream stream) {
        try (stream) {
            var f = stream.getFormat();
            int channels = f.getChannels(), skip = f.getSampleRate() > 30000 ? 4 : 1, step = channels * skip;
            float[] all = new float[1 << 16];
            int n = 0, held = 0;
            float sum = 0;
            while (n < LONGEST * f.getSampleRate() / skip) {
                ByteBuffer b = stream.read(1 << 16).order(ByteOrder.LITTLE_ENDIAN);
                if (!b.hasRemaining()) break;
                while (b.remaining() >= 2) {
                    sum += b.getShort() / 32768f;
                    if (++held < step) continue;
                    if (n == all.length) all = java.util.Arrays.copyOf(all, n * 2);
                    all[n++] = sum / step;
                    sum = held = 0;
                }
            }
            return SoundWave.of(java.util.Arrays.copyOf(all, n), f.getSampleRate() / skip);
        } catch (IOException e) {
            return SoundWave.NONE;
        }
    }

    // --- a sound in a scene ---

    static boolean sound(JsonObject key) {
        return key.has("sound") && !key.has("action");
    }

    private static double pitch(JsonObject key) {
        return key.has("pitch") ? Math.max(0.5, key.get("pitch").getAsDouble()) : 1;
    }

    /** When a sound is over, as far as that is known already. */
    static int till(JsonObject key) {
        int t = Shots.time(key), rest = rest(key);
        if (key.has("ticks")) return t + (rest > 0 ? Math.min(rest, SceneKeys.number(key, "ticks")) : SceneKeys.number(key, "ticks"));
        return t + rest;
    }

    /** How long it would go on without an end of its own. */
    static int rest(JsonObject key) {
        return (int) Math.max(0, (of(key).ticks() - SceneKeys.number(key, "from")) / pitch(key));
    }

    /** What is heard at a moment of the scene, 0..1. */
    static float loud(JsonObject key, SoundWave w, double time) {
        int i = (int) (((time - Shots.time(key)) * pitch(key) + SceneKeys.number(key, "from")) * SoundWave.FINE);
        return i < 0 || i >= w.loud().length ? 0 : w.loud()[i];
    }

    /** The beats of one sound in the time of the scene. */
    static List<Double> beats(JsonObject key) {
        List<Double> out = new ArrayList<>();
        int from = Shots.time(key), till = till(key);
        for (double b : of(key).beats()) {
            double t = from + (b - SceneKeys.number(key, "from")) / pitch(key);
            if (t >= from && t < till) out.add(t);
        }
        return out;
    }

    /** The beats of all music that is not pulled itself, for other keys to stick to. */
    static List<Integer> beats(JsonObject scene, Picks picks) {
        List<Integer> out = new ArrayList<>();
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (var e : SceneKeys.keys(scene, t)) {
                JsonObject k = e.getAsJsonObject();
                if (sound(k) && !CutRows.muted(SceneKeys.track(scene, t)) && !picks.has(k))
                    for (double b : beats(k)) out.add((int) Math.round(b));
            }
        return out;
    }

    /** The end of a sound is pulled: it stops there, or goes on to its own end. */
    static void till(JsonObject key, int time) {
        int ticks = Math.max(2, time - Shots.time(key)), rest = rest(key);
        if (rest > 0 && ticks >= rest) key.remove("ticks");
        else key.addProperty("ticks", ticks);
    }

    /** The beginning is pulled: what is heard stays at its moment, more or less of it is left out before. */
    static int from(JsonObject key, int time) {
        int was = Shots.time(key), from = SceneKeys.number(key, "from"), end = till(key);
        int t = Math.clamp(time, Math.max(0, was - (int) (from / pitch(key))), Math.max(was, end - 2));
        int now = (int) Math.max(0, Math.round(from + (t - was) * pitch(key)));
        SoundLine.begin(key, t - was);
        if (now == 0) key.remove("from");
        else key.addProperty("from", now);
        if (key.has("ticks")) key.addProperty("ticks", Math.max(2, end - t));
        return t;
    }
}
