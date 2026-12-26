package dev.mce.runtime.play;

import dev.mce.data.model.Own;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;

/** The air of a diver lasts as long as the story says. */
public final class AirRun extends OwnRun<Own.Air> {
    /** What the game itself gives. */
    private static final double USUAL = 15;

    private double due;

    AirRun(Own.Air what) {
        super(what);
    }

    public void onBreathe(LivingBreatheEvent e) {
        if (e.canBreathe()) return;
        due += e.getConsumeAirAmount() * USUAL / what.seconds();
        int now = (int) due;
        due -= now;
        e.setConsumeAirAmount(now);
    }
}
