package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.shaders.FogShape;
import dev.mce.client.SkyEvent;
import dev.mce.client.mixin.SectionsMixin;
import dev.mce.runtime.timeline.Heavens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** A corridor without an end (D114): the far end is in the dark, and nothing is seen of it moving back. */
final class CorridorView extends PlayView {
    private Vec3 origin, way, right;
    private double length, wide, tall;
    private int room = -1;
    private boolean last, dark, moved;

    @Override
    void on(JsonObject o) {
        if (!o.has("origin")) return;
        origin = vec(o.getAsJsonArray("origin"));
        Direction d = Direction.from2DDataValue(o.get("way").getAsInt());
        way = Vec3.atLowerCornerOf(d.getNormal());
        right = Vec3.atLowerCornerOf(d.getClockWise().getNormal());
        length = o.get("long").getAsDouble();
        wide = o.get("wide").getAsDouble();
        tall = o.get("tall").getAsDouble();
        int now = o.get("room").getAsInt();
        moved |= now != room;
        room = now;
        last = o.get("last").getAsBoolean();
        dark = o.get("dark").getAsBoolean();
    }

    @Override
    void off(JsonObject o) {
        if (o.has("origin")) reset();
    }

    @Override
    void reset() {
        origin = null;
        room = -1;
    }

    String describe() {
        return origin == null ? "" : "\ncorridor room " + room + (last ? " last" : "");
    }

    /** The changed blocks are drawn in the frame in which the player is moved, not some frames later. */
    @Override
    void world(RenderLevelStageEvent e) {
        if (!moved || origin == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        moved = false;
        Minecraft mc = Minecraft.getInstance();
        var area = ((SectionsMixin) mc.levelRenderer).mce$sections();
        var build = mc.levelRenderer.getSectionRenderDispatcher();
        if (area == null || build == null) return;
        mc.level.getLightEngine().runLightUpdates();
        AABB box = new AABB(
                        origin.subtract(way.scale(length + 1))
                                .add(right.scale(wide / 2 + 1))
                                .add(0, -1, 0),
                        origin.add(way.scale(2 * length + 1))
                                .subtract(right.scale(wide / 2 + 1))
                                .add(0, tall + 1, 0))
                .inflate(0.5);
        RenderRegionCache cache = new RenderRegionCache();
        for (var s : area.sections) {
            if (!s.isDirty()
                    || !new AABB(s.getOrigin()).expandTowards(15, 15, 15).intersects(box)) continue;
            build.rebuildSectionSync(s, cache);
            s.setNotDirty();
        }
        build.uploadAllPendingUploads();
    }

    // --- the dark ---

    /** 0 to 1: how much of the far end is lost. */
    private double much(Vec3 eye) {
        if (origin == null || !dark) return 0;
        Vec3 d = eye.subtract(origin);
        double x = d.dot(way) / length, side = Math.abs(d.dot(right));
        if (side > wide / 2 + 0.5 || d.y < -1 || d.y > tall + 1 || x < -1 || x > 2) return 0;
        double all = 1;
        if (room == 0) all = Math.min(all, x / 0.6); // the world is still seen behind
        if (last) all = Math.min(all, (0.8 - x) / 0.6);
        return Mth.smoothstep(Mth.clamp(all, 0, 1));
    }

    @Override
    void fog(ViewportEvent.RenderFog e) {
        double much = much(e.getCamera().getPosition());
        if (much <= 0.01) return;
        float far = (float) Math.min(e.getFarPlaneDistance(), length * 0.95 / much);
        e.setNearPlaneDistance((float) Mth.lerp(much, e.getNearPlaneDistance(), far * 0.3f));
        e.setFarPlaneDistance(far);
        e.setFogShape(FogShape.SPHERE);
        e.setCanceled(true);
    }

    @Override
    void haze(SkyEvent.Haze e) {
        double much = much(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        if (much <= 0.01) return;
        e.air = new Heavens.Air(1, 0, 0, 0, 0, 0xFFFFFF, 0, 0, length * 0.95 / much, 0, 0);
        e.much = (float) much;
    }

    @Override
    void fogColor(ViewportEvent.ComputeFogColor e) {
        float light = 1 - (float) much(e.getCamera().getPosition());
        if (light > 0.99f) return;
        e.setRed(e.getRed() * light);
        e.setGreen(e.getGreen() * light);
        e.setBlue(e.getBlue() * light);
    }
}
