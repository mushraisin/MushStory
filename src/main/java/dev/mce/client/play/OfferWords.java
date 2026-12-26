package dev.mce.client.play;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Handing;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The words about a thing that is given (D117). */
final class OfferWords {
    private OfferWords() {}

    /** The name of what is held out, over it. */
    static void label(GuiGraphics g, PlayTools tools, Handing.Offer offer, LivingEntity w, Vec3 hand, float hint) {
        Font font = Minecraft.getInstance().font;
        double a = Math.toRadians(w.yBodyRot);
        Vec3 over = hand.add(-Math.cos(a) * 0.3, 0.2, -Math.sin(a) * 0.3); // where the thing itself is
        Projection.Spot at = tools.screen().of(g, over);
        if (at.behind()) return;
        ItemStack s = OfferView.thing(offer.item());
        String name = title(tools, offer, s) + (offer.count() > 1 ? " x" + offer.count() : "");
        int ink = Ui.ink(font, name), half = ink / 2 + 10;
        int x = Mth.clamp(g.guiWidth() / 2 + Math.round(at.x()), half + 4, g.guiWidth() - half - 5);
        int y = Mth.clamp(g.guiHeight() / 2 + Math.round(at.y()) - 16, 4, g.guiHeight() - 120);
        Game.slip(g, x - half, y, x + (ink + 1) / 2 + 10, y + 19, hint);
        Game.words(g, font, name, x - half + 10, y + 6, Ui.text(Game.text(), hint));
    }

    private static String title(PlayTools tools, Handing.Offer offer, ItemStack s) {
        return offer.title().map(tools.text()).orElseGet(() -> s.getHoverName().getString());
    }

    /** It is held before the eyes, everything else gets darker. */
    static void shown(GuiGraphics g, PlayTools tools, Handing.Offer offer, float s) {
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight();
        int dark = Math.round(120 * s) << 24;
        g.fillGradient(0, 0, w, h / 3, dark, dark / 3 & 0xFF000000);
        g.fill(0, h / 3, w, h, dark / 3 & 0xFF000000);
        String title = title(tools, offer, OfferView.thing(offer.item()));
        List<FormattedCharSequence> rows = offer.text()
                .map(t -> Game.rows(font, tools.text().apply(t), 220, 5))
                .orElse(List.of());
        int wide = Ui.ink(font, title);
        for (FormattedCharSequence r : rows) wide = Math.max(wide, font.width(r));
        int high = 20 + (rows.isEmpty() ? 0 : 5 + rows.size() * 10);
        int x0 = w / 2 - wide / 2 - 14, x1 = w / 2 + (wide + 1) / 2 + 14, y = h - Keys.LOW - 14 - high;
        Game.slip(g, x0, y, x1, y + high, s);
        Game.centered(g, font, title, w / 2f, y + 6, Ui.text(Game.gold(), s));
        for (int i = 0; i < rows.size(); i++)
            Game.centered(g, font, rows.get(i), w / 2f, y + 20 + i * 10, Ui.text(Game.text(), s));
        if (s > 0.9f)
            Keys.row(
                    g,
                    font,
                    w / 2,
                    h - Keys.LOW,
                    s,
                    List.of(new Keys.Does(Minecraft.getInstance().options.keyUse, I18n.get("mce.play.offer.stow"))));
    }
}
