package dev.mce.client.play;

import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/** Its flame is how full the player is: food feeds it (D101). */
final class Lantern {
    private static final int WIDTH = 21, HEIGHT = 27, FLAME = 11, TALL = 14, SIZES = 6, FRAMES = 8;
    /** Below this the flame is restless. */
    private static final float RESTLESS = 0.35f;

    private float full = -1, flare, glow, glowWas;
    private boolean warm;
    private int age;

    void tick(LocalPlayer p, float now, boolean warm) {
        age++;
        this.warm = warm;
        if (full < 0) full = now;
        if (now > full + 0.02f) flare = 1; // it has been fed
        full += Mth.clamp(now - full, -0.02f, 0.03f);
        flare = Math.max(0, flare - 0.03f);
        glowWas = glow;
        float want = full <= 0.01f ? 0 : 0.25f + full * 0.55f + flare * 0.4f + (warm ? 0.2f : 0);
        if (full < RESTLESS) want *= 0.65f + 0.35f * p.getRandom().nextFloat();
        glow += (want - glow) * 0.4f;
    }

    void draw(GuiGraphics g, int x, int y, float partial) {
        float t = age + partial;
        BeltArt.glow(g, "glow_warm", x + 10, y + 16, 61, -1, Math.min(1, Mth.lerp(partial, glowWas, glow)));
        BeltArt.pic(g, "lantern_back", x, y, WIDTH, HEIGHT);
        int size = full <= 0.01f ? 0 : Mth.clamp(Mth.ceil(full * 5) + (flare > 0.3f ? 1 : 0), 1, SIZES - 1);
        // a small one sometimes nearly goes out
        if (size > 1 && full < RESTLESS && age % 37 < 4) size--;
        int frame = (int) (t / (full < RESTLESS ? 1.4f : 2)) % FRAMES;
        BeltArt.blit(g, "flame", x + 5, y + 9, frame * FLAME, size * TALL, FLAME, TALL, FLAME * FRAMES, TALL * SIZES);
        if (size == 0 || warm) smoke(g, x + 10, y, t, warm);
        BeltArt.styled(g, "lantern_front", x, y, WIDTH, HEIGHT);
    }

    /** Of what has gone out, or of a hot meal. */
    private static void smoke(GuiGraphics g, int x, int y, float t, boolean warm) {
        for (int i = 0; i < 3; i++) {
            float u = (t / 50 + i / 3f) % 1;
            int at = x + Math.round(Mth.sin(u * 5 + i * 2) * 2) + (i - 1) * 3, up = y + 4 - Math.round(u * 13);
            int c = Ui.fade(warm ? 0xFFFFE6C4 : 0xFF9AA0B4, 0.7f * Mth.sin(u * Mth.PI));
            g.fill(at, up, at + 1, up + 2, c);
        }
    }
}
