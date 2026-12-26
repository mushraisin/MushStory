package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Enums.Mood;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Questions at a table under one lamp (D85, D159). What is said is written down; the player answers with one of two stamps,
 * or puts a clue from the folder on the sheet. The candle is how long they will still talk. Pictures: tools/make_ask.py.
 */
final class InquiryScreen extends Screen {
    // the same as in tools/ask_room.py
    private static final int W = 960, H = 540, CX = 480, TABLE = 290, YES_X = 640, NO_X = 712, STAMP_Y = 316;
    private static final int CANDLE_X = 289, CANDLE_LOW = 298, CANDLE = 96, CARD_W = 100, CARD_H = 116;
    /** How long a stamp is on its way, and when it comes down. */
    private static final int FLIES = 14, HITS = 5;

    private static final float SIZE = 126;
    private static final FarRoom.Light LAMP = new FarRoom.Light(0, 0, 1, 0.96f, 0.86f, 0.74f);

    private final PlayTools tools;
    private final ClueBook book;
    private final HeroFigure who;
    private final InquirySheet sheet = new InquirySheet();
    private Stage stage;
    private String name = "", text = "";
    private boolean asks, shows, over, sent;
    private int left, most, age, scrolled;
    /** The stamp that is used: 0 none, 1 believed, 2 a lie; the clue that goes with it. */
    private int used, flies;

    private ClueBook.Clue proof;
    private String waits;
    private float last, burnt = 1;
    private float aside, turned;

    InquiryScreen(PlayTools tools, ClueBook book, String npc) {
        super(Component.translatable("mce.inquiry"));
        this.tools = tools;
        this.book = book;
        who = HeroFigure.of(tools, npc, "mce:sit_listen");
    }

    void say(String name, String text, boolean asks, String verdict, int left, int most) {
        this.name = name;
        this.most = Math.max(1, most);
        if (this.left == 0) burnt = left / (float) this.most;
        this.left = left;
        this.text = text;
        this.asks = asks;
        waits = verdict;
        shows = false;
        if (flies == 0) write();
    }

    /** The words come onto the sheet; after a stamp only when it has come down. */
    private void write() {
        if (waits == null) return;
        if (asks) sheet.says(text);
        else {
            sheet.answers(text, waits);
            react(waits);
        }
        waits = null;
        sent = false;
        used = 0;
        proof = null;
        age = 0;
        aside = 0;
    }

    private void react(String verdict) {
        String anim = switch (verdict) {
            case "caught" -> "sigh";
            case "true" -> "shake_head";
            case "proof" -> "shrug";
            case "heard" -> "nod";
            default -> null;
        };
        if (anim != null)
            tools.speakers()
                    .react(who.body.getId(), tools.anims(), ResourceLocation.fromNamespaceAndPath("mce", anim), true, false, true, Mood.NEUTRAL);
    }

    /** They cannot look at the player for a moment. */
    void aside(boolean now, boolean left) {
        aside = now ? left ? -1 : 1 : 0;
    }

    void over() {
        over = true;
    }

    private boolean written() {
        return age * 1.6f >= text.length();
    }

    @Override
    protected void init() {
        stage = Stage.now();
    }

    private int ox() {
        return stage.wide() / 2 - CX;
    }

    private int oy() {
        return -Math.round((H - stage.high()) * 0.56f);
    }

    // --- the hand ---

    /** 1, 2 - the stamps, 3 - the folder, 0 - nothing, 10 and more - a clue. */
    private int at(double mx, double my) {
        double x = mx - ox(), y = my - oy();
        if (shows) {
            List<ClueBook.Clue> all = clues();
            for (int i = 0; i < all.size(); i++) {
                int cx = cardX(i, all.size());
                if (x >= cx + 6 && x < cx + 86 && y >= cardY() + 8 && y < cardY() + 102) return 10 + i;
            }
        }
        if (y >= STAMP_Y + 4 && y < STAMP_Y + 100) {
            if (x >= YES_X && x < YES_X + 72) return 1;
            if (x >= NO_X && x < NO_X + 80) return 2;
        }
        return !book.all.isEmpty() && x >= 166 && x < 330 && y >= 334 && y < 460 ? 3 : 0;
    }

    private int cardY() {
        return 318;
    }

    private static int cardX(int i, int n) {
        return CX - (n * 88) / 2 + i * 88 - 4;
    }

