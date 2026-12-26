package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Horror;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** A face out of nothing (D95): a moment of darkness, then it rushes into the eyes, then darkness again. */
final class ScareView extends PlayView {
    /** Dark before it, how long it rushes, when it is gone; in ticks. */
    private static final float BEFORE = 4, RUSH = 5, GONE = 17;

    private final PlayTools tools;
    private HeroFigure who;
    private boolean dark;
    private float power;
    private int age = Horror.Scare.LONG;

    ScareView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        reset();
        dark = !o.has("npc");
        power = o.has("power") ? o.get("power").getAsFloat() : 0.8f;
        JsonObject h = new JsonObject();
        h.addProperty("hero", dark ? Hero.ME : o.get("npc").getAsString());
        h.addProperty("doing", o.has("anim") ? o.get("anim").getAsString() : "mce:scare");
        who = new HeroFigure(tools, HeroCard.of(h, 0, tools.text()));
        age = 0;
        if (!o.has("sound")) MceSounds.play("scare", 1, 0.35f + 0.65f * power);
        else
            MceSounds.play(
                    SoundEvent.createVariableRangeEvent(
                            ResourceLocation.parse(o.get("sound").getAsString())),
                    1,
                    0.35f + 0.65f * power);
    }

    boolean on() {
        return who != null;
    }

    @Override
    void off(JsonObject o) {}

    @Override
    void reset() {
        if (who != null) who.gone();
        who = null;
        age = Horror.Scare.LONG;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (who != null && ++age > GONE + 6) reset();
    }

    private boolean there(float now) {
        return who != null && now >= BEFORE && now < GONE;
    }

    @Override
    void world(RenderLevelStageEvent e) {
        float now = age + e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !there(now)) return;
        var cam = e.getCamera();
        Vec3 eye = cam.getPosition(), way = new Vec3(cam.getLookVector()), left = new Vec3(cam.getLeftVector());
        float t = Mth.clamp((now - BEFORE) / RUSH, 0, 1), near = 1 - (1 - t) * (1 - t);
        double far = Mth.lerp(near, 3.4, 0.95), jump = near * power * 0.05;
        Vec3 head = eye.add(way.scale(far))
                .add(left.scale(Mth.sin(now * 5.1f) * jump))
                .add(0, Mth.cos(now * 6.3f) * jump, 0);
        double tall = who.body.getEyeHeight();
        float yaw = (float) Math.toDegrees(Mth.atan2(way.x, -way.z));
        who.put(head.subtract(0, tall, 0), yaw, yaw + Mth.sin(now * 4) * 7 * power, 0);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        who.draw(eye, e.getPoseStack(), buffers, dark ? LightTexture.pack(1, 0) : LightTexture.pack(10, 0));
        buffers.endBatch();
        if (!dark) return;
        Ghosts.pair(
                buffers.getBuffer(RenderType.debugQuads()),
                e.getPoseStack(),
                cam,
                head.subtract(way.scale(0.42)),
                0.1f,
                0xFFFFFF,
                1);
        buffers.endBatch(RenderType.debugQuads());
    }

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        float now = age + (float) e.getPartialTick();
        if (who == null || now < BEFORE) return;
        float s = power * 2.2f * Mth.clamp((GONE + 6 - now) / 12, 0, 1);
        e.setPitch(e.getPitch() + s * Mth.sin(now * 3.1f));
        e.setYaw(e.getYaw() + s * Mth.sin(now * 2.3f + 1));
        e.setRoll(e.getRoll() + s * 1.4f * Mth.sin(now * 2.7f + 2));
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (who == null) return;
        float now = age + partial;
        float before = now < BEFORE ? Math.min(1, now / 1.5f) : 1 - Mth.clamp((now - BEFORE) / 2, 0, 1);
        float after = now < GONE ? 0 : 1 - Mth.clamp((now - GONE - 1) / 5, 0, 1);
        float a = Math.max(before, after);
        if (a > 0.01f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF000000, a));
    }
}
