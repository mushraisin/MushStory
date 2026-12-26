package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** The picture that has just been taken comes out of the camera and slowly becomes visible (D173). */
final class PhotoPrint {
    private static final int W = 134, H = 108, LEFT = 6, TOP = 6, WIDE = 122, TALL = 82, SPOT = 8;
    /** In ticks: it comes, one begins to see something, all is seen, it goes. */
    private static final int IN = 9, SEEN = 14, WHOLE = 62, OUT = 132, GONE = 142;

    private final ClueBook book;
    private String id = "";
    private int age = GONE;

    PhotoPrint(ClueBook book) {
        this.book = book;
    }

    void show(String id) {
        this.id = id;
        age = -6; // first the flash
    }

    void clear() {
        age = GONE;
    }

    void tick() {
        if (age >= GONE) return;
        if (++age == 0)
            Minecraft.getInstance()
                    .getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.9f));
    }

    void draw(GuiGraphics g, float partial) {
        if (age < 0 || age >= GONE) return;
        ResourceLocation photo = book.photos.of(id);
        if (photo == null) return;
        float t = age + partial;
        float in = Ui.settle(Mth.clamp(t / IN, 0, 1)), out = Mth.clamp((t - OUT) / (GONE - OUT), 0, 1);
        float away = Math.max(1 - in, out * out);
        g.pose().pushPose();
        g.pose().translate(g.guiWidth() - W / 2f - 10, g.guiHeight() - H / 2f - 10 + away * (H + 24), 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(-2.5f + away * 9 + 0.5f * Mth.sin(t * 0.09f)));
        g.pose().translate(-W / 2f, -H / 2f, 0);
        g.fill(3, 5, W + 3, H + 4, 0x70000000);
        RenderSystem.enableBlend();
        g.blit(PhotoFinder.picture("paper"), 0, 0, 0, 0, W, H, W, H);
        float seen = Mth.clamp((t - SEEN) / (WHOLE - SEEN), 0, 1), late = seen * seen;
        // first the cold tones are there, the warm ones come last
        g.setColor(0.5f + 0.5f * late, 0.68f + 0.32f * late, 0.82f + 0.18f * seen, 1);
        g.blit(photo, LEFT, TOP, WIDE, TALL, 0, 0, 1, 1, 1, 1);
        g.setColor(1, 1, 1, 1);
        if (seen < 1) spots(g, seen);
        words(g, seen);
        g.pose().popPose();
    }

    /** It does not come everywhere at once. */
    private static void spots(GuiGraphics g, float seen) {
        for (int y = 0; y < TALL; y += SPOT)
            for (int x = 0; x < WIDE; x += SPOT) {
                float late = (float) (0.6 * Relief.noise(x / SPOT + 5, y / SPOT + 17));
                float dark = 1 - Mth.clamp((seen - late) / 0.4f, 0, 1);
                if (dark > 0.01f)
                    g.fill(
                            LEFT + x,
                            TOP + y,
                            LEFT + Math.min(WIDE, x + SPOT),
                            TOP + Math.min(TALL, y + SPOT),
                            Ui.fade(0xFF121C26, dark));
            }
    }

    private void words(GuiGraphics g, float seen) {
        ClueBook.Clue clue = book.all.get(id);
        var font = Minecraft.getInstance().font;
        if (clue == null || seen < 0.5f || font.width(clue.text()) > WIDE) return; // long ones are read in the message
        g.drawString(font, clue.text(), (W - font.width(clue.text())) / 2, 94, Ui.text(0xFF4C3A3C, seen * 2 - 1), false);
    }
}
