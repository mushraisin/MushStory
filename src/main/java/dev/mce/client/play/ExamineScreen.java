package dev.mce.client.play;

import dev.mce.data.model.Enums;
import dev.mce.runtime.net.KitPayloads;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** A thing on the table, turned with the mouse (D66, D157). Its sides may have something to find. */
public final class ExamineScreen extends Screen {
    /** How squarely the side must face the player, and for how many ticks. */
    private static final float SEEN = 0.8f;

    private static final int LOOK = 6;

    /** Something on a side of the thing. */
    record Detail(Enums.ItemSide side, String words) {}

    final ItemStack stack;
    final String text;
    final List<Detail> details;
    final boolean[] found;
    private final int token;
    private final ExamineLook look;
    private float yaw = -0.45f, pitch = 0.25f;
    float zoom = 1;
    private int seen = -1, looked, age;
    private boolean turning;

    /** @param words a text of the story by its key */
    public ExamineScreen(KitPayloads.Examine what, UnaryOperator<String> words) {
        super(what.item().getHoverName());
        token = what.token();
        stack = what.item();
        text = what.text().map(words).orElse("");
        details = what.details().stream()
                .map(d -> new Detail(d.side(), d.text().map(words).orElse("")))
                .toList();
        found = new boolean[details.size()];
        look = new ExamineTable(this);
    }

    @Override
    public void tick() {
        age++;
        int faces = -1;
        for (int i = 0; i < found.length; i++) if (facing(i) > SEEN) faces = i;
        looked = faces == seen ? looked + 1 : 0;
        seen = faces;
        look.tick(looked >= LOOK ? seen : -1);
    }

    /** The player has it; what the story does then happens now. */
    void find(int detail) {
        if (found[detail]) return;
        found[detail] = true;
        PacketDistributor.sendToServer(new KitPayloads.Examined(token, detail));
    }

    int left() {
        int n = 0;
        for (boolean f : found) if (!f) n++;
        return n;
    }

    /** Where the middle of the side with this detail is, beside the middle of the thing; z is how squarely it faces. */
    Vector3f place(int detail) {
        return turned()
                .transform(ThingPicture.facing(details.get(detail).side())
                        .conjugate()
                        .transform(new Vector3f(0, 0, 1)));
    }

    private float facing(int detail) {
        return place(detail).z;
    }

    private void turn(double dx, double dy) {
        yaw += (float) dx;
        pitch = Mth.clamp(pitch + (float) dy, -Mth.HALF_PI, Mth.HALF_PI);
    }

    /** Like on a table that turns: it never leans to a side. */
    Quaternionf turned() {
        return new Quaternionf().rotateX(pitch).rotateY(yaw);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        turning = !look.press(mx, my);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        turning = false;
        look.release();
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (turning) turn(dx * 0.012, dy * 0.012);
        else look.drag(mx, my, dx, dy);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        zoom = Mth.clamp(zoom * (float) Math.pow(1.12, sy), 0.6f, 1.6f);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        double step = 0.15;
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> turn(-step, 0);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> turn(step, 0);
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> turn(0, -step);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> turn(0, step);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE -> {
                // who still taps through a talk must not put the thing away unseen
                if (!look.go() && left() == 0 && age > 20) onClose();
            }
            case GLFW.GLFW_KEY_E -> onClose();
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        look.render(g, mx, my, age + minecraft.getTimer().getGameTimeDeltaPartialTick(false));
    }

    @Override
    public void removed() {
        look.close();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
