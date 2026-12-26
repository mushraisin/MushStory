package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.MceSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The player hides (D110) and looks out. A moth sits before them, and its light is the air they have left: there is no bar.
 */
final class HideView extends PlayView {
    private static final float GOES_IN = 0.42f;

    private final PlayTools tools;
    private final HideGap gap = new HideGap();
    private final HideHint hint = new HideHint();
    private boolean inside, holds, ducks = true;
    private String kind = "";
    private Vec3 eye = Vec3.ZERO, from = Vec3.ZERO;
    private BlockPos block = BlockPos.ZERO;
    private float turn, fromYaw, fromPitch, way, seconds;
    private double breath = 8;
    /** Whoever has found the player, -1 while nobody has. */
    private int found = -1;
    /** 1 to 0: the look goes back into the head. */
    private float out;

    private Vec3 seenFrom = Vec3.ZERO;

    private float shown;
    private float air = 1, seen = 1, gasp, sway, dark;
    private CameraType was;
    private Moth moth;
    private NightSky dust;
    private long last;
    private int age;

    HideView(PlayTools tools) {
        this.tools = tools;
    }

    boolean on() {
        return inside;
    }

    String describe() {
        return inside ? "\nhide " + kind + (found >= 0 ? " found" : "") : "";
    }

    // --- news ---

    @Override
    void on(JsonObject o) {
        if (o.has("breath")) breath = o.get("breath").getAsDouble();
        if (o.has("gasp")) {
            gasp = o.get("gasp").getAsInt();
            holds = false;
            air = 0;
            MceSounds.play(SoundEvents.PLAYER_BREATH, 0.75f, 1);
        }
        if (o.has("found")) {
            found = o.get("found").getAsInt();
            shown = 0;
            holds = false;
            MceSounds.play("scare", 0.9f, 0.9f);
        }
        if (o.has("blocks")) {
            List<String> blocks = new ArrayList<>();
            o.getAsJsonArray("blocks").forEach(b -> blocks.add(b.getAsString()));
            hint.allow(blocks);
        }
        if (!o.has("inside")) return;
        boolean now = o.get("inside").getAsBoolean();
        if (now && !inside) begin(o);
        if (!now) stop();
    }

