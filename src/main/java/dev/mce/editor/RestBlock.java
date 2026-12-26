package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Cuboids;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Rest.Side;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Touch;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The block a movement leans on, beside the figure in the animation editor (D164): it is seen whether the back is at the wall
 * and the hands are on the table. Two handles say how far it is and how high it is touched.
 */
final class RestBlock {
    private static final String NONE = "none", ITSELF = "auto";
    private static final int CATCH = 6;

    private enum Hold {
        NONE,
        GAP,
        HIGH
    }

    private final JsonObject doc;
    private final FigureView figure;
    private final SuggestBox list;
    private final Runnable begin, changed;
    private UiButton button;
    private Touch touch;
    private Hold hold = Hold.NONE;

    RestBlock(JsonObject doc, FigureView figure, SuggestBox list, Runnable begin, Runnable changed) {
        this.doc = doc;
        this.figure = figure;
        this.list = list;
        this.begin = begin;
        this.changed = changed;
        figure.beside = this::draw;
    }

    /** In the lower left corner of the picture. */
    void button(int x, int bottom, Consumer<UiButton> to) {
        button = new UiButton(Component.empty(), x, bottom - 18, 60, 18, this::ask).icon(Icon.BIND);
        to.accept(button);
    }

    void show(AnimDef anim) {
        touch = anim == null ? null : Touch.of(anim).orElse(null);
        Component where = Component.translatable("mce.editor." + (touch == null ? "pose.rest.none" : "value.side." + touch.side().id));
        Component name = Component.translatable("mce.editor.pose.rest", where);
        button.setMessage(name);
        button.setWidth(net.minecraft.client.Minecraft.getInstance().font.width(name) + Icon.SIZE + 14);
        button.picked(touch != null);
    }

    private void ask() {
        List<Suggest.Option> all = new ArrayList<>();
        all.add(new Suggest.Option(NONE, word("pose.rest.none")));
        for (Side s : Side.values()) all.add(new Suggest.Option(s.id, word("value.side." + s.id)));
        if (own()) all.add(new Suggest.Option(ITSELF, word("pose.rest.auto")));
        list.open(all, this::take);
    }

    private static String word(String key) {
        return Component.translatable("mce.editor." + key).getString();
    }

    /** The author has said how far or how high it is. */
    private boolean own() {
        return touch != null && doc.getAsJsonObject("rest").size() > 1;
    }

    private void take(Suggest.Option o) {
        begin.run();
        if (o.value().equals(NONE)) doc.remove("rest");
        else {
            JsonObject rest = new JsonObject();
            rest.addProperty("side", o.value().equals(ITSELF) ? touch.side().id : o.value());
            doc.add("rest", rest);
        }
        changed.run();
    }

    // --- where it is ---

    /** Forward, up, right of a point of its side; pixels. */
    private V3 at(double gap, double up, double along) {
        double way = Math.toRadians(-touch.side().turn), f = Math.cos(way), r = Math.sin(way);
        return new V3((f * gap - r * along) / 16, up / 16, (r * gap + f * along) / 16);
    }

    private float[] handle(Hold h) {
        return figure.place(at(touch.gap(), h == Hold.HIGH ? touch.high() : touch.high() / 2, 0));
    }

    // --- drawing ---

    /** After the body and in its depth, so it is seen what goes into what. */
    private void draw(GuiGraphics g) {
        if (touch == null) return;
        boolean table = touch.side() == Side.TABLE;
        g.flush();
        g.pose().pushPose();
        figure.into(g.pose());
        g.pose().mulPose(com.mojang.math.Axis.YP.rotationDegrees(touch.side().turn));
        g.pose().scale(1 / 16f, 1 / 16f, 1 / 16f);
        float tall = table ? (float) touch.high() : 16 * (float) Math.ceil(touch.high() / 16);
        Cuboids.of(g)
                .tint(0xB4FFFFFF)
                .box(table ? "oak_planks" : "stone_bricks", -8, 0, (float) touch.gap(), 16, tall, 16);
        g.flush();
        g.pose().popPose();
    }

    /** The two handles and, while one is held, what it says. */
    void handles(GuiGraphics g, Font font, double mx, double my) {
        if (touch == null) return;
        Hold near = hold == Hold.NONE ? under(mx, my) : hold;
        float[] a = figure.place(at(touch.gap(), touch.high(), -8)), b = figure.place(at(touch.gap(), touch.high(), 8));
        Strokes.line(g, a[0], a[1], b[0], b[1], 1.2f, Ui.gold());
        for (Hold h : new Hold[] {Hold.GAP, Hold.HIGH}) {
            float[] p = handle(h);
            V3 to = h == Hold.GAP ? at(touch.gap() + 3, touch.high() / 2, 0) : at(touch.gap(), touch.high() + 3, 0);
            float[] q = figure.place(to);
            int color = h == near ? Ui.gold() : Ui.text();
            Strokes.line(g, 2 * p[0] - q[0], 2 * p[1] - q[1], q[0], q[1], 1.4f, color);
            Ui.disc(g, p[0], p[1], 2.4f, color);
        }
        if (near == Hold.NONE) return;
        String text = Component.translatable("mce.editor.key.anim_rest." + (near == Hold.GAP ? "gap" : "high"))
                        .getString() + ": " + number(near == Hold.GAP ? touch.gap() : touch.high());
        int x = (int) mx + 10, y = (int) my - 14;
        Ui.panel(g, x, y, x + font.width(text) + 9, y + 15);
        g.drawString(font, text, x + 5, y + 4, Ui.gold());
    }

    private static String number(double d) {
        return String.format(Locale.ROOT, "%.1f", d);
    }

    // --- the mouse ---

    boolean over(double mx, double my) {
        return button.isMouseOver(mx, my) || hold != Hold.NONE || under(mx, my) != Hold.NONE;
    }

    private Hold under(double mx, double my) {
        if (touch == null || !figure.over(mx, my)) return Hold.NONE;
        for (Hold h : new Hold[] {Hold.HIGH, Hold.GAP}) {
            float[] p = handle(h);
            if (Math.hypot(p[0] - mx, p[1] - my) < CATCH) return h;
        }
        return Hold.NONE;
    }

    boolean click(double mx, double my, int mouse) {
        hold = mouse == 0 ? under(mx, my) : Hold.NONE;
        if (hold == Hold.NONE) return false;
        begin.run();
        return true;
    }

    boolean drag(double dx, double dy) {
        if (hold == Hold.NONE) return false;
        boolean gap = hold == Hold.GAP;
        float[] p = figure.place(at(0, 0, 0)), q = figure.place(gap ? at(1, 0, 0) : at(0, 1, 0));
        double x = q[0] - p[0], y = q[1] - p[1], long2 = x * x + y * y;
        if (long2 < 0.01) return true; // seen end on: turn the view first
        double by = (dx * x + dy * y) / long2;
        JsonObject rest = doc.getAsJsonObject("rest");
        double now = (gap ? touch.gap() : touch.high()) + by;
        rest.addProperty(gap ? "gap" : "high", Math.round(Math.clamp(now, gap ? 0 : 1, gap ? 32 : 40) * 100) / 100.0);
        changed.run();
        return true;
    }

    void release() {
        hold = Hold.NONE;
    }
}
