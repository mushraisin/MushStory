package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The ropes players hang on, their own and those of others. */
final class RopeView extends PlayView {
    private static final class Rope {
        Vec3 to;
        int age;
    }

    private final Map<Integer, Rope> all = new HashMap<>();

    @Override
    void on(JsonObject o) {
        Rope r = new Rope();
        r.to = vec(o.getAsJsonArray("to"));
        all.put(o.get("entity").getAsInt(), r);
    }

    @Override
    void off(JsonObject o) {
        if (o.has("entity")) all.remove(o.get("entity").getAsInt());
    }

    @Override
    void reset() {
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        for (Iterator<Map.Entry<Integer, Rope>> i = all.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            e.getValue().age++;
            if (p.level().getEntity(e.getKey()) == null) i.remove();
        }
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (all.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        all.forEach((id, r) -> {
            Entity who = mc.level.getEntity(id);
            if (who == null) return;
            boolean eyes = who == mc.player && mc.options.getCameraType() == CameraType.FIRST_PERSON;
            Vec3 side = Vec3.directionFromRotation(0, who.getViewYRot(partial) + 90);
            Vec3 from = eyes
                    ? who.getEyePosition(partial).add(side.scale(0.18)).add(0, -0.35, 0)
                    : who.getPosition(partial).add(0, 2, 0);
            float out = Mth.clamp((r.age + partial) / Math.max(1, (float) from.distanceTo(r.to) / 5), 0, 1);
            Vec3 end = from.lerp(r.to, out);
            double sag = (1 - out) * 0.9 + 0.04;
            Vec3[] line = new Vec3[17];
            for (int i = 0; i < line.length; i++) {
                double t = i / (line.length - 1.0);
                line[i] = from.lerp(end, t).add(0, -Math.sin(Math.PI * t) * sag, 0);
            }
            draw(e.getPoseStack(), buffers, e.getCamera().getPosition(), List.of(line), 0.035f);
        });
    }

    /** A rope through points: two bands across each other, darker and lighter by turns. */
    static void draw(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 eye, List<Vec3> line, float half) {
        if (line.size() < 2) return;
        var level = Minecraft.getInstance().level;
        VertexConsumer c = buffers.getBuffer(RenderType.leash());
        for (int band = 0; band < 2; band++) { // there and back, for it is one strip
            for (int k = 0; k < line.size(); k++) {
                int i = band == 0 ? k : line.size() - 1 - k;
                Vec3 at = line.get(i), next = line.get(Math.min(line.size() - 1, i + 1));
                Vec3 way = next.subtract(line.get(Math.max(0, i - 1))).normalize();
                Vec3 across = way.cross(Math.abs(way.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0))
                        .normalize();
                if (band == 1) across = across.cross(way).normalize();
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(at));
                float dark = i % 2 == 0 ? 1 : 0.78f;
                put(c, pose, at.subtract(eye).add(across.scale(half)), dark, light);
                put(c, pose, at.subtract(eye).subtract(across.scale(half)), dark, light);
            }
        }
        buffers.endBatch(RenderType.leash());
    }

    private static void put(VertexConsumer c, PoseStack pose, Vec3 v, float k, int light) {
        c.addVertex(pose.last().pose(), (float) v.x, (float) v.y, (float) v.z)
                .setColor(0.62f * k, 0.47f * k, 0.3f * k, 1)
                .setLight(light);
    }
}
