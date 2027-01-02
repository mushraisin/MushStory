package dev.mce.editor;

import dev.mce.client.selftest.Told;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Shade;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** The picture of a shadow is drawn point by point, or one of the ready ones is taken (D272). */
final class ShadeScreen extends Screen implements Told {
    private static final int N = Shade.SIZE, COLUMN = 200, ROW = 4, INK = 0xFF2B1D1C;

    private final Screen back;
    private final Consumer<String> made;
    private final Card card = new Card();
    private final List<String> known = new ArrayList<>(Shade.known());
    private final Deque<boolean[][]> before = new ArrayDeque<>();
    private boolean[][] points;
    private boolean mirror;
    /** What the held button does: 1 draws, 0 takes away, -1 nothing. */
    private int does = -1;

    private int lastX, lastY;

    ShadeScreen(Screen back, String now, Consumer<String> made) {
        super(Component.translatable("mce.editor.shade"));
        this.back = back;
        this.made = made;
        points = Shade.points(now);
    }

    // --- where all of it is ---

    private int cell() {
        return Math.max(6, Math.min((height - 50) / N, (width - COLUMN - 40) / N));
    }

    private int left() {
        return (width - COLUMN - 10 - cell() * N) / 2;
    }

    private int top() {
        return (height - cell() * N) / 2 + 4;
    }

    private int column() {
        return width - COLUMN - 8;
    }

    private void place() {
        card.wide = COLUMN;
        card.begin(column(), 24, title.getString(), Icon.PENCIL);
        card.button(mirror ? Icon.CHECK : Icon.CROSS, I18n.get("mce.editor.shade.mirror"), () -> mirror = !mirror);
        card.button(Icon.UNDO, I18n.get("mce.editor.shade.back"), this::undo);
        card.button(Icon.TRASH, I18n.get("mce.editor.shade.wipe"), () -> {
            keep();
            points = new boolean[N][N];
        });
        if (Shade.is(Shade.write(points))) card.button(Icon.CHECK, I18n.get("gui.done"), this::done);
        card.end();
    }

    private int thumb() {
        return Math.min((COLUMN - 6) / ROW, Math.max(20, (height - card.bottom() - 30) / ((known.size() + ROW - 1) / ROW)));
    }

    private int known(double mx, double my) {
        int t = thumb(), x = (int) Math.floor((mx - column()) / t), y = (int) Math.floor((my - card.bottom() - 16) / t), i = y * ROW + x;
        return x < 0 || x >= ROW || y < 0 || i >= known.size() ? -1 : i;
    }

    // --- drawing ---

    private void keep() {
        boolean[][] copy = new boolean[N][];
        for (int y = 0; y < N; y++) copy[y] = points[y].clone();
        before.push(copy);
        if (before.size() > 60) before.removeLast();
    }

    private void undo() {
        if (!before.isEmpty()) points = before.pop();
    }

    private void done() {
        String s = Shade.write(points);
        if (!Shade.is(s)) return;
        for (String k : known) if (Shade.write(Shade.points(k)).equals(s)) s = k;
        minecraft.setScreen(back);
        made.accept(s);
    }

    private void point(int x, int y) {
        if (x < 0 || y < 0 || x >= N || y >= N) return;
        points[y][x] = does == 1;
        if (mirror) points[y][N - 1 - x] = does == 1;
    }

    private int x(double mx) {
        return Mth.floor((mx - left()) / cell());
    }

    private int y(double my) {
        return Mth.floor((my - top()) / cell());
    }

    @Override
    public Optional<ScreenRectangle> told(String words) {
        for (int i = 0; i < known.size(); i++)
            if (I18n.get("mce.editor.shade." + known.get(i)).equals(words) || words.equals("mce.editor.shade." + known.get(i)))
                return Optional.of(new ScreenRectangle(column() + i % ROW * thumb(), card.bottom() + 16 + i / ROW * thumb(), thumb(), thumb()));
        return Card.told(words, card);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (card.click(mx, my)) return true;
        int k = known(mx, my);
        if (k >= 0) {
            keep();
            points = Shade.points(known.get(k));
            return true;
        }
        int x = x(mx), y = y(my);
        if (x < 0 || y < 0 || x >= N || y >= N || button > 1) return super.mouseClicked(mx, my, button);
        keep();
        does = button == 0 ? 1 : 0;
        lastX = x;
        lastY = y;
        point(x, y);
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (does < 0) return false;
        int x = x(mx), y = y(my), n = Math.max(1, Math.max(Math.abs(x - lastX), Math.abs(y - lastY)));
        for (int i = 1; i <= n; i++) point(lastX + Math.round((x - lastX) * i / (float) n), lastY + Math.round((y - lastY) * i / (float) n)); // no gaps when the hand is fast
        lastX = x;
        lastY = y;
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        does = -1;
        card.release();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_Z && (mods & GLFW.GLFW_MOD_CONTROL) != 0) undo();
        else if (key == GLFW.GLFW_KEY_ENTER) done();
        else return super.keyPressed(key, scan, mods);
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- the picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0xFF0E111A);
    }

    /** Light on plaster: warm in the middle, darker to the edges. */
    private static int plaster(double x, double y) {
        double far = Math.min(1, Math.hypot(x - 0.5, y - 0.48) * 1.5);
        return Ui.mix(0xFFEFCFA4, 0xFF8A6350, (float) (far * far));
    }

    private static void shade(GuiGraphics g, boolean[][] p, int x0, int y0, int cell) {
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++)
                g.fill(x0 + x * cell, y0 + y * cell, x0 + (x + 1) * cell, y0 + (y + 1) * cell, p[y][x] ? INK : plaster((x + 0.5) / N, (y + 0.5) / N));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        place();
        int c = cell(), x0 = left(), y0 = top();
        shade(g, points, x0, y0, c);
        for (int i = 1; i < N; i++) { // a grid, the middle a little stronger
            int a = i == N / 2 ? 0x50301810 : 0x1C301810;
            g.fill(x0 + i * c, y0, x0 + i * c + 1, y0 + N * c, a);
            g.fill(x0, y0 + i * c, x0 + N * c, y0 + i * c + 1, a);
        }
        Ui.frame(g, x0 - 1, y0 - 1, x0 + N * c + 1, y0 + N * c + 1, Ui.line());
        int hx = x(mx), hy = y(my);
        if (hx >= 0 && hy >= 0 && hx < N && hy < N) Ui.frame(g, x0 + hx * c, y0 + hy * c, x0 + (hx + 1) * c + 1, y0 + (hy + 1) * c + 1, Ui.gold());
        card.render(g, font, mx, my);
        g.drawString(font, I18n.get("mce.editor.shade.ready"), column(), card.bottom() + 4, Ui.soft(), false);
        int t = thumb(), dot = Math.max(1, (t - 4) / N), hot = known(mx, my);
        for (int i = 0; i < known.size(); i++) {
            int x = column() + i % ROW * t, y = card.bottom() + 16 + i / ROW * t;
            shade(g, Shade.points(known.get(i)), x + 1, y + 1, dot);
            if (i == hot) Ui.frame(g, x, y, x + N * dot + 2, y + N * dot + 2, Ui.gold());
        }
        String help = hot >= 0 ? I18n.get("mce.editor.shade." + known.get(hot)) : I18n.get("mce.editor.shade.help");
        g.drawString(font, Ui.fit(font, help, width - 12), 6, height - 11, hot >= 0 ? Ui.gold() : Ui.muted(), false);
    }
}
