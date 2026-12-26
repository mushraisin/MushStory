package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.data.model.Own;
import dev.mce.runtime.play.Carrier;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Being carried (D84): the wind in the ears, the rope overhead, the lean of the picture in a turn. */
public final class RideView extends PlayView {
    private List<Vec3> points = List.of();
    private boolean on, rope;
    private float lean, leanWas;
    private Wind wind;

    @Override
    void on(JsonObject o) {
        on = true;
        points = points(o, "points").stream().map(v -> v.add(0, 0.02, 0)).toList();
        rope = o.has("carrier") && o.get("carrier").getAsString().equals(Own.Ride.ROPE);
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        on = false;
        lean = leanWas = 0;
        if (wind != null) wind.over = true;
        wind = null;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        leanWas = lean;
        if (!on || !(p.getVehicle() instanceof Carrier c)) {
            lean *= 0.8f;
            return;
        }
        float turn = Mth.wrapDegrees(c.getYRot() - c.yRotO);
        lean += (Mth.clamp(turn * 1.6f, -9, 9) - lean) * 0.12f;
        if (wind == null) // the game says how to get off, which one cannot
        Minecraft.getInstance().gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
        if (wind == null) Minecraft.getInstance().getSoundManager().play(wind = new Wind(c));
    }

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        e.setRoll(e.getRoll() + Mth.lerp((float) e.getPartialTick(), leanWas, lean));
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (!on || !rope || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        MultiBufferSource.BufferSource buffers =
                Minecraft.getInstance().renderBuffers().bufferSource();
        RopeView.draw(e.getPoseStack(), buffers, e.getCamera().getPosition(), points, 0.05f);
    }

    /** A dragon is long: the eyes go farther back. */
    static void far(CalculateDetachedCameraDistanceEvent e) {
        if (e.getCamera().getEntity().getVehicle() instanceof Carrier c && c.shown() != null)
            e.setDistance(Math.max(e.getDistance(), 3.2f + c.shown().getBbWidth() * 0.6f));
    }

    /** Louder the faster it goes. */
    private static final class Wind extends AbstractTickableSoundInstance {
        private final Carrier of;
        private boolean over;

        Wind(Carrier of) {
            super(SoundEvents.ELYTRA_FLYING, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.of = of;
            looping = true;
            volume = 0.01f;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            if (over || of.isRemoved()) stop();
            double fast = Math.sqrt(of.distanceToSqr(of.xo, of.yo, of.zo));
            volume = Mth.lerp(0.1f, volume, (float) Mth.clamp(fast * 0.55, 0.02, 0.6));
            pitch = 0.8f + volume * 0.6f;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    /** Draws a carrier as the entity it looks like. */
    public static final class Look extends EntityRenderer<Carrier> {
        public Look(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        public void render(Carrier c, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            Entity s = c.shown();
            if (s == null) return;
            boolean cart = s instanceof AbstractMinecart;
            float pitch = Mth.lerp(partial, c.xRotO, c.getXRot()) * (s instanceof LivingEntity ? 0.5f : 1);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            entityRenderDispatcher.getRenderer(s).render(s, cart ? yaw + 90 : yaw, partial, pose, buffers, light);
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(Carrier c) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
