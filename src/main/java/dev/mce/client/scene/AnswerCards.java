package dev.mce.client.scene;

import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.KeyCard;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Control;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The answers of a choice with a cursor (D36), over their places or in a row below. In the game they
 * belong to {@link ChoiceScreen}; the editor shows them in its preview.
 */
final class AnswerCards {
    private static final float CLOSE = 8;
    private static final int HEIGHT = KeyCard.HEIGHT, GAP = 10, EDGE = 8;
    static final int STEP = HEIGHT + 6;

    final ScenePlayback scene;
    final TrackKey.Control choice;
    private final SceneControls controls;
    private final StoryLocale locale;
    private final Projection screen;
    private final Font font = Minecraft.getInstance().font;
    private final float[][] boxes; // the middle and the width of each answer
    private int width, height;
    private int placed; // frames
    private int born = -1;

    AnswerCards(
            ScenePlayback scene,
            TrackKey.Control choice,
            SceneControls controls,
            StoryLocale locale,
            Projection screen) {
        this.scene = scene;
        this.choice = choice;
        this.controls = controls;
        this.locale = locale;
        this.screen = screen;
        this.boxes = new float[choice.inputs().size()][3];
    }

    /** The answer under the cursor, or -1. */
    int at(double mx, double my) {
        for (int i = 0; i < boxes.length; i++) if (away(i, mx, my) <= 0) return i;
        return -1;
    }

    /** How far the cursor is from a box, 0 inside; a closed one is always far. */
    private float away(int i, double mx, double my) {
        float[] b = boxes[i];
        if (Double.isNaN(mx) || scene.closed(i)) return Float.MAX_VALUE;
        double x = Math.max(0, Math.abs(mx - b[0]) - b[2] / 2), y = Math.max(0, Math.abs(my - b[1]) - HEIGHT / 2f);
        return (float) Math.sqrt(x * x + y * y);
    }

    /** 1 over an answer, less with the distance; all together never more than 1. */
    private float[] near(double mx, double my) {
        float[] out = new float[boxes.length];
        float sum = 0, reach = width * 0.3f, least = Float.MAX_VALUE;
        for (int i = 0; i < out.length; i++) least = Math.min(least, away(i, mx, my));
        for (int i = 0; i < out.length; i++) {
            float far = away(i, mx, my);
            if (far <= 0) {
                out = new float[boxes.length];
                out[i] = 1;
                return out;
            }
            // cards lie side by side: without the second part the nearest would not differ from the next
            out[i] = Math.max(0, 1 - far / reach) * (least + CLOSE) / (far + CLOSE);
            sum += out[i];
        }
        if (sum > 1) for (int i = 0; i < out.length; i++) out[i] /= sum;
        return out;
    }

    void render(GuiGraphics g, double mx, double my) {
        if (width != g.guiWidth() || height != g.guiHeight()) placed = 0;
        width = g.guiWidth();
        height = g.guiHeight();
        // the camera may lean with the body; answers that move with it would run from the cursor
        if (placed < 3) {
            placed++;
            place(g);
        }
        controls.near(near(mx, my));
        if (born < 0) born = scene.age;
        float part = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        // the editor starts it anew with every change, so there it is just there
        float in = scene.instance < 0 ? 1 : Mth.clamp((scene.age - born + part) / 8f, 0, 1);
        List<Control.Input> all = choice.inputs();
        for (int i = 0; i < boxes.length; i++) answer(g, i, controls.weight(i, part), in);
        int bar = Math.round(height * scene.timeline.definition().letterbox());
        int top = Math.max(bar + 12, height / 7);
        if (choice.text().isPresent()) {
            var rows = Ui.rows(font, locale.text(choice.text().get()), width - 100);
            int half = 0, foot = top + 13 + (rows.size() - 1) * Ui.ROW;
            for (var row : rows) half = Math.max(half, font.width(row) / 2);
            Game.ribbon(g, width / 2, top - 6, foot, half + 18, Game.shine(), in);
            for (var row : rows) {
                Ui.centered(g, font, row, width / 2f, top, Ui.text(Game.bright(), in));
                top += Ui.ROW;
            }
            top -= Ui.ROW;
        }
        if (scene.vote != null)
            scene.vote.status(g, font, (width - scene.vote.width(font)) / 2, top + 17, in);
        else if (choice.time() > 0 && scene.left >= 0) {
            float left = Mth.clamp(scene.left / (float) choice.time(), 0, 1);
            int half = Math.round(60 * left);
            int color = Ui.fade(left < 0.3f ? Game.bad() : Game.shine(), in);
            g.fill(width / 2 - half, top + 17, width / 2 + half, top + 19, color);
            g.fill(width / 2 - half, top + 18, width / 2 + half, top + 19, Ui.fade(0x60000000, in));
        }
    }

