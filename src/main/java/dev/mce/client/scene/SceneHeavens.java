package dev.mce.client.scene;

import dev.mce.client.SkyEvent;
import dev.mce.client.sky.LandPicture;
import dev.mce.client.sky.SkyPainter;
import dev.mce.client.sky.SkyStage;
import dev.mce.runtime.timeline.Heavens;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The sky of the scene that is seen now: its colours, the lands in it, its haze and its light (D186). */
public final class SceneHeavens {
    /** @param much how far it has come in: one that stands in the world does so slowly */
    record Now(ScenePlayback scene, double time, float much) {
        Heavens heavens() {
            return scene.timeline.extras().heavens;
        }
    }

    /** Ticks the sky of a scene waits after it for one that stands in the world, and in which it goes when none comes. */
    private static final float WAITS = 24, GOES = 40;

    private Now left;
    private long leftAt;

    private final ClientScenes scenes;
    private final AlwaysPlaying always;

    SceneHeavens(ClientScenes scenes, AlwaysPlaying always) {
        this.scenes = scenes;
        this.always = always;
    }

    /** The scene to look at; null for none with a sky of its own. */
    private Now now(float partial) {
        if (!scenes.showing()) return after(always.sky(partial), partial);
        ScenePlayback s = scenes.current().orElseThrow();
        left = null;
        if (s.timeline.extras().heavens.isEmpty()) return always.sky(partial); // as the world is there
        Now now = new Now(s, s.time(partial), 1);
        if (s.instance >= 0) left = now;
        leftAt = ticks();
        return now;
    }

    /** When a scene is over the usual sky must not flash up before the next one. */
    private Now after(Now stands, float partial) {
        if (left == null) return stands;
        float age = ticks() - leftAt + partial;
        if (stands != null) {
            if (stands.much >= 1 || age < 0) left = null;
            return new Now(stands.scene, stands.time, 1); // the picture is cut here anyway
        }
        if (age < 0 || age >= WAITS + GOES) left = null;
        return left == null ? null : new Now(left.scene, left.time + age, Math.min(1, 1 - (age - WAITS) / GOES));
    }

    private static long ticks() {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    /** The player has left the world. */
    public void reset() {
        left = null;
    }

    public void listen(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, RenderLevelStageEvent.class, SkyStage::stage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderLevelStageEvent.class, SkyStage::solid);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, SkyEvent.Paint.class, e -> onPaint(e.view));
        NeoForge.EVENT_BUS.addListener(SkyEvent.Haze.class, this::onHaze);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFogColor.class, this::onFogColor);
        NeoForge.EVENT_BUS.addListener(SkyEvent.Light.class, this::onLight);
        NeoForge.EVENT_BUS.addListener(SkyEvent.Clouds.class, this::onClouds);
        modBus.addListener(RegisterShadersEvent.class, PieceMesh::register);
        modBus.addListener(RegisterShadersEvent.class, Swell::register);
        modBus.addListener(
                RegisterClientReloadListenersEvent.class,
                e -> e.registerReloadListener((ResourceManagerReloadListener) x -> LandPicture.forget()));
    }

    private Heavens.Air air(float partial) {
        Now now = now(partial);
        return now == null ? null : now.heavens().air(now.time).orElse(null);
    }

    private float much(float partial, Heavens.Air a) {
        Now now = now(partial);
        return a == null || now == null ? 0 : (float) a.much() * now.much;
    }

    private void onPaint(RenderLevelStageEvent e) {
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Now now = now(partial);
        if (now == null) return;
        Heavens.Air air = now.heavens().air(now.time).orElse(null);
        List<Heavens.Ball> balls = now.heavens().balls(now.time);
        if (air == null && balls.isEmpty()) return;
        Vec3 at = e.getCamera().getPosition();
        var frame = now.scene.frame;
        SkyPainter.draw(
                new SkyPainter.Eye(
                        e.getModelViewMatrix(),
                        e.getProjectionMatrix(),
                        new Vec3(at.x - frame.x(), at.y - frame.y(), at.z - frame.z()).toVector3f(),
                        frame.yaw(),
                        (float) (now.time % 72000)),
                air,
                balls,
                now.much,
                usualClouds(partial));
    }

    private static int usualClouds(float partial) {
        var level = Minecraft.getInstance().level;
        if (level == null || Float.isNaN(level.effects().getCloudHeight())) return -1;
        Vec3 c = level.getCloudColor(partial);
        return (int) (c.x * 255) << 16 | (int) (c.y * 255) << 8 | (int) (c.z * 255);
    }

    private void onHaze(SkyEvent.Haze e) {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Heavens.Air a = air(partial);
        if (a == null) return;
        e.air = a;
        e.much = much(partial, a);
        e.yaw = now(partial).scene.frame.yaw();
    }

    /** Where the game ends the land it goes over into the horizon. */
    private void onFogColor(ViewportEvent.ComputeFogColor e) {
        float partial = (float) e.getPartialTick();
        Heavens.Air a = air(partial);
        float much = much(partial, a);
        if (much <= 0) return;
        e.setRed(Mth.lerp(much, e.getRed(), (a.low() >> 16 & 255) / 255f));
        e.setGreen(Mth.lerp(much, e.getGreen(), (a.low() >> 8 & 255) / 255f));
        e.setBlue(Mth.lerp(much, e.getBlue(), (a.low() & 255) / 255f));
    }

    private void onLight(SkyEvent.Light e) {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Heavens.Air a = air(partial);
        e.much = much(partial, a);
        if (e.much > 0) e.color.set((a.light() >> 16 & 255) / 255f, (a.light() >> 8 & 255) / 255f, (a.light() & 255) / 255f);
    }

    private void onClouds(SkyEvent.Clouds e) {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Now now = now(partial);
        if (now == null) return;
        boolean land = now.much > 0.5f && !now.heavens().balls(now.time).isEmpty();
        if (land || much(partial, air(partial)) > 0.5f) e.hidden = true;
    }
}
