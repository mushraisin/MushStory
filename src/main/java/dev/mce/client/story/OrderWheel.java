package dev.mce.client.story;

import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.GameButton;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.FightPayloads;
import dev.mce.runtime.net.FightPayloads.Order;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** Four orders around the crosshair (D82): hold the key, move the mouse, let go. Or press and click. */
final class OrderWheel extends Screen implements Aside {
    private static final Order[] ALL = {Order.ATTACK, Order.GO, Order.FOLLOW, Order.WAIT}; // up, right, down, left
    private static final ItemStack[] ITEMS = {
        new ItemStack(Items.IRON_SWORD),
        new ItemStack(Items.COMPASS),
        new ItemStack(Items.LEAD),
        new ItemStack(Items.CLOCK)
    };
    private static final int FAR = 50, HALF = 46, DEAD = 14;
    /** Beside the words: the medal on the left and the edge on the right. */
    private static final int BESIDE = 44;

    private final KeyMapping key;
    private int age, picked = -1;

    OrderWheel(KeyMapping key) {
        super(Component.translatable("key.mce.orders"));
        this.key = key;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        int cx = width / 2, cy = height / 2;
        picked = at(mx, my);
        float in = Ui.settle(Math.min(1, (age + partial) / 4));
        String[] words = new String[4];
        int half = HALF; // all four as wide as the longest words need
        for (int i = 0; i < 4; i++) {
            words[i] = I18n.get("mce.order." + ALL[i].name().toLowerCase(java.util.Locale.ROOT));
            half = Math.max(half, (font.width(words[i]) + BESIDE + 1) / 2);
        }
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90), far = FAR * (0.7 + 0.3 * in);
            int x = cx + (int) Math.round(Math.sin(a) * (far - FAR + half + 31)),
                    y = cy - (int) Math.round(Math.cos(a) * far);
            boolean hot = i == picked;
            GameButton.face(g, x - half, y - 16, x + half, y + 17, true, hot, false);
            Game.medal(g, x - half + 17, y, in);
            g.renderItem(ITEMS[i], x - half + 9, y - 8);
            int color = Ui.text(GameButton.words(true, hot), in);
            Game.words(g, font, words[i], x - half + 36, y - 4, color);
        }
    }

    private int at(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (dx * dx + dy * dy < DEAD * DEAD) return -1;
        return Mth.positiveModulo((int) Math.round(Math.toDegrees(Math.atan2(dx, -dy)) / 90), 4);
    }

    static Sign sign(Order o) {
        return switch (o) {
            case FOLLOW -> Sign.LEAD;
            case WAIT -> Sign.HOURGLASS;
            case GO -> Sign.REACH;
            case ATTACK -> Sign.KILL;
        };
    }

    private boolean give(int i) {
        if (i >= 0) PacketDistributor.sendToServer(new FightPayloads.Give(ALL[i]));
        onClose();
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return give(at(mx, my));
    }

    @Override
    public boolean keyReleased(int code, int scan, int mods) {
        // a short press leaves it open for a click
        if (key.matches(code, scan) && (age > 5 || picked >= 0)) return give(picked);
        return super.keyReleased(code, scan, mods);
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (code >= 49 && code <= 52) return give(code - 49);
        return super.keyPressed(code, scan, mods);
    }
}
