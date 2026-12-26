package dev.mce.client.scene;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.SoundLevelEvent;
import dev.mce.client.sound.StoryTone;
import dev.mce.runtime.net.KitPayloads;
import java.util.function.BooleanSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The player feels the own heart, in a scene and out of it (D72). */
public final class Heart {
    private static final ResourceLocation EDGES = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");
    /** One time in so many beats it goes dark before the eyes. */
    private static final int FAINT = 11;

    private final BooleanSupplier effects;
    private boolean on, sound, faint;
    /** What it goes to, and what it is now. */
    private float goal = 80, rate = 80, wanted, power, was, dull;

    private double beats;
    private int left, blend = 30;
    private long age;
    private SoundInstance mine;

    /** @param effects the player allows the picture to be moved */
    public Heart(BooleanSupplier effects) {
        this.effects = effects;
    }

    public void on(KitPayloads.Heart h) {
        on = h.rate() > 0;
        if (!on) {
            wanted = 0;
            blend = Math.max(1, h.ticks());
            return;
        }
        if (power <= 0) { // it begins with a beat
            beats = 0.999;
            rate = h.rate();
        }
        wanted = h.power();
        goal = h.rate();
        left = h.ticks();
        blend = 30;
        sound = h.sound();
        faint = h.faint();
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        was = power;
        if (on && left > 0 && --left == 0) {
            on = false;
            wanted = 0;
            blend = 40;
        }
        power = power < wanted ? Math.min(wanted, power + 1f / blend) : Math.max(wanted, power - 1f / blend);
        if (power <= 0 && !on) {
            if (dull != 0) dull(mc, 0);
            return;
        }
        age++;
        rate += Mth.clamp(goal - rate, -1.5f, 1.5f);
        double before = beats;
        beats += rate / 1200;
        if (Math.floor(beats) > Math.floor(before)) beat(mc);
        dull(mc, sound ? power * 0.6f : 0);
    }

    private void beat(Minecraft mc) {
        if (!sound || power < 0.03f) return;
        mine = new SimpleSoundInstance(
                SoundEvents.WARDEN_HEARTBEAT.getLocation(),
                SoundSource.MASTER,
                0.35f + 0.65f * power,
                0.85f + rate / 900,
                RandomSource.create(),
                false,
                0,
                SoundInstance.Attenuation.NONE,
                0,
                0,
                0,
                true);
        mc.getSoundManager().play(mine);
    }

    private void dull(Minecraft mc, float to) {
        if (dull == to) return;
        dull = to;
        mc.getSoundManager().updateSourceVolume(SoundSource.MUSIC, 1); // counts every sound anew
    }

    /** The world is heard as from afar. */
    public void onLevel(SoundLevelEvent e) {
        SoundSource s = e.sound().getSource();
        if (dull > 0 && e.sound() != mine && s != SoundSource.VOICE && (s != SoundSource.MASTER || StoryTone.is(e.sound()))) e.quieter(1 - dull);
    }

    public void reset() {
        on = false;
        wanted = power = was = dull = 0;
        mine = null;
    }

    private float power(float partial) {
        return Mth.lerp(partial, was, power);
    }

    /** 0..1: a strong beat and a weak one soon after it. */
    static float beat(double phase) {
        return Math.min(1, bump(phase) + 0.6f * bump(phase - 0.27));
    }

    private static float bump(double t) {
        double x = t / 0.07;
        return x <= 0 ? 0 : (float) (x * Math.exp(1 - x));
    }

    private double beats(float partial) {
        return beats + partial * rate / 1200;
    }

    private float now(float partial) {
        return beat(Mth.frac(beats(partial)));
    }

    public void onFov(ViewportEvent.ComputeFov e) {
        float partial = (float) e.getPartialTick(), p = power(partial);
        if (p > 0 && effects.getAsBoolean() && e.usedConfiguredFov())
            e.setFOV(e.getFOV() * (1 - 0.055 * p * now(partial)));
    }

    /** The head sways and jerks a little with every beat. */
    public void onAngles(ViewportEvent.ComputeCameraAngles e) {
        float partial = (float) e.getPartialTick(), p = power(partial);
        if (p <= 0 || !effects.getAsBoolean()) return;
        double t = age + partial;
        e.setRoll(e.getRoll() + p * (float) (2.2 * Math.sin(t * 0.043) + 0.7 * Math.sin(t * 0.101)));
        e.setPitch(e.getPitch() + p * (float) (0.9 * Math.sin(t * 0.067) + 0.5 * now(partial)));
        e.setYaw(e.getYaw() + p * (float) (1.0 * Math.sin(t * 0.037 + 1)));
    }

    public void render(GuiGraphics g, DeltaTracker delta) {
        float partial = delta.getGameTimeDeltaPartialTick(false), p = power(partial);
        if (p <= 0 || !effects.getAsBoolean()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float edge = Math.min(1, p * 1.25f) * (0.6f + 0.4f * now(partial));
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ZERO,
                GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        g.setColor(edge * 0.3f, edge, edge, 1); // less is taken from the red
        g.blit(EDGES, 0, 0, -90, 0, 0, w, h, w, h);
        g.setColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        if (faint) lids(g, w, h, dark(beats(partial)) * Math.min(1, p * 1.6f));
    }

    /** 0..1, how dark it is before the eyes: over nearly two beats now and then. */
    static float dark(double beats) {
        double at = (beats % FAINT - (FAINT - 2.2)) / 1.9;
        return at <= 0 || at >= 1 ? 0 : (float) Math.pow(Math.sin(Math.PI * at), 1.5);
    }

    /** Heavy eyelids: soft from above and from below, and all of it dims. */
    private static void lids(GuiGraphics g, int w, int h, float dark) {
        if (dark <= 0.01f) return;
        g.fill(0, 0, w, h, (int) (dark * 165) << 24);
        int lid = (int) (h * 0.62f * dark), a = (int) (Math.min(1, dark * 1.4f) * 255) << 24;
        g.fill(0, 0, w, lid / 2, a);
        g.fillGradient(0, lid / 2, w, lid, a, 0);
        g.fillGradient(0, h - lid, w, h - lid / 2, 0, a);
        g.fill(0, h - lid / 2, w, h, a);
    }
}
