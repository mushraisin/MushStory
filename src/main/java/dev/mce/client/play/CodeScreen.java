package dev.mce.client.play;

import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.KitPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** A code or a word is asked for (D42, D158): a padlock, a typewriter or an abacus. Only the server knows the answer. */
public final class CodeScreen extends Screen {
    /** The pictures are so large; beyond them it is dark. */
    static final int WIDE = 960, HIGH = 540;

    private static final int LEAVES = 34;

    final KitPayloads.Lock lock;
    private final String text;
    private CodeLook look;
    private int left = -1, over, age;
    private boolean waits;
    private Stage stage;
    private float last;

    public CodeScreen(KitPayloads.Lock lock, String text) {
        super(Component.literal(text));
        this.lock = lock;
        this.text = text;
    }

    public int token() {
        return lock.token();
    }

    @Override
    protected void init() {
        stage = Stage.now();
        if (look == null)
            look = switch (lock.look()) {
                case RINGS -> new CodeRings(this);
                case TYPEWRITER -> new CodeTyped(this, text);
                case ABACUS -> new CodeBeads(this);
            };
    }

    int wide() {
        return stage.wide();
    }

    int high() {
        return stage.high();
    }

    /** Only this part is drawn on, until g.disableScissor(). */
    void only(GuiGraphics g, int x0, int y0, int x1, int y1) {
        stage.only(g, x0, y0, x1, y1);
    }

    /** Any word is right, up to so many signs. */
    boolean any() {
        return lock.signs().isEmpty();
    }

    boolean may(char sign) {
        return any() ? Character.isLetterOrDigit(sign) || " -'".indexOf(sign) >= 0 : lock.signs().indexOf(sign) >= 0;
    }

    /** Nothing can be changed while the answer is on its way or everything is over. */
    boolean busy() {
        return waits || over > 0;
    }

    /** The player tries what is entered. */
    boolean enter() {
        String answer = look.answer();
        if (busy() || answer.isBlank() || !any() && answer.length() < lock.length()) return false;
        waits = true;
        PacketDistributor.sendToServer(new KitPayloads.LockTry(lock.token(), answer));
        return true;
    }

    public void result(boolean right, int left) {
        waits = false;
        this.left = left;
        look.result(right);
        if (right || left == 0) over = LEAVES;
    }

    @Override
    public void tick() {
        age++;
        look.tick();
        if (over > 0 && --over == 0) onClose();
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!busy()) look.press(stage.of(mx), stage.of(my));
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!busy()) look.drag(stage.of(mx), stage.of(my));
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        look.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!busy() && sy != 0) look.scroll(stage.of(mx), stage.of(my), sy > 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        char sign = Character.toUpperCase(c == '\u2019' ? '\'' : c);
        if (!busy() && age > 2 && may(sign)) look.type(sign);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(key, scan, mods);
        if (busy()) return true;
        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE -> look.erase();
            case GLFW.GLFW_KEY_LEFT -> look.step(-1, 0);
            case GLFW.GLFW_KEY_RIGHT -> look.step(1, 0);
            case GLFW.GLFW_KEY_UP -> look.step(0, 1);
            case GLFW.GLFW_KEY_DOWN -> look.step(0, -1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> enter();
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    // --- the picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        float now = minecraft.getTimer().getGameTimeDeltaPartialTick(false), time = age + now;
        float ticks = Mth.clamp(time - last, 0, 4);
        last = time;
        int w = wide(), h = high();
        g.pose().pushPose();
        g.pose().scale(stage.scale(), stage.scale(), 1);
        look.render(g, stage.of(mx), stage.of(my), time, ticks);
        g.pose().translate(0, 0, 80);
        words(g, h >= 450 ? 2 : 1);
        float dark = Math.max(1 - time / 8, over > 0 ? 1 - (over - now) / 12 : 0);
        if (dark > 0) g.fill(0, 0, w, h, Ui.fade(0xFF000000, Math.min(1, dark)));
        g.pose().popPose();
    }

    /** The question above and what to do below; in a small window, where all of the place is seen, twice as large. */
    private void words(GuiGraphics g, int big) {
        int w = wide() / big, h = high() / big, y = 11;
        g.pose().pushPose();
        g.pose().scale(big, big, 1);
        g.fillGradient(0, h - 34, w, h, 0x00060509, 0xD0060509);
        if (!look.asks()) {
            var rows = Ui.rows(font, text, w - 60, 2);
            g.fillGradient(0, 0, w, y + rows.size() * Ui.ROW + 16, 0xC8060509, 0x00060509);
            for (var row : rows) {
                Ui.centered(g, font, row, w / 2f, y, Tint.CODE_WORDS.now());
                y += Ui.ROW;
            }
        }
        String low = left > 0 ? I18n.get("mce.lock.left", left) : I18n.get(look.hint());
        if (over == 0) Ui.centered(g, font, Ui.fit(font, low, w - 16), w / 2f, h - 15, left > 0 ? Tint.CODE_BAD.now() : Tint.CODE_CALM.now());
        g.pose().popPose();
    }

    @Override
    public void removed() {
        if (look != null) look.close();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
