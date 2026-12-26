package dev.mce.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * What a sound looks like on the scale of a scene (D186): how loud it is, how long, and where its beat falls, so
 * shots can change right on it.
 *
 * @param ticks how long it is
 * @param loud 0..1, {@link #FINE} numbers for each tick
 * @param bpm beats in a minute, 0 when there is no clear beat
 * @param beats their moments in ticks
 */
record SoundWave(double ticks, float[] loud, double bpm, List<Double> beats) {
    static final int FINE = 2;
    static final SoundWave NONE = new SoundWave(0, new float[0], 0, List.of());
    /** Pieces of sound in a second for which it is asked whether something begins. */
    private static final int RATE = 100;

    /** @param sound one channel, -1..1 */
    static SoundWave of(float[] sound, float rate) {
        if (sound.length == 0) return NONE;
        double ticks = sound.length / rate * 20;
        float[] loud = new float[(int) Math.ceil(ticks * FINE)];
        double most = 1e-4;
        for (int i = 0; i < loud.length; i++) {
            int a = (int) (i * rate / 20 / FINE), b = Math.min(sound.length, (int) ((i + 1) * rate / 20 / FINE));
            double sum = 0;
            for (int k = a; k < b; k++) sum += sound[k] * sound[k];
            loud[i] = (float) Math.sqrt(sum / Math.max(1, b - a));
            most = Math.max(most, loud[i]);
        }
        for (int i = 0; i < loud.length; i++) loud[i] = (float) Math.pow(loud[i] / most, 0.8);
        if (ticks < 80) return new SoundWave(ticks, loud, 0, List.of());
        double[] starts = starts(sound, rate);
        double gap = gap(starts);
        if (gap <= 0) return new SoundWave(ticks, loud, 0, List.of());
        return new SoundWave(ticks, loud, 60.0 * RATE / gap, beats(starts, gap));
    }

    /** How strongly something begins at each moment: the low, the middle and the high part are heard apart. */
    private static double[] starts(float[] sound, float rate) {
        int n = (int) (sound.length / rate * RATE);
        double[] out = new double[n], was = new double[3];
        double low = 0, mid = 0, kLow = 1 - Math.exp(-2 * Math.PI * 150 / rate), kMid = 1 - Math.exp(-2 * Math.PI * 2500 / rate);
        for (int i = 0; i < n; i++) {
            double[] sum = new double[3];
            int a = (int) (i * rate / RATE), b = Math.min(sound.length, (int) ((i + 1) * rate / RATE));
            for (int k = a; k < b; k++) {
                low += kLow * (sound[k] - low);
                mid += kMid * (sound[k] - mid);
                double m = mid - low, h = sound[k] - mid;
                sum[0] += low * low;
                sum[1] += m * m;
                sum[2] += h * h;
            }
            for (int j = 0; j < 3; j++) {
                double now = Math.log(1 + 1000 * sum[j] / Math.max(1, b - a));
                if (i > 0) out[i] += Math.max(0, now - was[j] - 0.15) * (j == 0 ? 1.5 : 1);
                was[j] = now;
            }
        }
        // what stands out from its surroundings
        double[] sums = new double[n + 1];
        for (int i = 0; i < n; i++) sums[i + 1] = sums[i] + out[i];
        double all = 0;
        double[] clear = new double[n];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - RATE / 2), b = Math.min(n, i + RATE / 2);
            clear[i] = Math.max(0, out[i] - (sums[b] - sums[a]) / (b - a));
            all += clear[i] * clear[i];
        }
        double scale = Math.sqrt(all / Math.max(1, n));
        if (scale > 1e-6) for (int i = 0; i < n; i++) clear[i] /= scale;
        return clear;
    }

    /** From one beat to the next in pieces, or 0 when nothing repeats. */
    private static double gap(double[] starts) {
        int least = RATE * 60 / 190, most = RATE * 60 / 55;
        if (starts.length < most * 4) return 0;
        double[] same = new double[most * 2 + 2];
        for (int lag = 0; lag < same.length; lag++) {
            for (int i = lag; i < starts.length; i++) same[lag] += starts[i] * starts[i - lag];
            same[lag] /= starts.length - lag;
        }
        int best = 0;
        double high = 0;
        for (int lag = least; lag <= most; lag++) {
            // the beat people would nod to is near 110 in a minute; every second one is heard as well
            double far = Math.log(lag / (RATE * 60 / 110.0)) / Math.log(2), like = Math.exp(-0.5 * far * far / 0.8);
            double v = (same[lag] + 0.5 * Math.max(same[2 * lag], Math.max(same[2 * lag - 1], same[2 * lag + 1]))) * like;
            if (v <= high) continue;
            high = v;
            best = lag;
        }
        if (best == 0 || same[best] < 0.12 * same[0]) return 0;
        double a = same[best - 1], b = same[best], c = same[best + 1], bend = a - 2 * b + c;
        return best + (bend < 0 ? Math.clamp(0.5 * (a - c) / bend, -0.5, 0.5) : 0);
    }

    /** The row of beats that hits the most beginnings and stays even. */
    private static List<Double> beats(double[] starts, double gap) {
        int n = starts.length;
        double[] score = new double[n];
        int[] from = new int[n];
        for (int i = 0; i < n; i++) {
            from[i] = -1;
            double best = 0;
            for (int k = Math.max(0, (int) (i - gap * 1.8)); k <= i - gap * 0.55; k++) {
                double off = Math.log((i - k) / gap), v = score[k] - 60 * off * off;
                if (v <= best) continue;
                best = v;
                from[i] = k;
            }
            score[i] = starts[i] + best;
        }
        int at = n - 1;
        for (int i = (int) Math.max(0, n - gap * 1.5); i < n; i++) if (score[i] > score[at]) at = i;
        List<Double> out = new ArrayList<>();
        for (; at >= 0; at = from[at]) out.addFirst(at * 20.0 / RATE);
        return List.copyOf(out);
    }
}
