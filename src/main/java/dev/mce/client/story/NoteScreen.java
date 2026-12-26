package dev.mce.client.story;

import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

/** A note to read (D42): one sheet, turned with a click, the wheel or the arrows. */
final class NoteScreen extends Screen implements Aside {
    private static final int WIDTH = 230, HEIGHT = 260;

    private final Screen back;
    private final Sheet sheet;
    private int page;
    private int age;
    private int tall;

    NoteScreen(Screen back, Sheet sheet) {
        super(sheet.title());
        this.back = back;
        this.sheet = sheet;
    }

    @Override
    protected void init() {
        int most = Math.min(HEIGHT, height - 44);
        sheet.fit(font, WIDTH, most);
        tall = Math.min(most, sheet.height());
        page = Math.min(page, sheet.pages() - 1);
    }

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        float in = Ui.settle((age + partial) / 7f);
        int x = (width - WIDTH) / 2, y = (height - tall) / 2 - 4;
        g.pose().pushPose();
        g.pose().translate(0, (1 - in) * 14, 0);
        sheet.render(g, font, x, y, WIDTH, tall, page, in);
        g.pose().popPose();
        String hint = Component.translatable(sheet.pages() > 1 ? "mce.note.turn" : "mce.note.close")
                .getString();
        Ui.centered(g, font, hint, width / 2f, y + tall + 9, Ui.text(Ui.soft(), in));
    }

    /** Past the last page the note closes. */
    private void turn(int by) {
        if (page + by >= sheet.pages()) {
            onClose();
            return;
        }
        if (page + by < 0) return;
        page += by;
        sound();
    }

    private void sound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        turn(button == 1 || mx < width / 2f - WIDTH / 2f ? -1 : 1);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int by = -(int) Math.signum(dy);
        if (page + by < sheet.pages()) turn(by); // the wheel never closes it by accident
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_ENTER -> turn(1);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> turn(-1);
            default -> {
                if (minecraft.options.keyUse.matches(key, scan) || minecraft.options.keyInventory.matches(key, scan))
                    onClose();
                else return super.keyPressed(key, scan, mods);
            }
        }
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
}