    private void place(GuiGraphics g) {
        List<Control.Input> all = choice.inputs();
        float row = -GAP;
        int below = 0;
        for (int i = 0; i < boxes.length; i++) {
            boxes[i][2] = KeyCard.width(font, key(all.get(i)), words(all.get(i)));
            if (all.get(i).spot().isEmpty()) {
                row += boxes[i][2] + GAP;
                below++;
            }
        }
        boolean column = row > width - 2 * EDGE; // too long for one row: one under another
        float bar = height * scene.timeline.definition().letterbox(), x = (width - row) / 2;
        for (int i = 0; i < boxes.length; i++) {
            float[] b = boxes[i];
            V3 spot = all.get(i).spot().flatMap(t -> controls.spot(scene, t)).orElse(null);
            if (spot == null) {
                b[0] = column ? width / 2f : x + b[2] / 2;
                b[1] = height - Math.max(bar, 24) - 20 - (column ? --below * (HEIGHT + 5) : 0);
                x += b[2] + GAP;
                continue;
            }
            V3 w = scene.frame.toWorld(spot);
            Projection.Spot at = screen.of(g, new Vec3(w.x(), w.y(), w.z()));
            float half = b[2] / 2 + EDGE;
            b[0] = Mth.clamp(width / 2f + at.x(), half, width - half);
            b[1] = Mth.clamp(height / 2f + at.y(), Math.max(bar + 12, height / 7) + 32, height - bar - 20);
        }
        apart(boxes, height - bar - 20);
    }

    /**
     * Answers over one place would cover each other: they go one under another in their order. The
     * lowest stays above {@code lowest} and pushes the others up.
     *
     * @param boxes the middle and the width of each
     */
    static void apart(float[][] boxes, float lowest) {
        List<float[]> down = new ArrayList<>(List.of(boxes));
        down.sort(Comparator.comparingDouble(b -> b[1])); // equal ones keep their order
        for (int i = 1; i < down.size(); i++)
            for (int k = 0; k < i; k++)
                if (beside(down.get(i), down.get(k))) down.get(i)[1] = Math.max(down.get(i)[1], down.get(k)[1] + STEP);
        for (int i = down.size() - 1; i >= 0; i--) {
            float[] b = down.get(i);
            b[1] = Math.min(b[1], lowest);
            for (int k = i + 1; k < down.size(); k++)
                if (beside(b, down.get(k))) b[1] = Math.min(b[1], down.get(k)[1] - STEP);
        }
    }

    private static boolean beside(float[] a, float[] b) {
        return Math.abs(a[0] - b[0]) < (a[2] + b[2]) / 2 + 4;
    }

    private static KeyMapping key(Control.Input in) {
        return SceneControls.mapping(in.key());
    }

    private String words(Control.Input in) {
        return KeyCard.fit(font, key(in), in.text().map(locale::text).orElse(""), width - 2 * EDGE);
    }

    private void answer(GuiGraphics g, int i, float near, float alpha) {
        Control.Input in = choice.inputs().get(i);
        float[] b = boxes[i];
        boolean closed = scene.closed(i);
        var vote = scene.vote;
        if (vote != null) {
            alpha *= vote.bright(i);
            if (vote.decided()) near = vote.won(i) ? 1 : 0;
        }
        g.pose().pushPose();
        g.pose().translate(Math.round(b[0] - b[2] / 2), Math.round(b[1] - HEIGHT / 2f - near * 2), 0);
        int w = Math.round(b[2]);
        Game.panel(g, 0, 0, w, HEIGHT, alpha);
        if (near > 0.02f) Game.panel(g, 0, 0, w, HEIGHT, alpha * near, true);
        KeyCard.content(g, font, key(in), words(in), false, closed ? Game.off() : Ui.mix(Game.text(), Game.gold(), near), closed ? alpha * 0.6f : alpha);
        if (vote != null) vote.faces(g, font, i, w - 3, -5, alpha);
        g.pose().popPose();
    }
}
