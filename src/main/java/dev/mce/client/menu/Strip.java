package dev.mce.client.menu;

import com.google.gson.JsonObject;
import dev.mce.client.look.Looks;
import dev.mce.client.look.Pictures;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.GsonHelper;

/**
 * How a picture of the menu comes or goes (D75): frames beside each other in {@code <name>.png}, and
 * {@code <name>.json} says how many there are and where in a frame the still picture is.
 */
record Strip(Pictures.Picture sheet, int frames, int columns, float fps, int x, int y, int w, int h) {
    static Optional<Strip> of(Looks looks, String name) {
        JsonObject o = looks.files.json(name + ".json");
        if (o == null || !o.has("box")) return Optional.empty();
        var box = GsonHelper.getAsJsonArray(o, "box");
        if (box.size() != 4) return Optional.empty();
        return looks.pictures
                .pixels(name + ".png")
                .map(p -> new Strip(
                        p,
                        Math.max(1, GsonHelper.getAsInt(o, "frames", 1)),
                        Math.max(1, GsonHelper.getAsInt(o, "columns", 1)),
                        Math.clamp(GsonHelper.getAsFloat(o, "fps", 20), 1, 120),
                        box.get(0).getAsInt(),
                        box.get(1).getAsInt(),
                        Math.max(1, box.get(2).getAsInt()),
                        Math.max(1, box.get(3).getAsInt())));
    }

    float seconds() {
        return frames / fps;
    }

    /** Draws the frame of this moment so that the still picture would be exactly at {@code p}. */
    void draw(GuiGraphics g, MenuPart p, int left, int top, float seconds) {
        int n = Math.clamp((int) (seconds * fps), 0, frames - 1);
        int wide = sheet.width() / columns, high = sheet.height() / Math.ceilDiv(frames, columns);
        float sx = (float) p.w() / w, sy = (float) p.h() / h;
        g.blit(
                sheet.id(),
                Math.round(left - x * sx),
                Math.round(top - y * sy),
                Math.round(wide * sx),
                Math.round(high * sy),
                n % columns * wide,
                n / columns * high,
                wide,
                high,
                sheet.width(),
                sheet.height());
    }
}
