package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/** The hand with the brush at {@link UnearthStage}, and the words on the tags (D273). */
final class UnearthScreen extends Screen {
    /** The picture of a tag, and how wide its words may be. */
    private static final int WIDE = 160, HIGH = 40, WORDS = 104;

    private final UnearthStage stage;
    private boolean said, whole;
    private int age, since;

    UnearthScreen(UnearthStage stage) {
        super(Component.translatable("mce.riddle.unearth"));
        this.stage = stage;
    }

    @Override
    public void tick() {
        age++;
        if (!stage.on()) return;
        for (int i = stage.finds(); i >= 0; i = stage.finds()) {
            JsonObject o = new JsonObject();
            o.addProperty("found", i);
            PlayView.send("unearth", o);
        }
        if (stage.cleaned()) whole = true;
        if (whole) since++;
        if (stage.away()) onClose();
    }

    private void take() {
        if (whole && since > 20) stage.taken = true;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        stage.point(mx / width, my / height);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        mouseMoved(mx, my);
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        mouseMoved(mx, my);
        if (whole) take();
        else stage.brush(true);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        stage.brush(false);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE) take();
        else if (key == GLFW.GLFW_KEY_E) onClose();
        else return super.keyPressed(key, scan, mods);
        return true;
    }

    @Override
    public void onClose() {
        send();
        minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        send();
        stage.brush(false);
        stage.leave();
    }

    private void send() {
        if (said) return;
        said = true;
        JsonObject o = new JsonObject();
        o.addProperty("end", whole ? "SOLVED" : "LEFT");
        PlayView.send("unearth", o);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        float seen = stage.seen();
        if (seen < 0.05f) return;
        tags(g, stage, seen * (stage.taken ? 0 : 1));
        if (whole) Game.heading(g, font, stage.item().getHoverName().getString(), width / 2, 12, Math.max(90, font.width(stage.item().getHoverName()) / 2 + 44), Ui.fade(Game.text(), seen));
        String hint = I18n.get(whole ? "mce.riddle.unearth.take" : "mce.riddle.unearth.how");
        float much = seen * Math.clamp((age - 10) / 20f, 0, 1) * (stage.taken ? 0 : 1);
        if (much > 0.05f) Ui.centered(g, font, hint, width / 2f, height - 20, Ui.fade(0xFF000000 | Game.calm(), much));
    }

    /** The words of what was noticed, on paper beside the ends of the threads. */
    static void tags(GuiGraphics g, UnearthStage stage, float seen) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        for (UnearthStage.Tag t : stage.tags) {
            float much = Math.clamp(t.out * 3 - 2, 0, 1) * seen;
            if (much < 0.05f || t.words.isBlank()) continue;
            float[] at = stage.tagAt(t);
            boolean left = stage.left(t);
            int room = (int) (left ? at[0] : g.guiWidth() - at[0]) - 28;
            List<FormattedCharSequence> rows = Game.rows(font, t.words, Math.clamp(room, 40, WORDS), 3);
            int w = 0;
            for (var r : rows) w = Math.max(w, font.width(r));
            w += 24;
            int h = 9 + 10 * rows.size(), x = Math.round(left ? at[0] - w : at[0]), y = Math.round(at[1]) - h / 2;
            Quads q = new Quads(g, "unearth/tag", WIDE, HIGH);
            q.alpha = much;
            paper(q, x, y, w, h, left);
            q.end();
            for (int i = 0; i < rows.size(); i++) g.drawString(font, rows.get(i), x + (left ? 6 : 17), y + 5 + 10 * i, Ui.fade(0xFF3A2418, much), false);
        }
    }

    /** As wide and as high as its words are: the ends stay as they are painted, the ring is at the thread. */
    private static void paper(Quads q, int x, int y, int w, int h, boolean mirrored) {
        int a = h / 2, b = h - a, end = 16;
        for (int part = 0; part < 2; part++) {
            int high = part == 0 ? a : b, v = part == 0 ? 0 : HIGH - b, top = part == 0 ? y : y + a;
            if (mirrored) q.flipped(x, top, w, high, 0, v);
            else {
                q.add(x, top, w - 4, high, 0, v);
                q.add(x + w - 4, top, 4, high, WIDE - 4, v);
            }
        }
        // the ring is in the middle of the picture, so it is laid on once more
        int mid = HIGH / 2 - 3;
        if (mirrored) q.flipped(x + w - end, y + h / 2 - 3, end - 4, 7, 4, mid);
        else q.add(x + 4, y + h / 2 - 3, end - 4, 7, 4, mid);
    }
}
