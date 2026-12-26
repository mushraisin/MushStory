package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Hour;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;

/** How late it is in the picture of a camp (D104): the night of the story, or the real day that goes by (D177). */
final class CampTime {
    /** How long the night is seen, and the rest of a day, in seconds. */
    private static final double ASLEEP = 6.5, WAITS = 5.6;

    double hour = 22, until = 7;
    /** They sit in the light of the day. */
    boolean day;
    /** The time of the world when the camp began, or when its evening came. */
    private long real;

    private double asleep, waited;

    void told(JsonObject o) {
        hour = o.has("hour") ? o.get("hour").getAsDouble() : 22;
        until = o.has("until") ? o.get("until").getAsDouble() : 7;
        // the morning after a night here is no day to wait through
        boolean now = asleep == 0 && o.get("day").getAsBoolean();
        if (day && !now) real += rest(); // the evening has come for the whole world
        if (!now) waited = 0;
        day = now;
    }

    void begin(ClientLevel level) {
        real = level.getDayTime();
        asleep = waited = 0;
    }

    /** The world has its own time again. */
    void end(ClientLevel level) {
        if (level != null && asleep == 0) level.setDayTime(real);
        asleep = waited = 0;
        day = false;
    }

    private long rest() {
        return Math.floorMod(Hour.ticks(hour) - real, 24000L);
    }

    void step(double dt, boolean sleeps, boolean waits, ClientLevel level) {
        if (sleeps) asleep += dt;
        if (waits) waited += dt;
        if (day) {
            level.setDayTime(real + Math.round(rest() * gone()));
            return;
        }
        long from = Hour.ticks(hour), all = Math.floorMod(Hour.ticks(until) - from, 24000L);
        level.setDayTime(real - Math.floorMod(real, 24000L) + from + Math.round(all * slept()));
    }

    /** How much of the night is over, slow at both ends. */
    double slept() {
        return smooth(asleep / ASLEEP);
    }

    /** How much of the day they have waited is over. */
    double gone() {
        return smooth(waited / WAITS);
    }

    private static double smooth(double t) {
        double k = Mth.clamp(t, 0, 1);
        return k * k * (3 - 2 * k);
    }

    boolean dreams() {
        return asleep > 0;
    }

    /** The end of the night is near. */
    boolean dawn() {
        return asleep > ASLEEP * 0.58;
    }
}
