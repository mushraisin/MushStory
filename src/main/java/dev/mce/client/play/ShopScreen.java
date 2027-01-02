package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.play.Fragments;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** What may be bought (D67, D68, D166); the place itself is {@link ShopStage}. A click on a thing buys it once. */
public final class ShopScreen extends Screen {
    // as in tools/make_plates.py
    private static final int NAME_W = 180, NAME_H = 36, TAG_W = 120, TAG_H = 20;

    private final String text;
    private final ShopStage stage;
    private final UnaryOperator<String> words;
    private ShopPayloads.Shop shop;
    /** The first thing that is seen. */
    private int first;

    private int over = -1, denied;
    private boolean leaves, begun;
    private double last;

    ShopScreen(ShopPayloads.Shop shop, String text, ShopStage stage, UnaryOperator<String> words) {
        super(Component.literal(text));
        this.text = text;
        this.shop = shop;
        this.stage = stage;
        this.words = words;
    }

    @Override
    protected void init() {
        if (!begun) stage.open(shop);
        begun = true;
    }

    public int token() {
        return shop.token();
    }

    public void update(ShopPayloads.Shop now) {
        if (now.goods().isEmpty()) { // the trader has gone
            onClose();
            return;
        }
        shop = now;
        stage.goods(now.goods());
        MceSounds.play(SoundEvents.CHAIN_PLACE, 1.7f, 0.4f);
        MceSounds.play(SoundEvents.ITEM_PICKUP, 1, 0.5f);
    }

    private int size() {
        return shop.goods().size();
    }

    private int most() {
        return Math.max(0, size() - stage.many());
    }

    private int at(double x, double y) {
        if (stage.seen() < 0.5f) return -1;
        for (int i = first; i < Math.min(size(), first + stage.many()); i++) {
            float[] b = stage.box(i);
            if (x >= b[0] && x < b[2] && y >= b[1] && y < b[3]) return i;
        }
        return -1;
    }

    private int has(ItemStack what) {
        int n = Fragments.is(what) ? Fragments.in(minecraft.player) : 0;
        var inv = minecraft.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (inv.getItem(i).is(what.getItem()) || stage.folk() && Fragments.is(what) && inv.getItem(i).is(Items.EMERALD))
                n += inv.getItem(i).getCount();
        return n;
    }

    private boolean may(ShopPayloads.Ware w) {
        return has(w.pay()) >= w.price() && (w.also().isEmpty() || has(w.also()) >= w.also().getCount());
    }

    @Override
    public void tick() {
        if (denied > 0) denied--;
        if (leaves && !stage.on()) super.onClose();
    }

    @Override
    public void onClose() {
        leaves = true;
        stage.leave();
    }

    @Override
    public void removed() {
        if (stage.folk()) PacketDistributor.sendToServer(new ShopPayloads.Buy(shop.token(), -1, 0));
        stage.leave();
    }

