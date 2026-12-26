package dev.mce.runtime.stage;

import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.WorldData;

/** Locations have an hour and a weather of their own, and both stand still until somebody changes them (D214). */
final class StageTime extends DerivedLevelData {
    /** The weather of the game counts down; it never gets there. */
    private static final int LONG = 1_000_000;

    private long day = 6000;
    private boolean rain, thunder;

    StageTime(WorldData world, ServerLevelData of) {
        super(world, of);
    }

    @Override
    public long getDayTime() {
        return day;
    }

    @Override
    public void setDayTime(long time) {
        day = time;
    }

    @Override
    public float getDayTimeFraction() {
        return 0;
    }

    @Override
    public void setDayTimeFraction(float f) {}

    @Override
    public void setDayTimePerTick(float f) {}

    @Override
    public int getClearWeatherTime() {
        return 0;
    }

    @Override
    public int getRainTime() {
        return LONG;
    }

    @Override
    public int getThunderTime() {
        return LONG;
    }

    @Override
    public boolean isRaining() {
        return rain;
    }

    @Override
    public void setRaining(boolean on) {
        rain = on;
    }

    @Override
    public boolean isThundering() {
        return thunder;
    }

    @Override
    public void setThundering(boolean on) {
        thunder = on;
    }
}
