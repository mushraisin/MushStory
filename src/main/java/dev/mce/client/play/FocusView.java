package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.SoundLevelEvent;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Enums;
import dev.mce.runtime.npc.NpcEntity;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The player concentrates (D89): hold the key and tracks and living beings are seen. It uses up a store that fills again
 * when the key is let go; one that has run out must fill a little first.
 */
final class FocusView extends PlayView {
    private static final double FAR = 32;
    /** So much has to be there again after it ran out. */
    private static final float AGAIN = 0.25f;

    private final PlayTools tools;
    private final KeyMapping key;
    private final KeyHints hints;
    private final Tracks tracks = new Tracks();
    private boolean given, traces, beings, slow, on, empty;
    private double seconds, refill;
    private float open, openWas, left = 1, leftWas = 1, shown, shownWas, heard, flash, flashWas;
    private int age;
    private long since;
    private boolean held;
    private Enums.Look look = Enums.Look.SEPIA;
    private MceSounds.Loop loop;

    private final BeltView belt;

    FocusView(PlayTools tools, KeyMapping key, KeyHints hints, BeltView belt) {
        this.belt = belt;
        this.tools = tools;
        this.key = key;
        this.hints = hints;
    }

    @Override
    void on(JsonObject o) {
        boolean now = !o.has("on") || o.get("on").getAsBoolean();
        if (!now) {
            off(o);
            return;
        }
        if (!can() && !o.has("quiet")) hints.show(key, "mce.play.focus");
        given = true;
        seconds = o.has("seconds") ? o.get("seconds").getAsDouble() : 8;
        refill = o.has("refill") ? o.get("refill").getAsDouble() : 16;
        beings = !o.has("beings") || o.get("beings").getAsBoolean();
        slow = !o.has("slow") || o.get("slow").getAsBoolean();
        look = Enums.Look.SEPIA;
        for (Enums.Look l : Enums.Look.values())
            if (o.has("look") && l.id.equals(o.get("look").getAsString())) look = l;
        left = 1;
        empty = false;
    }

    /** There is something of the story to see. */
    void traces(boolean are) {
        if (are && !can()) {
            hints.show(key, "mce.play.focus");
            seconds = 8;
            refill = 16;
        }
        traces = are;
        if (!can()) stop();
    }

    @Override
    void off(JsonObject o) {
        given = beings = slow = false;
        if (!can()) stop();
    }

    @Override
    void reset() {
        given = traces = beings = slow = false;
        stop();
        tracks.clear();
        flash = flashWas = 0;
        shown = shownWas = 0;
        left = 1;
    }

    private void stop() {
        if (on) look(false);
        open = openWas = 0;
    }

    private boolean can() {
        return given || traces;
    }

    float open(float partial) {
        return Mth.lerp(partial, openWas, open);
    }

    boolean on() {
        return on;
    }

    private void look(boolean now) {
        on = now;
        tools.picture().hold("focus", now ? look : null, 0.75f, now ? 4 : 8);
        MceSounds.play(now ? "focus_in" : "focus_out", 1, now ? 1 : 0.8f);
        if (now) {
            flash = 1;
            loop = new MceSounds.Loop("focus_loop", 1);
            Minecraft.getInstance().getSoundManager().play(loop);
            loop.level(0.9f);
        } else if (loop != null) {
            loop.end();
            loop = null;
        }
        if (slow && Minecraft.getInstance().getConnection() != null) {
            JsonObject o = new JsonObject();
            o.addProperty("on", now);
            send("focus", o);
        }
    }

    /** All other sounds go slow and far away. */
    void onLevel(SoundLevelEvent e) {
        if (heard < 0.01f) return;
        var id = e.sound().getLocation();
        if (id.getNamespace().equals("mce") && id.getPath().startsWith("focus")) return;
        e.quieter(1 - 0.5f * heard);
        if (slow) e.slower(1 - 0.5f * heard);
    }

