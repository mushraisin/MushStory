package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.SkyEvent;
import dev.mce.client.WorldDrawnEvent;
import dev.mce.client.light.StoryLights;
import dev.mce.client.light.WorldLamps;
import dev.mce.client.sky.DaySky;
import dev.mce.client.sky.Hues;
import dev.mce.client.sky.SkyStage;
import dev.mce.data.model.Action;
import dev.mce.data.model.Show;
import java.util.function.BooleanSupplier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The sky, the clouds, the light of the sun and of the lamps of the world, as the story wants them (D198). */
final class OutdoorsView extends PlayView {
    private final DaySky sky = new DaySky();
    private final WorldLamps lamps = new WorldLamps();
    private final Hues hues = new Hues();
    private final BooleanSupplier skyToo, lampsToo;
    private Show.Outdoors what;

    /** @param skyToo, lampsToo what the player has allowed on this computer */
    OutdoorsView(IEventBus bus, StoryLights lights, BooleanSupplier skyToo, BooleanSupplier lampsToo) {
        this.skyToo = skyToo;
        this.lampsToo = lampsToo;
        bus.addListener(EventPriority.HIGHEST, RenderLevelStageEvent.class, sky::stage);
        bus.addListener(RenderLevelStageEvent.class, e -> lamps.render(e, lights));
        bus.addListener(EventPriority.HIGH, ViewportEvent.ComputeFogColor.class, sky::fogColor);
        bus.addListener(EventPriority.LOW, SkyEvent.Light.class, sky::light);
        bus.addListener(SkyEvent.Light.class, e -> e.soft = lamps.soft());
        bus.addListener(SkyEvent.Clouds.class, e -> e.hidden |= sky.instead());
        bus.addListener(EventPriority.HIGHEST, WorldDrawnEvent.class, e -> hues.draw()); // a scene lays its filters over it
        bus.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private void tick() {
        Show.Outdoors o = what;
        boolean on = o != null && o.on();
        sky.wish(on && skyToo.getAsBoolean() ? new DaySky.Wish(o.sky(), o.clouds(), o.shadows(), o.glare(), o.water()) : null);
        hues.wish(on && skyToo.getAsBoolean() ? o.hue() : null);
        lamps.much(on && lampsToo.getAsBoolean() && !SkyStage.packed() ? o.lamps() : 0, on ? o.soft() : 0);
        sky.tick();
        lamps.tick();
    }

    @Override
    void on(JsonObject o) {
        Action.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(a -> what = (Show.Outdoors) a);
    }

    @Override
    void off(JsonObject o) {
        what = null;
    }

    @Override
    void reset() {
        what = null;
    }
}
