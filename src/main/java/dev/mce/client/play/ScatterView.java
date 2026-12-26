package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.ui.Cuboids;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.play.FragmentBlock;
import dev.mce.runtime.play.Fragments;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Fragments that lie in the world (D168): the crack in them glows, and they rise a little to who comes near. */
final class ScatterView extends PlayView {
    private static final double SEEN = 48, FEELS = 4.5;
    private static final Lamp LIGHT = new Lamp(0xCFE9DE, 0.75, 2.8, Optional.empty(), 0.35, 0.3, false, 0);

    /** One place where some lie. */
    private record Piece(Vec3 at, int worth) {}

    private record Heap(String level, List<Piece> pieces) {}

    private final PlayTools tools;
    private final Map<String, Heap> all = new HashMap<>();
    /** Those an author has laid out by hand, told anew for every picture. */
    private final List<Piece> laid = new ArrayList<>();
    private final List<Piece> now = new ArrayList<>();

    /** How far each has turned: now and a tick ago. */
    private final Map<Integer, float[]> turns = new HashMap<>();

    private int age;

    ScatterView(PlayTools tools) {
        this.tools = tools;
    }

    /** What a block of them shows is drawn here with the rest. */
    BlockEntityRenderer<FragmentBlock.Lying> blocks() {
        return (l, partial, pose, buffers, light, overlay) -> {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p.isCreative() || !l.taken(p)) laid.add(new Piece(Vec3.atBottomCenterOf(l.getBlockPos()), l.count()));
        };
    }

    @Override
    void on(JsonObject o) {
        List<Vec3> at = points(o, "at");
        List<Piece> pieces = new ArrayList<>();
        for (int i = 0; i < at.size(); i++)
            pieces.add(new Piece(at.get(i), o.getAsJsonArray("worth").get(i).getAsInt()));
        all.put(name(o), new Heap(o.get("level").getAsString(), pieces));
    }

    private static String name(JsonObject o) {
        return o.has("name") ? o.get("name").getAsString() : o.has("id") ? o.get("id").getAsString() : "fragments";
    }

    @Override
    void off(JsonObject o) {
        all.remove(name(o));
    }

    @Override
    void reset() {
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        if (turns.size() > 400) turns.clear();
        for (Piece k : now) {
            float[] t = turns.computeIfAbsent(seed(k), s -> new float[2]);
            t[0] = t[1];
            t[1] += rise(k, p.position()) * 1.6f; // the angle itself grows, else every step would throw it round
        }
    }

    @Override
    void world(RenderLevelStageEvent e) {
        boolean solid = e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (!solid && e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = e.getCamera().getPosition();
        if (solid) {
            String here = mc.level.dimension().location().toString();
            now.clear();
            now.addAll(laid);
            laid.clear();
            all.values().stream().filter(h -> h.level.equals(here)).forEach(h -> now.addAll(h.pieces));
            now.removeIf(k -> k.at.distanceTo(eye) > SEEN);
        }
        if (now.isEmpty()) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false), time = age + partial;
        Vec3 who = mc.player.getPosition(partial);
        var buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = e.getPoseStack();
        if (solid) {
            for (Piece k : now) draw(k, pose, buffers, eye, time, rise(k, who));
            buffers.endBatch();
            return;
        }
        for (Piece k : now) glint(k, new BeamLight(pose, buffers.getBuffer(Cuboids.shine()), eye, time), time, rise(k, who));
        buffers.endBatch(Cuboids.shine());
        if (mc.player.isCreative()) {
            for (Piece k : now)
                if (k.worth > 1 && k.at.distanceTo(eye) < 12) words(k, pose, buffers, eye, e, rise(k, who));
            buffers.endBatch();
        }
    }

    private static float rise(Piece k, Vec3 who) {
        return (float) Mth.smoothstep(Mth.clamp((float) (FEELS - k.at.distanceTo(who)) / 3, 0, 1));
    }

    private static int seed(Piece k) {
        return BlockPos.containing(k.at.scale(8)).hashCode();
    }

    /** Where the middle of one is. */
    private static Vec3 up(Piece k, float time, float rise) {
        float beat = Mth.sin(time * 0.07f + seed(k) % 7);
        return k.at.add(0, 0.13 + rise * (0.3 + 0.05 * beat), 0);
    }

    private void draw(Piece k, PoseStack pose, MultiBufferSource buffers, Vec3 eye, float time, float rise) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 at = up(k, time, rise);
        int seed = seed(k), light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at));
        // light of blocks is yellow: what it glows with itself is that of the sky
        light = LightTexture.pack(LightTexture.block(light), Math.max(11, LightTexture.sky(light)));
        tools.lights().add("fragment" + seed, at.add(0, 0.12, 0).subtract(eye).toVector3f(), new org.joml.Vector3f(0, 1, 0), LIGHT);
        float[] t = turns.getOrDefault(seed, new float[2]);
        float turned = Mth.lerp(time - age, t[0], t[1]);
        int many = k.worth >= 8 ? 3 : k.worth >= 3 ? 2 : 1;
        for (int i = 0; i < many; i++) {
            float turn = seed % 360 + i * 137, lean = 62 - 40 * rise + i * 9;
            pose.pushPose();
            pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
            pose.mulPose(Axis.YP.rotationDegrees(turn + turned));
            if (i > 0) pose.translate(0.17, 0.02 * i, 0.05);
            pose.mulPose(Axis.XP.rotationDegrees(lean));
            float size = 0.42f + 0.1f * rise;
            pose.scale(size, size, size);
            stack(new ItemStack(Fragments.item()), pose, buffers, light);
            pose.popPose();
        }
    }

    static void stack(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemRenderer()
                .renderStatic(s, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, 0);
    }

    /** A spark in the crack now and then, and motes that go up from it. */
    private static void glint(Piece k, BeamLight l, float time, float rise) {
        Vec3 at = up(k, time, rise);
        int seed = Math.abs(seed(k) % 1000);
        float spark = Math.max(0, Mth.sin(time * 0.06f + seed));
        float now = (float) Math.pow(spark, 14); // the thing itself must stay to be seen
        if (now > 0.03f) l.star(at.add(0.05, 0.12 + 0.05 * rise, 0), 1.2f + 0.8f * now, 0xBFF0E4, 0.6f * now);
        for (int i = 0; i < 5; i++) {
            float own = Mth.frac(seed * 0.37f + i * 0.618f), t = Mth.frac(time * 0.012f * (0.7f + own * 0.6f) + own);
            Vec3 on = new Vec3(Math.cos(own * 40 + t * 2), 0, Math.sin(own * 40 + t * 2)).scale(0.1 + 0.16 * own);
            l.mote(at.add(on).add(0, t * (0.7 + 0.5 * own), 0), 0.55f, 0xDDF6EC, Mth.sin(t * Mth.PI) * 0.8f);
        }
    }

    /** Who builds sees how many lie here. */
    private static void words(Piece k, PoseStack pose, MultiBufferSource buffers, Vec3 eye, RenderLevelStageEvent e, float rise) {
        Font font = Minecraft.getInstance().font;
        String s = String.valueOf(k.worth);
        pose.pushPose();
        pose.translate(k.at.x - eye.x, k.at.y - eye.y + 0.62 + 0.25 * rise, k.at.z - eye.z);
        pose.mulPose(e.getCamera().rotation());
        pose.scale(0.02f, -0.02f, 0.02f);
        font.drawInBatch(
                s, -font.width(s) / 2f, 0, 0xFFF4F1E4, true, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
