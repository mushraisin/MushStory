package dev.mce.client.play;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Makes the picture of a map beside the game, so that nothing stands still meanwhile (D139). */
public final class ChartLater {
    private final ChartStage stage;
    private final boolean mist;
    private boolean busy, gone;
    private Runnable next;

    public ChartLater(ChartStage stage, String look) {
        this.stage = stage;
        mist = look.equals("mist");
    }

    public boolean busy() {
        return busy;
    }

    /** @param shown called when it is there, with the land that was shown before or null */
    public void show(Supplier<ChartLand> of, Consumer<ChartLand> shown) {
        if (busy) { // the newest goes last
            next = () -> show(of, shown);
            return;
        }
        busy = true;
        CompletableFuture.supplyAsync(
                        () -> {
                            ChartLand land = of.get();
                            return new Done(
                                    land, mist ? ChartMist.make(land, java.util.List.of(), middle(land)) : null);
                        },
                        Util.backgroundExecutor())
                .whenCompleteAsync((d, wrong) -> done(d, shown), Minecraft.getInstance());
    }

    private void done(Done d, Consumer<ChartLand> shown) {
        busy = false;
        Runnable then = next;
        next = null;
        if (gone) {
            if (d != null && d.mist != null) d.mist.close();
            return;
        }
        if (d != null) put(d, shown);
        if (then != null) then.run();
    }

    private void put(Done d, Consumer<ChartLand> shown) {
        ChartLand was = stage.land;
        if (d.mist != null) stage.show(d.land, d.mist);
        else stage.show(d.land, java.util.List.of(), middle(d.land));
        shown.accept(was);
    }

    public static Vec3 middle(ChartLand land) {
        return new Vec3(land.cells / 2.0, 0, land.cells / 2.0);
    }

    public void gone() {
        gone = true;
        stage.gone();
    }

    private record Done(ChartLand land, ChartMist.Made mist) {}
}