    private void begin(JsonObject o) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        inside = true;
        kind = o.get("kind").getAsString();
        eye = vec(o.getAsJsonArray("eye"));
        JsonArray b = o.getAsJsonArray("block");
        block = BlockPos.containing(vec(b));
        turn = o.get("turn").getAsFloat();
        air = seen = o.get("air").getAsFloat();
        var c = mc.gameRenderer.getMainCamera();
        from = c.getPosition();
        if (from.distanceTo(eye) > 6) from = eye;
        fromYaw = c.getYRot();
        fromPitch = c.getXRot();
        way = seconds = out = 0;
        found = -1;
        gasp = 0;
        holds = false;
        ducks = true;
        was = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        last = Util.getMillis();
        dust = new NightSky();
        dust.grain = 0.3f;
        moth = new Moth(tools, dust, sits().add(ahead().scale(0.4)).add(0, 0.5, 0));
        moth.size = 0.14f;
        moth.leave(1.1);
        if (p != null) p.setDeltaMovement(Vec3.ZERO);
        if (kind.equals("inside")) gap.of(block);
    }

    private void stop() {
        if (!inside) return;
        inside = holds = false;
        out = 1;
        found = -1;
        Minecraft.getInstance().options.setCameraType(was);
        if (moth != null) moth.gone();
        if (dust != null) dust.clear();
        moth = null;
        gap.close();
    }

    @Override
    void off(JsonObject o) {
        stop();
        hint.allow(null);
    }

    @Override
    void reset() {
        stop();
        hint.allow(null);
        out = 0;
    }

    // --- places ---

    private Vec3 ahead() {
        return Vec3.directionFromRotation(0, turn);
    }

    /** Where the moth sits: on the door before the eyes, lower and to the right. */
    private Vec3 sits() {
        Vec3 a = ahead(), right = new Vec3(-a.z, 0, a.x);
        return switch (kind) {
            case "wardrobe" -> eye.add(a.scale(0.37)).add(right.scale(0.2)).add(0, -0.13, 0);
            case "under" -> eye.add(a.scale(0.36)).add(right.scale(0.15)).add(0, -0.035, 0);
            default -> eye.add(a.scale(0.4)).add(right.scale(0.2)).add(0, -0.06, 0);
        };
    }

    // --- time ---

    @Override
    void tick(LocalPlayer p, boolean free) {
        hint.tick(p, free && !inside);
        if (!inside) return;
        age++;
        Minecraft mc = Minecraft.getInstance();
        if (found >= 0) return;
        boolean out = mc.options.keyShift.isDown();
        if (free && out && !ducks && seconds > 0.6f) {
            JsonObject o = new JsonObject();
            o.addProperty("out", true);
            send("hide", o);
        }
        ducks = out;
        if (gasp > 0) gasp--;
        boolean hold = free && gasp <= 0 && mc.options.keyJump.isDown() && (holds || air > 0.12f);
        if (hold != holds) {
            holds = hold;
            JsonObject o = new JsonObject();
            o.addProperty("hold", hold);
            send("hide", o);
            if (!hold && gasp <= 0) MceSounds.play(SoundEvents.PLAYER_BREATH, 1.1f, 0.25f);
        }
        air = (float) Mth.clamp(air + (holds ? -1 / (breath * 20) : 1 / (breath * 12)), 0, 1);
        if (holds && air < 0.4f && age % (air < 0.2f ? 9 : 14) == 0)
            MceSounds.play(SoundEvents.WARDEN_HEARTBEAT, 1.1f, 0.9f - air);
    }

    private void frame() {
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        seconds += dt;
        way = Math.min(1, way + dt / GOES_IN);
        seen += (air - seen) * Math.min(1, dt * 6);
        dark = Mth.clamp(dark + (holds ? dt * 1.6f : -dt * 2.4f), 0, 1);
        sway += dt * (holds ? 0.4f : gasp > 0 ? 6 : 1.7f);
        // the light trembles when little air is left
        float shake = seen < 0.3f ? (float) (Math.sin(seconds * 31) * Math.sin(seconds * 17)) * 0.25f : 0;
        moth.power = Mth.clamp(0.06f + 0.6f * seen + shake * seen, 0.04f, 1);
        if (found >= 0) {
            shown += dt;
            moth.power = Math.min(1.05f, 0.6f + shown * 4);
        }
        moth.step(dt, sits(), Vec3.ZERO, turn + 90, holds ? 0 : 1.5f);
    }

    @Override
    void placed(CameraPlacedEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        if (!inside) {
            if (out <= 0) return;
            long now = Util.getMillis();
            out -= Math.min(0.1f, (now - last) / 1000f) / 0.3f;
            last = now;
            float back = Mth.clamp(out, 0, 1);
            Vec3 eyes = p.getEyePosition(e.partial());
            if (out > 0 && eyes.distanceTo(seenFrom) < 4)
                e.put(eyes.lerp(seenFrom, back * back), p.getViewYRot(e.partial()), p.getViewXRot(e.partial()));
            return;
        }
        frame();
        float wide = kind.equals("wardrobe") ? 48 : 62, high = kind.equals("under") ? 8 : 26;
        var who = found < 0 ? null : p.level().getEntity(found);
        if (who != null) {
            // whoever has found them cannot be looked away from
            Vec3 to = who.getEyePosition(e.partial()).subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
            float k = Math.min(1, shown * 5), jolt = Math.max(0, 1 - shown * 1.6f) * 2.4f;
            p.setYRot(Mth.rotLerp(k, p.getYRot(), yaw) + (float) Math.sin(shown * 71) * jolt);
            p.setXRot(Mth.lerp(k, p.getXRot(), pitch) + (float) Math.cos(shown * 59) * jolt);
        }
        p.setYRot(turn + Mth.clamp(Mth.wrapDegrees(p.getYRot() - turn), -wide, wide));
        p.setXRot(Mth.clamp(p.getXRot(), -high, high));
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
        double k = way * way * (3 - 2 * way), up = Math.sin(sway) * (holds ? 0.002 : gasp > 0 ? 0.018 : 0.007);
        Vec3 at = from.lerp(eye.add(0, up, 0), k);
        seenFrom = at;
        e.put(at, Mth.rotLerp((float) k, fromYaw, p.getYRot()), Mth.lerp((float) k, fromPitch, p.getXRot()));
    }

    @Override
    void input(MovementInputUpdateEvent e) {
        if (!inside) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    // --- the picture ---

    @Override
    void world(RenderLevelStageEvent e) {
        if (!inside || moth == null) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            var to = Minecraft.getInstance().renderBuffers().bufferSource();
            moth.draw(e.getCamera().getPosition(), e.getPoseStack(), to);
            to.endBatch();
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) dust.motes(e.getCamera());
    }

    @Override
    void render(GuiGraphics g, float partial) {
        hint.render(g);
        if (!inside) return;
        LocalPlayer p = Minecraft.getInstance().player;
        // the lid goes up
        float lid = found < 0 ? way : Math.max(-0.4f, way - shown * 6);
        if (kind.equals("inside") && lid > -0.4f) gap.draw(g, Mth.wrapDegrees(p.getYRot() - turn), p.getXRot(), lid);
        edges(g, (kind.equals("under") ? 0.85f : 0.55f) * way + 0.4f * dark * (1.2f - seen));
        if (found >= 0) return;
        if (seconds > 7 && !(seconds < 14 && gasp > 0)) return;
        float alpha = Mth.clamp(Math.min(seconds - 0.5f, 7 - seconds) * 3, 0, 1);
        if (gasp > 0) alpha = 1;
        var keys = Minecraft.getInstance().options;
        dev.mce.client.ui.Keys.row(
                g,
                Minecraft.getInstance().font,
                g.guiWidth() / 2,
                g.guiHeight() - 34,
                alpha,
                List.of(
                        new dev.mce.client.ui.Keys.Does(keys.keyJump, I18n.get("mce.play.hide.hold")),
                        new dev.mce.client.ui.Keys.Does(keys.keyShift, I18n.get("mce.play.hide.out"))));
    }

    private static final net.minecraft.resources.ResourceLocation VIGNETTE =
            net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");

    /** The dark comes from the edges. */
    static void edges(GuiGraphics g, float much) {
        if (much <= 0.01f) return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ZERO,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
        g.setColor(much, much, much, 1);
        g.blit(VIGNETTE, 0, 0, -90, 0, 0, g.guiWidth(), g.guiHeight(), g.guiWidth(), g.guiHeight());
        g.setColor(1, 1, 1, 1);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
