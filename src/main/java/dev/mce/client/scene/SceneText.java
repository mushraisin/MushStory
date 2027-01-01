package dev.mce.client.scene;

import dev.mce.client.ui.Ui;
import dev.mce.data.model.ScreenText;
import dev.mce.data.model.ScreenText.Comes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;

/** Free words of a scene, anywhere on the screen (DATA_FORMAT §7.12). */
public final class SceneText {
    /** A letter of the game with the empty line under it, and how tall its large letters are. */
    private static final int ROW = 10, INK = 7;

    private SceneText() {}

    /**
     * Where words lie, in units of the interface.
     *
     * @param k how large one point of a letter is
     */
    public record Laid(List<String> rows, double x, double y, double w, double h, double k) {}

    private static Style style(ScreenText look) {
        return Style.EMPTY.withBold(look.bold());
    }

    private static double width(Font font, String s, ScreenText look) {
        int n = s.codePointCount(0, s.length());
        return n == 0 ? 0 : font.width(Component.literal(s).withStyle(style(look))) - 1 + (n - 1) * look.gap();
    }

    /** One point of a letter is always so many whole points of the screen, so letters stay sharp. */
    private static double scale(ScreenText look, int h) {
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        return Math.max(1, Math.round(look.size() * h / 270.0 * gui)) / gui;
    }

    public static Laid lay(String words, ScreenText look, int w, int h) {
        Font font = Minecraft.getInstance().font;
        double k = scale(look, h), most = look.wide() * w / k;
        List<String> rows = new ArrayList<>();
        for (String part : words.split("\n", -1)) {
            String row = "";
            for (String word : part.split(" ")) {
                String more = row.isEmpty() ? word : row + " " + word;
                if (!row.isEmpty() && width(font, more, look) > most) {
                    rows.add(row);
                    more = word;
                }
                row = more;
            }
            rows.add(row);
        }
        double wide = rows.stream().mapToDouble(r -> width(font, r, look)).max().orElse(0) * k;
        double tall = (rows.size() * ROW - (ROW - INK)) * k;
        return new Laid(rows, look.at().get(0) * w - wide * look.align().part(), look.at().get(1) * h - tall / 2, wide, tall, k);
    }

    /** {@code age} and {@code left}: ticks since they came and until they are gone. */
    public static void draw(GuiGraphics g, String words, ScreenText look, double age, double left, int w, int h) {
        Font font = Minecraft.getInstance().font;
        Laid at = lay(words, look, w, h);
        double in = look.fadeIn() == 0 ? 1 : Mth.clamp(age / look.fadeIn(), 0, 1), out = look.fadeOut() == 0 ? 1 : Mth.clamp(left / look.fadeOut(), 0, 1);
        double soft = in * in * (3 - 2 * in);
        double alpha = (look.comes() == Comes.LETTERS ? 1 : soft) * out;
        double grown = look.comes() == Comes.GROW ? 0.88 + 0.12 * soft : 1, below = look.comes() == Comes.RISE ? (1 - soft) * 6 * at.k : 0;
        int all = Math.max(1, words.length()), n = 0;
        g.pose().pushPose();
        g.pose().translate(at.x + at.w * look.align().part(), at.y + at.h / 2 + below, 0);
        g.pose().scale((float) (at.k * grown), (float) (at.k * grown), 1);
        for (int r = 0; r < at.rows.size(); r++) {
            String row = at.rows.get(r);
            double x = -width(font, row, look) * look.align().part(), y = -at.h / at.k / 2 + r * ROW;
            if (look.comes() != Comes.LETTERS && look.gap() == 0) {
                letter(g, font, row, look, x, y, alpha);
                continue;
            }
            for (int i = 0; i < row.length(); ) {
                String c = new String(Character.toChars(row.codePointAt(i)));
                // the last letters are there a little before the time is over
                double seen = look.comes() == Comes.LETTERS ? Mth.clamp(in * (all + 3) - n, 0, 1) : 1;
                letter(g, font, c, look, x, y, alpha * seen);
                x += font.width(Component.literal(c).withStyle(style(look))) + look.gap();
                i += c.length();
                n++;
            }
        }
        g.pose().popPose();
    }

    private static void letter(GuiGraphics g, Font font, String s, ScreenText look, double x, double y, double alpha) {
        int color = Ui.fade(0xFF000000 | look.color(), (float) alpha);
        if (color >>> 24 < 5) return; // the font takes that for not seen through at all
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.drawString(font, Component.literal(s).withStyle(style(look)), 0, 0, color, look.shade());
        g.pose().popPose();
    }
}
