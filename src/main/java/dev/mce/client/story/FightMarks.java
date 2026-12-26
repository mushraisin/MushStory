package dev.mce.client.story;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.fight.Zone;
import dev.mce.runtime.net.FightPayloads;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Where a blow comes, drawn on the ground (D79): it fills up, and when it is full it hits. */
public final class FightMarks {
    static final int RED = 0xFFE03A26;
    private static final int AROUND = 48, DEEP = 6, FADE = 6;
    private static final float LINE = 0.07f, UP = 0.03f;

    private static final class Item {
        final Zone zone;
        final int ticks;
        /** The height of the ground, so it lies on steps as well: [across][outwards]. */
        final float[][] ground;

        int age;

        Item(Zone zone, int ticks, Level level) {
            this.zone = zone;
            this.ticks = ticks;
            ground = new float[AROUND + 1][DEEP + 1];
            for (int i = 0; i <= AROUND; i++)
                for (int j = 0; j <= DEEP; j++) {
                    Vec3 p = at(i / (float) AROUND, j / (float) DEEP);
                    ground[i][j] = (float) height(level, p.x, zone.pos().y, p.z);
                }
        }

        /** A place of the zone: {@code a} goes across it, {@code r} outwards, both 0..1. */
        Vec3 at(float a, float r) {
            if (zone.shape() == Zone.Shape.LANE) {
                double yaw = Math.toRadians(zone.yaw()), side = (a * 2 - 1) * zone.size(), on = r * zone.length();
                return zone.pos()
                        .add(-Math.sin(yaw) * on + Math.cos(yaw) * side, 0, Math.cos(yaw) * on + Math.sin(yaw) * side);
            }
            double turn = zone.shape() == Zone.Shape.ARC ? zone.yaw() + (a * 2 - 1) * Zone.ARC : a * 360;
            double yaw = Math.toRadians(turn), far = r * zone.size();
            return zone.pos().add(-Math.sin(yaw) * far, 0, Math.cos(yaw) * far);
        }

        float y(float a, float r) {
            float x = a * AROUND, y = r * DEEP;
            int i = Math.min((int) x, AROUND - 1), j = Math.min((int) y, DEEP - 1);
            // the higher one: a mark may float over an edge but is never under the ground
            return Math.max(Math.max(ground[i][j], ground[i + 1][j]), Math.max(ground[i][j + 1], ground[i + 1][j + 1]));
        }
    }

    private final List<Item> items = new ArrayList<>();

    public void on(FightPayloads.Mark m) {
        Level level = Minecraft.getInstance().level;
        if (m.ticks() == 0 || level == null) items.clear();
        else items.add(new Item(m.zone(), m.ticks(), level));
    }

    public void reset() {
        items.clear();
    }

    public void tick() {
        if (Minecraft.getInstance().isPaused()) return;
        items.forEach(i -> i.age++);
        items.removeIf(i -> i.age > i.ticks + FADE);
    }

    private static double height(Level level, double x, double y, double z) {
        BlockPos.MutableBlockPos b = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy >= -2; dy--) {
            b.set(Mth.floor(x), Mth.floor(y + 0.01) + dy, Mth.floor(z));
            var shape = level.getBlockState(b).getCollisionShape(level, b);
            if (!shape.isEmpty()) {
                double top = b.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                if (top < y + 1.6) return top;
            }
        }
        return y;
    }

    public void onRender(RenderLevelStageEvent e) {
        if (items.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Vec3 eye = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(-eye.x, -eye.y, -eye.z);
        MultiBufferSource.BufferSource buffers =
                Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType type = RenderType.debugQuads();
        VertexConsumer to = buffers.getBuffer(type);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Item i : items) draw(new Pen(to, pose.last(), i), i.age + partial);
        buffers.endBatch(type);
        pose.popPose();
    }

    private record Pen(VertexConsumer to, PoseStack.Pose pose, Item item) {
        void quad(float a0, float a1, float r0, float r1, int in, int out) {
            float y = item.y((a0 + a1) / 2, (Math.min(r0, 1) + Math.min(r1, 1)) / 2) + UP;
            dot(a0, r0, y, in);
            dot(a1, r0, y, in);
            dot(a1, r1, y, out);
            dot(a0, r1, y, out);
        }

        private void dot(float a, float r, float y, int color) {
            Vec3 p = item.at(a, r);
            to.addVertex(pose, (float) p.x, y, (float) p.z).setColor(color);
        }

        void band(float r0, float r1, int in, int out) {
            for (int i = 0; i < AROUND; i++) quad(i / (float) AROUND, (i + 1f) / AROUND, r0, r1, in, out);
        }
    }

    private static void draw(Pen pen, float t) {
        Item i = pen.item;
        Zone z = i.zone;
        float part = Mth.clamp(t / i.ticks, 0, 1), over = Mth.clamp((t - i.ticks) / FADE, 0, 1);
        float alpha = Math.min(1, t / 3) * (1 - over);
        int red = Ui.mix(RED, 0xFFFFFFFF, over > 0 ? 0.5f : 0);
        boolean lane = z.shape() == Zone.Shape.LANE;
        float deep = lane ? z.length() : z.size();
        if (z.shape() == Zone.Shape.RING) {
            float far = Math.min(part, 1), wide = 1.1f / deep;
            alpha *= 1 - part * 0.4f;
            pen.band(Math.max(0, far - wide * 1.6f), far, Ui.fade(red, 0), Ui.fade(red, alpha * 0.75f));
            pen.band(far, far + LINE * 1.5f / deep, Ui.fade(0xFFFFE2C0, alpha), Ui.fade(0xFFFFE2C0, alpha));
            return;
        }
        for (int j = 0; j < DEEP; j++) { // the whole place, a little brighter to the edge
            float r0 = j / (float) DEEP, r1 = (j + 1f) / DEEP;
            pen.band(r0, r1, Ui.fade(red, alpha * (0.10f + 0.12f * r0)), Ui.fade(red, alpha * (0.10f + 0.12f * r1)));
            float full = Math.min(r1, part);
            if (full > r0) pen.band(r0, full, Ui.fade(red, alpha * 0.32f), Ui.fade(red, alpha * 0.32f));
        }
        int line = Ui.fade(Ui.mix(red, 0xFFFFFFFF, 0.25f), alpha * 0.95f);
        pen.band(1 - LINE / deep, 1, line, line);
        pen.band(Math.max(0, part - LINE / deep), part, line, line);
        if (z.shape() == Zone.Shape.DISC) return;
        float side = lane ? LINE / (2 * z.size()) : 0.012f; // both sides and, of a lane, the near end
        for (int j = 0; j < DEEP; j++) {
            float r0 = j / (float) DEEP, r1 = (j + 1f) / DEEP;
            pen.quad(0, side, r0, r1, line, line);
            pen.quad(1 - side, 1, r0, r1, line, line);
        }
        if (lane) pen.band(0, LINE / deep, line, line);
    }
}
