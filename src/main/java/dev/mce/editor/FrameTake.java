package dev.mce.editor;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.client.play.Snapshot;
import dev.mce.client.ui.Ui;
import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The author walks or flies with a frame before the eyes and takes a picture for a comic (D108). */
final class FrameTake {
    private static final int DOTS = 84_000, WIDEST = 512;

    private Screen back;
    private Consumer<byte[]> then;
    private double shape;
    private float zoom = 1;
    private boolean shoots, hid;
    /** Of the picture just taken: it goes white for a moment. */
    private int age;

    FrameTake() {
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener(RenderGuiEvent.Pre.class, e -> {
            if (then == null) return;
            e.setCanceled(true);
            if (!shoots) frame(e.getGuiGraphics());
        });
        bus.addListener(InputEvent.InteractionKeyMappingTriggered.class, e -> {
            if (then == null) return;
            e.setCanceled(true);
            e.setSwingHand(false);
            if (e.isAttack()) shoot();
        });
        bus.addListener(InputEvent.MouseScrollingEvent.class, e -> {
            if (then == null || Minecraft.getInstance().screen != null) return;
            e.setCanceled(true);
            zoom = Mth.clamp(zoom * (e.getScrollDeltaY() > 0 ? 0.92f : 1.087f), 0.2f, 1.3f);
        });
        bus.addListener(RenderHandEvent.class, e -> {
            if (then != null) e.setCanceled(true);
        });
        bus.addListener(ViewportEvent.ComputeFov.class, e -> {
            if (then != null) e.setFOV(e.getFOV() * zoom);
        });
        bus.addListener(RenderLevelStageEvent.class, e -> {
            if (then != null && shoots && e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) take();
        });
        // any window that would open (Esc, the editor key) means the author has changed their mind
        bus.addListener(ScreenEvent.Opening.class, e -> {
            if (then == null) return;
            Screen to = back;
            end();
            e.setNewScreen(to);
        });
    }

    /** @param shape how many times wider than tall */
    void begin(Screen back, double shape, Consumer<byte[]> then) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        this.back = back;
        this.shape = shape;
        this.then = then;
        zoom = 1;
        age = 0;
    }

    private void end() {
        if (shoots) Minecraft.getInstance().options.hideGui = hid;
        then = null;
        back = null;
        shoots = false;
    }

    private void shoot() {
        if (shoots) return;
        shoots = true;
        age = 0;
        hid = Minecraft.getInstance().options.hideGui;
        Minecraft.getInstance().options.hideGui = true; // no names above heads
    }

    private void take() {
        if (age++ < 2) return; // names are gone from the next picture on
        Minecraft mc = Minecraft.getInstance();
        int w = (int) Math.min(WIDEST, Math.sqrt(DOTS * shape)), h = Math.max(16, (int) (w / shape));
        byte[] png = null;
        try (NativeImage image = Snapshot.take(mc.getMainRenderTarget(), w, h, true)) {
            png = image.asByteArray();
        } catch (IOException e) {
            // the window opens again without a picture
        }
        byte[] made = png;
        Consumer<byte[]> to = then;
        Screen screen = back;
        end();
        mc.tell(
                () -> { // not while the world is drawn
                    mc.setScreen(screen);
                    if (made != null) to.accept(made);
                });
        mc.player.playSound(SoundEvents.SPYGLASS_USE, 0.6f, 1.6f);
    }

    private void frame(GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight();
        double fw = Math.min(w, h * shape), fh = fw / shape;
        int x0 = (int) ((w - fw) / 2), y0 = (int) ((h - fh) / 2), x1 = w - x0, y1 = h - y0;
        int dark = 0xA8000000;
        g.fill(0, 0, w, y0, dark);
        g.fill(0, y1, w, h, dark);
        g.fill(0, y0, x0, y1, dark);
        g.fill(x1, y0, w, y1, dark);
        g.renderOutline(x0, y0, x1 - x0, y1 - y0, 0xC0FFFFFF);
        for (int i = 1; i < 3; i++) {
            g.fill(x0 + (x1 - x0) * i / 3, y0 + 1, x0 + (x1 - x0) * i / 3 + 1, y1 - 1, 0x38FFFFFF);
            g.fill(x0 + 1, y0 + (y1 - y0) * i / 3, x1 - 1, y0 + (y1 - y0) * i / 3 + 1, 0x38FFFFFF);
        }
        var font = Minecraft.getInstance().font;
        String s = I18n.get("mce.editor.comic.take.tip");
        int tw = font.width(s), y = h - 16;
        g.fill((w - tw) / 2 - 6, y - 4, (w + tw) / 2 + 6, y + 12, Ui.deep(0xB0));
        g.drawString(font, s, (w - tw) / 2, y, Ui.text(), false);
    }
}