    /** As many as there is room for between the folder and the stamps, the newest first; the wheel brings the others. */
    private List<ClueBook.Clue> clues() {
        List<ClueBook.Clue> all = new ArrayList<>(book.all.values());
        int n = Math.min(all.size(), 3), from = Math.clamp(all.size() - n - scrolled, 0, all.size() - n);
        return all.subList(from, from + n);
    }

    private void choose(int what) {
        if (sent || !asks || flies > 0) return;
        if (what == 3) {
            shows = !shows && !book.all.isEmpty();
            MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 0.9f, 0.8f);
            return;
        }
        if (what == 0) {
            shows = false;
            return;
        }
        proof = what >= 10 ? clues().get(what - 10) : null;
        used = what == 1 ? 1 : 2;
        flies = 1;
        sent = true;
        shows = false;
        JsonObject o = new JsonObject();
        o.addProperty("say", used == 1 ? "believe" : "lie");
        if (proof != null) o.addProperty("clue", proof.id());
        PlayView.send("inquiry", o);
        MceSounds.play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.7f, 0.4f);
    }

    private void on() {
        if (asks || sent || flies > 0) return;
        if (!written()) {
            age = 1000;
            return;
        }
        sent = true;
        JsonObject o = new JsonObject();
        o.addProperty("on", true);
        PlayView.send("inquiry", o);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (asks) choose(at(stage.of(mx), stage.of(my)));
        else on();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (shows) scrolled = Math.clamp(scrolled + (sy > 0 ? 1 : -1), 0, Math.max(0, book.all.size() - 3));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_KP_1 -> choose(shows ? 10 : 1);
            case GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_KP_2 -> choose(shows ? Math.min(11, 9 + clues().size()) : 2);
            case GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_KP_3 -> choose(shows ? Math.min(12, 9 + clues().size()) : 3);
            case GLFW.GLFW_KEY_ESCAPE -> shows = false;
            case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> on();
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public void tick() {
        age++;
        if (asks && !written() && age % 3 == 0) MceSounds.play(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.8f, 0.05f);
        if (flies == 0) return;
        if (++flies == HITS) {
            sheet.stamp(used == 1);
            MceSounds.play(SoundEvents.WOOD_PLACE, 0.6f, 1);
            MceSounds.play(SoundEvents.BASALT_HIT, 0.7f, 0.9f);
        }
        if (flies > FLIES) {
            flies = 0;
            write();
        }
    }

    // --- the picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    private static void piece(GuiGraphics g, String name, int x, int y, int u, int v, int w, int h, int wide, int high) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/ask/" + name + ".png"), x, y, u, v, w, h, wide, high);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        float now = minecraft.getTimer().getGameTimeDeltaPartialTick(false), time = (float) (HeroFigure.ticks() % 100_000);
        float ticks = Mth.clamp(time - last, 0, 4);
        last = time;
        int ox = ox(), oy = oy(), w = stage.wide(), h = stage.high();
        double x = stage.of(mx), y = stage.of(my);
        var pose = g.pose();
        pose.pushPose();
        pose.scale(stage.scale(), stage.scale(), 1);
        g.fill(0, 0, w, h, 0xFF05060C);
        int jolt = flies >= HITS && flies < HITS + 3 ? 1 : 0; // the table shakes
        piece(g, "room", ox, oy, 0, 0, W, H, W, H);
        float flicker = 0.07f + 0.015f * Mth.sin(time * 0.31f) * Mth.sin(time * 0.17f);
        FarLook.glow(g, ox + CX, oy + 130, 150, 0xFFFFC070, flicker);
        moth(g, ox + CX, oy + 128, time);
        turned += (aside - turned) * (1 - (float) Math.pow(0.6, ticks));
        float yaw = (float) Math.sin(time / 47) * 2 + turned * 17, down = 2 + Math.abs(turned) * 9;
        FarRoom.figure(g, who, ox + CX, oy + 366, SIZE, yaw, down, LAMP, 1);
        pose.pushPose();
        pose.translate(0, jolt, 200);
        piece(g, "table", ox, oy + TABLE, 0, 0, W, H - TABLE, W, H - TABLE);
        candle(g, ox, oy, time, ticks);
        sheet.draw(g, name, ox, oy, waits == null ? (int) ((age + now) * 1.6f) : 9999, h - 16, ticks);
        int over = asks && !sent ? at(x, y) : 0;
        if (over == 3) FarLook.glow(g, ox + 247, oy + 392, 80, 0xFFFFD9A0, 0.14f);
        if (shows) cards(g, ox, oy, over);
        if (proof != null) card(g, proof, ox + 392, oy + cardY() + 6, false);
        stamps(g, ox, oy, over, now);
        pose.popPose();
        pose.translate(0, 0, 300);
        words(g, w, h);
        pose.popPose();
    }

    private void stamps(GuiGraphics g, int ox, int oy, int over, float now) {
        for (int k = 1; k <= 2; k++) {
            int x = k == 1 ? YES_X : NO_X, y = STAMP_Y, up = over == k ? 5 : 0;
            if (flies > 0 && used == k) {
                float t = flies + now, go = t < HITS ? t / HITS : 1 - Mth.clamp((t - HITS - 2) / (FLIES - HITS - 2), 0, 1);
                go = go * go * (3 - 2 * go);
                x += Math.round((sheet.printX(k == 1) - 6 - x) * go);
                y += Math.round(-26 * go - Mth.sin(go * Mth.PI) * 34);
            }
            piece(g, k == 1 ? "yes" : "no", ox + x, oy + y - up, 0, 0, 80, 120, 80, 120);
        }
    }

    private void cards(GuiGraphics g, int ox, int oy, int over) {
        List<ClueBook.Clue> all = clues();
        for (int i = 0; i < all.size(); i++)
            card(g, all.get(i), ox + cardX(i, all.size()), oy + cardY() - (over == 10 + i ? 5 : 0), over == 10 + i);
    }

    /** A photo with what the player knows about it. */
    private void card(GuiGraphics g, ClueBook.Clue clue, int x, int y, boolean lit) {
        piece(g, "photo", x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);
        // the paper begins 12, 10 from the corner of the picture
        int px = x + 18, py = y + 16;
        ResourceLocation photo = book.photos.of(clue.id());
        if (photo != null) g.blit(photo, px, py, 64, 44, 0, 0, 384, 256, PhotoStore.WIDE, PhotoStore.TALL);
        else if (!clue.item().isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(px + 16, py + 6, 0);
            g.pose().scale(2, 2, 1);
            g.renderItem(clue.item(), 0, 0);
            g.pose().popPose();
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 40);
        var rows = Ui.rows(font, clue.text(), 68, 3);
        for (int i = 0; i < rows.size(); i++)
            g.drawString(font, rows.get(i), px + 32 - font.width(rows.get(i)) / 2, py + 48 + i * 10, 0xF0241A2C, false);
        if (lit) FarLook.glow(g, px + 32, py + 40, 60, 0xFFFFE0B0, 0.16f);
        g.pose().popPose();
    }

    private void candle(GuiGraphics g, int ox, int oy, float time, float ticks) {
        burnt += (left / (float) most - burnt) * (1 - (float) Math.pow(0.9, ticks));
        int tall = Math.round(16 + (CANDLE - 20) * burnt), x = ox + CANDLE_X, y = oy + CANDLE_LOW - tall;
        piece(g, "candle", x, y, 0, 0, 30, tall, 30, CANDLE);
        if (left <= 0) return;
        int frame = Math.floorMod((int) (time / (left == 1 ? 2 : 4)) * 7 / 3, 4);
        piece(g, "flame", x + 6, y - 24, frame * 18, 0, 18, 30, 72, 30);
        FarLook.glow(g, x + 15, y - 10, 70, 0xFFFFA850, 0.16f + frame * 0.012f);
    }

    /** Somebody else is awake too. */
    private static void moth(GuiGraphics g, int cx, int cy, float time) {
        int x = cx + Math.round(Mth.sin(time * 0.071f) * 46 + Mth.sin(time * 0.19f) * 12);
        int y = cy + Math.round(Mth.cos(time * 0.093f) * 13 + Mth.sin(time * 0.31f) * 4);
        boolean open = (int) time % 4 < 2;
        g.fill(x, y, x + 1, y + 2, 0xFF2A2430);
        int up = open ? 1 : 0;
        g.fill(x - 2, y - up, x, y + 1 - up + 1, 0xC0E8D8B0);
        g.fill(x + 1, y - up, x + 3, y + 1 - up + 1, 0xC0E8D8B0);
    }

    private void words(GuiGraphics g, int w, int h) {
        g.fillGradient(0, h - 30, w, h, 0x00060509, 0xD8060509);
        String key = !asks ? "next" : shows ? "show" : book.all.isEmpty() ? "stamps" : "folder";
        if (!sent && !over && written()) Ui.centered(g, font, Ui.fit(font, I18n.get("mce.inquiry.hint." + key), w - 16), w / 2f, h - 13, Tint.INQUIRY_CALM.now());
    }

    @Override
    public void removed() {
        sheet.close();
        who.gone();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return over;
    }
}