    // --- picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        double now = HeroFigure.ticks();
        float ticks = (float) Mth.clamp(now - last, 0, 4), a = stage.seen();
        last = now;
        stage.row += (first - stage.row) * (1 - (float) Math.pow(0.7, ticks));
        if (Math.abs(first - stage.row) < 0.004f) stage.row = first;
        over = at(mx, my);
        stage.at(over, mx * 2f / width - 1, my * 2f / height - 1);
        if (a <= 0.02f) return;
        LitPaint p = paint();
        for (int i = 0; i < size(); i++) {
            float k = a * stage.shown(i);
            if (k > 0.05f) plates(g, p, i, k);
        }
        if (!text.isEmpty()) {
            String s = Ui.fit(font, text, width - 120);
            Game.heading(g, font, s, width / 2, 12, Math.max(90, font.width(s) / 2 + 44), Ui.fade(Game.text(), a));
        }
        why(g, a);
        arrows(g, a);
        purse(g, p, a);
        if (over < 0 || shop.goods().get(over).left() == 0) return;
        ShopPayloads.Ware w = shop.goods().get(over);
        about(g, stage.sells(w) ? w.pay() : w.item(), stage.box(over));
    }

    /** What those the trader belongs to think of the player, when it changes the prices. */
    private void why(GuiGraphics g, float a) {
        ShopPayloads.Why w = shop.trader().why();
        if (w.folk().isEmpty() || w.prices() == 100) return;
        int more = w.prices() - 100;
        String s = I18n.get("mce.shop.why", words.apply(w.folk()), words.apply(w.step()), (more > 0 ? "+" : "-") + Math.abs(more));
        Game.words(g, font, s, (width - font.width(s)) / 2, text.isEmpty() ? 12 : 26, Ui.fade(more > 0 ? 0xFFFF8A78 : 0xFF9BE08A, a));
    }

    /** What else is known about it, under its price: beside the mouse it would cover the names of the others. */
    private void about(GuiGraphics g, ItemStack item, float[] box) {
        List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, item));
        lines.removeFirst(); // the name is there already
        while (!lines.isEmpty() && lines.getFirst().getString().isBlank()) lines.removeFirst();
        if (lines.isEmpty()) return;
        int wide = lines.stream().mapToInt(font::width).max().orElse(0);
        int x = Math.max(6, Math.min(width - wide - 6, Math.round((box[0] + box[2] - wide) / 2)));
        g.renderComponentTooltip(font, lines, x - 12, Math.round(box[3]) + 20); // the game adds 12 and takes 12 away
    }

    /** The front of the stand gets its light from the lantern. */
    private LitPaint paint() {
        float[] lamp = stage.lamp();
        int c = stage.color();
        float wide = height * 0.75f;
        return new LitPaint(
                (x, y, power, out) -> {
                    float k = Math.max(0, 1 - Math.abs(x - lamp[0]) / wide);
                    k = 0.62f * k * k;
                    out[0] = Math.min(1, 0.44f + k * (c >> 16 & 255) / 255f);
                    out[1] = Math.min(1, 0.46f + k * (c >> 8 & 255) / 255f);
                    out[2] = Math.min(1, 0.54f + k * (c & 255) / 255f);
                },
                1);
    }

    private ResourceLocation picture(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/shop/" + stage.look() + "/" + name + ".png");
    }

    /** On the front of the stand below a thing: a plate with its name, the price on a smaller one below. */
    private void plates(GuiGraphics g, LitPaint p, int i, float a) {
        ShopPayloads.Ware w = shop.goods().get(i);
        float[] b = stage.box(i), all = stage.box(first); // all of them hang on one line
        int cx = Math.round((b[0] + b[2]) / 2), y = Math.round((all[1] + all[3]) / 2) + 12;
        boolean lit = i == over, gone = w.left() == 0;
        int wide = ShopStage.PLATE;
        p.strip(g, picture("name"), cx - wide / 2, y, wide, NAME_H, NAME_W, 2, a);
        int ink = Ui.fade(gone ? 0xFF9A968E : lit ? 0xFFFFFFFF : 0xFFE6DECC, a);
        boolean sells = stage.sells(w);
        int many = sells ? w.price() : w.count();
        String called = (sells ? w.pay() : w.item()).getHoverName().getString() + (many > 1 ? " x" + many : "");
        List<FormattedCharSequence> name = Game.rows(font, called, wide - 22, 2);
        int n = Math.min(2, name.size());
        for (int k = 0; k < n; k++)
            Game.centered(g, font, name.get(k), cx, y + (n == 1 ? 14 : 9) + k * 10, ink);
        float lift = stage.lift(i);
        int sway = Math.round(2 * Mth.sin(lift * 9.4f) * (1 - lift)); // the lantern has just come to it
        if (gone) tag(g, p, cx, y + NAME_H - 4, 0, a, I18n.get("mce.shop.gone"), null, ItemStack.EMPTY, "", ink, lit);
        else {
            boolean dear = !may(w);
            int color = !dear && (sells || w.price() == 0) ? 0xFF9BE08A : dear ? 0xFFFF8A78 : 0xFFFFF6E0;
            if (lit && denied > 0) sway = denied % 4 - 2;
            tag(
                    g,
                    p,
                    cx,
                    y + NAME_H - 4,
                    sway,
                    a,
                    sells ? "+" + w.count() : w.price() == 0 ? I18n.get("mce.shop.free") : String.valueOf(w.price()),
                    sells ? w.item() : w.price() == 0 ? null : w.pay(),
                    w.also(),
                    w.left() > 0 && w.also().isEmpty() ? I18n.get("mce.shop.left", w.left()) : "", // no room for all
                    Ui.fade(color, a),
                    lit);
        }
    }

    /** @param pay drawn after the words, or null; {@code more} stands after it, less bright */
    private void tag(
            GuiGraphics g, LitPaint p, int cx, int y, int sway, float a, String s, ItemStack pay, ItemStack also, String more, int ink, boolean lit) {
        String plus = also.isEmpty() ? "" : "+ " + also.getCount();
        int first = pay == null ? 0 : 18, item = first + (also.isEmpty() ? 0 : font.width(plus) + 21), rest = more.isEmpty() ? 0 : font.width(more) + 5;
        int room = font.width(s) + item + rest, w = room + 26, x = cx - room / 2 + sway;
        if (y >= 0)
            for (int q = -1; q <= 1; q += 2)
                p.sprite(g, picture("link"), cx + q * (w / 2 - 13) - 2 + (sway + q) / 2, y, 5, 7, 0, a);
        int top = Math.abs(y) + 5;
        p.strip(g, picture("tag"), cx - w / 2 + sway, top, w, TAG_H, TAG_W, 2, a);
        Game.words(g, font, s, x, top + 6, ink);
        if (pay != null) {
            g.setColor(a, a, a, a);
            g.renderItem(pay, x + font.width(s) + 2, top + 2);
            if (!also.isEmpty()) g.renderItem(also, x + font.width(s) + item - 16, top + 2);
            g.setColor(1, 1, 1, 1);
        }
        if (!also.isEmpty()) Game.words(g, font, plus, x + font.width(s) + first + 3, top + 6, ink);
        if (rest > 0) Game.words(g, font, more, x + font.width(s) + item + 5, top + 6, Ui.fade(lit ? 0xFFD8D2C6 : 0xFFAFA99E, a));
    }

    private void arrows(GuiGraphics g, float a) {
        if (size() == 0) return;
        float[] l = stage.box(first), r = stage.box(Math.min(size(), first + stage.many()) - 1);
        int y = Math.round((l[1] + l[3]) / 2), sway = Math.round(1.2f * Mth.sin((float) (last % 1000) * 0.15f));
        if (first > 0) Dots.pointer(g, Math.round(l[0]) - 9 - sway, y, 270, a);
        if (first < most()) Dots.pointer(g, Math.round(r[2]) + 9 + sway, y, 90, a);
    }

    /** What the player has of what the thing costs. */
    private void purse(GuiGraphics g, LitPaint p, float a) {
        if (size() == 0) return;
        ItemStack pay = shop.goods().get(over < 0 ? first : over).pay();
        String s = I18n.get("mce.shop.purse") + ": " + has(pay);
        tag(g, p, width / 2, -(height - 33), 0, a, s, pay, ItemStack.EMPTY, "", Ui.fade(0xFFF2EAD8, a), true);
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (button != 0 || leaves) return super.mouseClicked(mx, my, button);
        if (i < 0) {
            if (size() > 0 && most() > 0 && stage.seen() > 0.5f) {
                if (mx > stage.box(first + stage.many() - 1)[2]) turn(1);
                else if (mx < stage.box(first)[0] && mx > stage.box(first)[0] - 20) turn(-1);
            }
            return true;
        }
        ShopPayloads.Ware w = shop.goods().get(i);
        boolean may = w.left() != 0 && may(w);
        stage.deal(i, may);
        if (may) PacketDistributor.sendToServer(new ShopPayloads.Buy(shop.token(), i, hasShiftDown() ? 64 : 1));
        else {
            denied = 8;
            MceSounds.play(SoundEvents.CHAIN_HIT, 0.7f, 0.6f);
        }
        return true;
    }

    private void turn(int by) {
        int to = Mth.clamp(first + by, 0, most());
        if (to != first) MceSounds.play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.6f, 0.25f);
        first = to;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        turn(-(int) Math.signum(sy));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            turn(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
