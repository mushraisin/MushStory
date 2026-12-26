package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Painted;
import dev.mce.data.model.Hour;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** A watch while the hours fly (D88), in the corner when they go on and in the middle when they go back. */
final class ClockView extends PlayView {
    private static final int WIDE = 96, HIGH = 112, MIDDLE = 62;

    private final boolean loop;
    private boolean on, back;
    private float shown, shownWas, white, whiteWas;
    private int age;
    private double hour;

    /** @param loop it is about a day that comes again */
    ClockView(boolean loop) {
        this.loop = loop;
    }

    @Override
    void on(JsonObject o) {
        boolean goes = !loop || o.has("back") && o.get("back").getAsInt() >= 0;
        if (goes && !on) age = 0;
        if (goes && loop) sound(SoundEvents.BEACON_DEACTIVATE, 0.6f, 0.9f);
        if (!goes && on && loop) sound(SoundEvents.BELL_RESONATE, 1.4f, 0.7f);
        on = goes;
        back = loop;
    }

    private static void sound(net.minecraft.sounds.SoundEvent s, float pitch, float loud) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, loud));
    }

    @Override
    void off(JsonObject o) {
        on = false;
    }

    @Override
    void reset() {
        on = false;
        shown = shownWas = white = whiteWas = 0;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        shownWas = shown;
        whiteWas = white;
        shown = Mth.clamp(shown + (on ? 0.12f : -0.08f), 0, 1);
        if (on) age++;
        // the world is put back while nothing is seen
        white = back && on ? Mth.clamp((age - 36) / 9f, 0, 1) : Math.max(0, white - 0.07f);
        double now = Hour.of(p.level().getDayTime());
        if (on && (int) now != (int) hour) sound(SoundEvents.NOTE_BLOCK_HAT.value(), back ? 0.8f : 1.3f, 0.35f);
        hour = now;
    }

    @Override
    void input(MovementInputUpdateEvent e) {
        if (!back || !on) return;
        var i = e.getInput();
        i.forwardImpulse = i.leftImpulse = 0;
        i.jumping = i.shiftKeyDown = false;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float a = Mth.lerp(partial, shownWas, shown), w = Mth.lerp(partial, whiteWas, white);
        int width = g.guiWidth(), height = g.guiHeight();
        if (a > 0.01f) {
            Painted s = Painted.over(g, "clock", width, height);
            if (back) s.dark(0, 90, a * 0.95f);
            float ease = a * a * (3 - 2 * a);
            int x = back ? -WIDE / 2 : s.half - WIDE - 6, y = back ? 34 : 6;
            watch(s, x, (int) (y - (1 - ease) * (HIGH + y + 8)), Minecraft.getInstance());
            s.end();
        }
        if (w > 0.01f) g.fill(0, 0, width, height, Mth.ceil(w * 255) << 24 | 0xFFF6E4);
    }

    private void watch(Painted s, int x, int y, Minecraft mc) {
        double h = Hour.of(mc.level.getDayTime());
        float cx = x + WIDE / 2f, cy = y + MIDDLE;
        s.put("case", x, y, WIDE, HIGH, 5);
        s.turned("sky", cx, cy + 13, -17, -17, 34, 34, (float) (h - 12) * -15, 0);
        s.put("face", x, y, WIDE, HIGH, 0);
        s.turned("hour", cx, cy, -5, -23, 10, 28, (float) (h % 12) * 30, 2);
        s.turned("minute", cx, cy, -5, -33, 10, 40, (float) (h % 1) * 360, 2);
        s.put("pin", (int) cx - 4, (int) cy - 4, 8, 8, 0);
        s.glow(cx - 14, cy - 18, 22, 14, 0xFFFFFF, 0.16f);
    }
}
