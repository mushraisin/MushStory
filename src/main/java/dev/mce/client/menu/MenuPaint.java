package dev.mce.client.menu;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.look.Clip;
import dev.mce.client.look.Looks;
import dev.mce.client.look.Pictures;
import dev.mce.client.look.Raster;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Draws the main menu, in the game and in its editor alike (D71). */
public final class MenuPaint {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Look");
    private static final ResourceLocation FILM = ResourceLocation.fromNamespaceAndPath("mce", "dynamic/menu_film");

    private final Looks looks;
    private Clip clip;
    private Raster frame;
    private String playing = "";
    public final Entrance entrance;

    public MenuPaint(Looks looks) {
        this.looks = looks;
        entrance = new Entrance(looks);
    }

    /** @param world draws the turning view of the game */
    public void back(GuiGraphics g, MenuDef m, int width, int height, Runnable world) {
        if (!m.back().equals("film")) stop();
        // the view of the world does not get through what is already there
        if (!m.back().equals("world")) g.fill(0, 0, width, height, m.color());
        switch (m.back()) {
            case "world" -> world.run();
            case "picture" -> looks.pictures.get(m.file()).ifPresent(p -> cover(g, p, width, height));
            case "film" -> film(g, m.file(), width, height);
            default -> {}
        }
        if (m.dim() > 0) g.fill(0, 0, width, height, (int) (m.dim() * 255) << 24);
    }

    private void film(GuiGraphics g, String file, int width, int height) {
        if (!file.equals(playing)) {
            stop();
            playing = file;
            Path path = file.isBlank() ? null : looks.files.onDisk(file);
            try {
                if (path != null) clip = new Clip(path);
            } catch (IOException e) {
                LOGGER.warn("{}: {}", file, e.toString());
            }
            frame = new Raster();
            Minecraft.getInstance().getTextureManager().register(FILM, frame);
        }
        if (clip == null || !clip.show(frame)) return;
        cover(g, new Pictures.Picture(FILM, frame.width(), frame.height()), width, height);
    }

    /** Fills the screen without stretching: what is too much at two sides is not seen. */
    private static void cover(GuiGraphics g, Pictures.Picture p, int width, int height) {
        float scale = Math.max((float) width / p.width(), (float) height / p.height());
        int w = Math.min(p.width(), Math.round(width / scale)), h = Math.min(p.height(), Math.round(height / scale));
        g.blit(p.id(), 0, 0, width, height, (p.width() - w) / 2f, (p.height() - h) / 2f, w, h, p.width(), p.height());
    }

    /** The film is not needed for now. */
    public void stop() {
        if (clip != null) clip.close();
        clip = null;
        playing = "";
    }

    /** A key of a language file or the words themselves. */
    public static String words(MenuPart p) {
        return I18n.exists(p.text()) ? I18n.get(p.text()) : p.text();
    }

    /** @param glow how much it shines, 0 to 1 */
    public void part(GuiGraphics g, MenuPart p, int width, int height, boolean active, boolean lit, float glow) {
        int x0 = p.left(width), y0 = p.top(height), x1 = x0 + p.w(), y1 = y0 + p.h();
        Font font = Minecraft.getInstance().font;
        var picture = p.file().isBlank() ? java.util.Optional.<Pictures.Picture>empty() : looks.pictures.get(p.file());
        if (!p.kind().equals(MenuPart.TEXT) && picture.isPresent()) {
            var i = picture.get();
            float seen = p.kind().equals(MenuPart.PICTURE) ? entrance.draw(g, p, x0, y0) : 1;
            if (seen <= 0) return;
            RenderSystem.enableBlend();
            float light = !active ? 0.5f : p.kind().equals(MenuPart.BUTTON) ? 0.86f + 0.14f * glow : 1;
            g.setColor(light, light, light, seen);
            g.blit(i.id(), x0, y0, p.w(), p.h(), 0, 0, i.width(), i.height(), i.width(), i.height());
            g.setColor(1, 1, 1, 1);
        } else if (p.kind().equals(MenuPart.PICTURE)) {
            Ui.inset(g, x0, y0, x1, y1);
        } else if (p.kind().equals(MenuPart.BUTTON) && p.frame()) {
            UiButton.face(g, x0, y0, x1, y1, active, lit, false, false, glow);
        }
        if (p.kind().equals(MenuPart.PICTURE)) return;
        String s = words(p);
        if (p.kind().equals(MenuPart.TEXT)) {
            float scale = p.h() / 10f;
            g.pose().pushPose();
            g.pose().translate(x0, y0 + scale, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, s, 0, 0, p.color() != null ? p.color() : Ui.text());
            g.pose().popPose();
            return;
        }
        int color = !active ? Ui.off() : p.color() != null ? p.color() : lit ? Ui.text() : Ui.soft();
        if (p.frame()) {
            String fit = Ui.fit(font, s, p.w() - 6);
            Ui.centered(g, font, fit, x0 + p.w() / 2f, y0 + (p.h() - Ui.INK) / 2f, color);
            return;
        }
        // only words: they move a little to the right, and a line grows under them
        float in = 9 * glow, y = Projection.snap(y0 + (p.h() - Ui.INK) / 2f);
        if (glow > 0.05f) {
            Deco.diamond(g, x0 + 3, y + 3.5f, 2.6f, Ui.fade(Ui.gold(), glow));
            Ui.rule(g, x0, x0 + Math.round(p.w() * glow), y1 - 1, Ui.gold(), glow);
        }
        g.drawString(font, s, Projection.snap(x0 + in), y, color, true);
    }
}