    /** A short press begins it and another ends it; one that is held lasts as long as it is held. */
    private boolean want(boolean free) {
        boolean down = key.isDown(), pressed = down && !held, released = !down && held;
        held = down;
        if (!can() || !free || empty) return false;
        if (pressed) {
            since = Util.getMillis();
            return !on;
        }
        return on && !(released && Util.getMillis() - since > 350);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        float partial = (float) e.getPartialTick(), o = open(partial);
        if (o > 0.01f) e.setFOV(e.getFOV() * (1 - 0.1f * o + 0.14f * Mth.lerp(partial, flashWas, flash)));
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        leftWas = left;
        openWas = open;
        shownWas = shown;
        if (can()) tracks.tick(p);
        boolean want = want(free);
        if (want != on) look(want);
        // a slowed world has fewer ticks in a second
        float second = p.level().tickRateManager().tickrate();
        if (on && seconds > 0) left -= (float) (1 / (seconds * second));
        else if (!on) left = refill <= 0 ? 1 : Math.min(1, left + (float) (1 / (refill * second)));
        if (left <= 0) {
            left = 0;
            empty = true;
            MceSounds.play("focus_empty", 1, 0.8f);
        }
        if (left >= AGAIN) empty = false;
        float step = 20 / Math.max(1, second);
        flashWas = flash;
        flash = Math.max(0, flash - 0.12f * step);
        open += ((on ? 1 : 0) - open) * Math.min(1, 0.24f * step);
        if (Math.abs(open - heard) > 0.03f || heard != 0 && open < 0.02f) {
            heard = open < 0.02f ? 0 : open;
            Minecraft.getInstance()
                    .getSoundManager()
                    .updateSourceVolume(SoundSource.MUSIC, 1); // counts every sound anew
        }
        shown = Mth.clamp(shown + (can() && seconds > 0 && (on || left < 1) ? 0.12f : -0.04f), 0, 1);
    }

    @Override
    void world(RenderLevelStageEvent e) {
        float o = open(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (o < 0.02f || e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        tracks.draw(
                buffers.getBuffer(RenderType.debugQuads()),
                e.getPoseStack(),
                e.getCamera().getPosition(),
                o);
        buffers.endBatch(RenderType.debugQuads());
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float o = open(partial);
        if (o > 0.05f) {
            if (beings) beings(g, partial, o);
            Ui.edges(g, o * 0.6f, o * 0.8f, o * 0.95f);
        }
        float f = Mth.lerp(partial, flashWas, flash);
        if (f > 0.01f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFFFFE2B0, f * f * 0.55f));
        float s = Mth.lerp(partial, shownWas, shown);
        if (s > 0.01f && !belt.away.getAsBoolean()) meter(g, s, Mth.lerp(partial, leftWas, left));
    }

    /** A warm spot where a heart beats, also behind a wall. */
    private void beings(GuiGraphics g, float partial, float o) {
        Minecraft mc = Minecraft.getInstance();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || !(e instanceof LivingEntity l) || l.isDeadOrDying() || e.isInvisible()) continue;
            Vec3 at = e.getPosition(partial).add(0, e.getBbHeight() * 0.62, 0);
            double far = at.distanceTo(tools.screen().eye());
            if (far > FAR || far < 1) continue;
            Projection.Spot s = tools.screen().of(g, at);
            if (s.behind()) continue;
            float x = g.guiWidth() / 2f + s.x(), y = g.guiHeight() / 2f + s.y();
            boolean mind = e instanceof Enemy || e instanceof NpcEntity;
            float beat = 1 + 0.16f * Math.max(0, Mth.sin((age + partial) * (mind ? 0.45f : 0.3f) + e.getId()));
            float r = (float) Mth.clamp(110 / far, 8, 26) * beat, a = o * (float) (1 - far / FAR) * (mind ? 1 : 0.6f);
            int c = 0xFF000000 | Tracks.color(e);
            Ui.disc(g, x, y, r, Ui.fade(c, a * 0.16f));
            Ui.disc(g, x, y, r * 0.62f, Ui.fade(c, a * 0.3f));
            Ui.disc(g, x, y, r * 0.3f, Ui.fade(c, a * 0.85f));
        }
    }

    /** Beside the hotbar, as long as it is not full. */
    private void meter(GuiGraphics g, float alpha, float left) {
        Minecraft mc = Minecraft.getInstance();
        int aside = belt.before(mc.player, 14), half = g.guiWidth() / 2;
        // a narrow screen has no room to the left: it goes above
        int x = half - Math.min(aside, half - 16), y = g.guiHeight() - (aside > half - 16 ? 60 : 17);
        boolean low = empty || left < 0.2f;
        float blink = low ? 0.65f + 0.35f * Mth.sin(age * 0.5f) : 1;
        int c = low ? 0xFFFF6A50 : 0xFF9FEAFF;
        Sign.EYE.medal(g, x, y, alpha * (empty ? 0.55f : 1));
        Dots.ring(g, x + 0.5f, y + 0.5f, 12.5f, 4, 0, 360, Ui.fade(0xFF140A18, alpha * 0.8f));
        Dots.ring(g, x + 0.5f, y + 0.5f, 12.5f, 2, 0, 360 * left, Ui.fade(c, alpha * blink));
    }
}
